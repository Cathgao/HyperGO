package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

/**
 * Module 1.4a:
 * - Ignore HyperOS system icon hide settings (`StatusBarIconObserver.loadStatusBarIcon`, `statusBarIconShow`)
 * - Fine-grained Status Bar (`RIGHT_BLOCK_LIST` / `MINI_RIGHT_BLOCK_LIST`) & Control Center (`CONTROL_CENTER_BLOCK_LIST`) icon hiding
 * - Hide `no_sim` icon
 * - Alarm icon only shown within N hours before next alarm trigger
 * - Swap mobile & Wi-Fi order + Custom icon slot order + Auto-move invisible icons (`StatusBarIconList`)
 *
 * Verified against HyperOS 4.0.6.0 (`com.android.systemui.apk`):
 * - `StatusBarIconObserver.loadStatusBarIcon()Ljava/lang/String;`
 * - `MiuiIconManagerUtils.{RIGHT_BLOCK_LIST, MINI_RIGHT_BLOCK_LIST, CONTROL_CENTER_BLOCK_LIST}`
 * - `StatusBarIconControllerImpl`: 11-arg `<init>`, `mContext`, `mStatusBarIconList`, `mIconGroups`,
 *   `setIconVisibility(String, Z)`, `refreshIconGroup(IconManager)`
 * - `NextAlarmControllerImpl`: `mNextAlarm`, `updateNextAlarm()`, `onReceive(Context, Intent)`
 * - `StatusBarIconList`: `mSlots`, `findOrInsertSlot(String)I` (Note: 0 `<init>` constructors in DEX due to R8!)
 * - `StatusBarIconList$Slot`: `mName`, `mHolder`, `mSubSlots`
 */
class IconTunerAndOrderStrategy : HookStrategy {
    override val id: String = "statusbar_icon_tuner_and_order"
    override val targetPackage: String = "com.android.systemui"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var iconCtrlRef: WeakReference<Any>? = null

    @Volatile
    private var origMiniRightBlockList: List<String>? = null

    @Volatile
    private var origCcBlockList: List<String>? = null

    /** All that [applyStaticBlockLists] may have added to the lists of the system so far. */
    @Volatile
    private var addedSlots: Set<String> = emptySet()

    @Volatile
    private var defaultSlotOrder: List<String>? = null

    /** Which of both [reloadSystemHiddenIcons] was last done for. */
    private var showsSystemHidden = false

    /** What the system wants for the alarm icon. It says so once, and not again when the alarm moves to another time. */
    @Volatile
    private var isAlarmSet: Boolean? = null

    @Volatile
    private var nextAlarmRef: WeakReference<Any>? = null

    /** Set once the system had a time for an alarm. Before that, no time may just as well mean that the clock app keeps it to itself. */
    @Volatile
    private var tellsAlarmTimes = false

    /** When [alarmTimer] runs. There is only ever this one timer, and it does not wake the phone. */
    @Volatile
    private var alarmLookAt: Long? = null

    private val alarmTimer = AlarmManager.OnAlarmListener {
        alarmLookAt = null
        refreshAlarmIcon()
    }

    private val alarmRefresh = Runnable { refreshAlarmIcon() }

    private val managerBaseBlockLists = Collections.synchronizedMap(WeakHashMap<Any, List<String>>())

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    private fun hasAnyBlockListTweak(sb: StatusBarConfig): Boolean {
        return sb.hiddenStatusBarSlots.isNotEmpty() ||
            sb.hiddenControlCenterSlots.isNotEmpty() ||
            sb.mobileHideNoSim
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Ignore system icon hide settings
        showsSystemHidden = config.statusBar.ignoreSysIconHide
        val observerCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.StatusBarIconObserver",
            module
        )
        if (observerCls != null) {
            ReflectHelper.findMethodExactOrR8(observerCls, "loadStatusBarIcon")?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ignore_sys_hide", m) { chain ->
                    val hidden = chain.proceed()
                    (hidden as? String)?.let(SystemHiddenIcons::update)
                    if (config.statusBar.ignoreSysIconHide) "" else hidden
                }?.let { handles.add(it) }
            }
        }

        // 2. Patch MiuiIconManagerUtils static block lists cleanly (supporting both hide AND un-hide!)
        val utilsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.MiuiIconManagerUtils"
        )
        if (utilsCls != null && hasAnyBlockListTweak(config.statusBar)) {
            applyStaticBlockLists(utilsCls, config.statusBar)
        }

        // 3. Hook StatusBarIconControllerImpl constructor (captures mStatusBarIconList since StatusBarIconList has 0 ctors in DEX!)
        //    & setIconVisibility(String, boolean) for no_sim / alarm N-hours / auto-move-invisible
        val ctrlCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl",
            module
        )
        if (ctrlCls != null) {
            ReflectHelper.findConstructors(ctrlCls).forEachIndexed { idx, ctor ->
                ReflectHelper.hookAfter(module, "${id}_ctrl_init_$idx", ctor) { chain, _ ->
                    val ctrl = chain.thisObject ?: return@hookAfter
                    iconCtrlRef = WeakReference(ctrl)
                    val iconListObj = ReflectHelper.getFieldValue<Any>(ctrl, "mStatusBarIconList")
                    if (iconListObj != null) {
                        captureDefaultSlotOrder(iconListObj)
                        reorderSlotsAndSyncViews(ctrl, iconListObj, config.statusBar)
                    }
                }?.let { handles.add(it) }
            }

            ReflectHelper.findMethodExactOrR8(
                ctrlCls,
                "setIconVisibility",
                String::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_set_icon_vis", m) { chain ->
                    val sb = config.statusBar
                    val ctrl = chain.thisObject
                    if (ctrl != null) {
                        iconCtrlRef = WeakReference(ctrl)
                    }
                    val slot = chain.getArg(0) as? String ?: return@hookSafe chain.proceed()
                    val visible = (chain.getArg(1) as? Boolean) ?: return@hookSafe chain.proceed()

                    // The combined icon hides and shows again what has already been through here.
                    val effectiveVisible = when {
                        LeftAndCompoundIconStrategy.isChoosing -> visible
                        slot == "alarm_clock" -> showsAlarm(ctrl, visible, sb.alarmPreRingHours)
                        else -> visible && !(sb.mobileHideNoSim && slot == "no_sim")
                    }

                    val res = if (effectiveVisible != visible) {
                        chain.proceed(arrayOf<Any?>(slot, effectiveVisible))
                    } else {
                        chain.proceed()
                    }

                    if (ctrl != null && sb.iconCustomOrderEnabled && sb.iconAutoMoveInvisible) {
                        val iconListObj = ReflectHelper.getFieldValue<Any>(ctrl, "mStatusBarIconList")
                        if (iconListObj != null) {
                            reorderSlotsAndSyncViews(ctrl, iconListObj, sb)
                        }
                    }
                    res
                }?.let { handles.add(it) }
            }
        }

        // The icon may have to change when the alarm, the user or the clock does. System UI listens to all three.
        val nextAlarmCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.NextAlarmControllerImpl",
            module
        )
        if (nextAlarmCls != null) {
            ReflectHelper.findMethodExactOrR8(nextAlarmCls, "updateNextAlarm")?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_next_alarm", m) { chain, _ ->
                    nextAlarmRef = chain.thisObject?.let { WeakReference(it) }
                    refreshAlarmIconSoon(config.statusBar)
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                nextAlarmCls,
                "onReceive",
                Context::class.java,
                Intent::class.java
            )?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_clock_set", m) { chain, _ ->
                    if ((chain.getArg(1) as? Intent)?.action == Intent.ACTION_TIME_CHANGED) refreshAlarmIconSoon(config.statusBar)
                }?.let { handles.add(it) }
            }
        }

        // 4. Hook IconManager.setBlockList(List) preserving un-modified base list for live toggle restoration
        val iconMgrCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.ui.IconManager"
        )
        if (iconMgrCls != null) {
            ReflectHelper.findMethodByNameOrR8(iconMgrCls, "setBlockList", 1)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_mgr_block_list", m) { chain ->
                    val mgr = chain.thisObject ?: return@hookSafe chain.proceed()
                    // Skip synthetic LeftContainer IconManager managed by LeftAndCompoundIconStrategy
                    val group = ReflectHelper.getFieldValue<View>(mgr, "mGroup")
                    if (group?.tag == LeftAndCompoundIconStrategy.LEFT_HOST_TAG) {
                        return@hookSafe chain.proceed()
                    }

                     val incoming = (chain.getArg(0) as? Collection<*>)?.filterIsInstance<String>()
                        ?: return@hookSafe chain.proceed()
                    managerBaseBlockLists[mgr] = withoutUserHidden(incoming)
                    if (!config.moduleEnabled || !hasAnyBlockListTweak(config.statusBar)) {
                        return@hookSafe chain.proceed()
                    }

                    val merged = computeEffectiveBlockList(mgr, incoming, config.statusBar)
                    chain.proceed(arrayOf(merged))
                }?.let { handles.add(it) }
            }
        }

        // 5. Hook StatusBarIconList.findOrInsertSlot(String)I -> MUST return the UPDATED slot index after sorting!
        val iconListCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.ui.StatusBarIconList",
            module
        )
        if (iconListCls != null) {
            ReflectHelper.findMethodExactOrR8(iconListCls, "findOrInsertSlot", String::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_slot_reorder", m) { chain ->
                    val listObj = chain.thisObject ?: return@hookSafe chain.proceed()
                    val slotName = chain.getArg(0) as? String ?: return@hookSafe chain.proceed()
                    val slotsBefore = ReflectHelper.getFieldValue<List<*>>(listObj, "mSlots")?.size ?: 0
                    val origIdx = (chain.proceed() as? Int) ?: 0
                    val slotsAfter = ReflectHelper.getFieldValue<List<*>>(listObj, "mSlots")?.size ?: 0

                    // Only re-sort inside findOrInsertSlot when a brand-new slot was just inserted!
                    if (slotsAfter > slotsBefore) {
                        captureDefaultSlotOrder(listObj)
                        val sb = config.statusBar
                        if (sb.hasIconOrder || sb.wifiSwapMobile) {
                            reorderSlotsAndSyncViews(iconCtrlRef?.get(), listObj, sb)
                            val updatedIdx = findSlotIndexByName(listObj, slotName)
                            if (updatedIdx >= 0) {
                                return@hookSafe updatedIdx
                            }
                        }
                    }
                    origIdx
                }?.let { handles.add(it) }
            }
        }

        // 6. Live preference listener: rebuild block lists, re-sync IconManagers, and reorder slots + child views!
        config.observeStatusBar(RefreshOn::icons) { sb ->
            if (utilsCls != null) {
                applyStaticBlockLists(utilsCls, sb)
            }
            mainHandler.post {
                refreshLiveControllerState(sb)
            }
        }

        return handles
    }

    private fun computeEffectiveBlockList(
        mgr: Any,
        baseList: Collection<String>,
        sb: StatusBarConfig
    ): ArrayList<String> {
        val location = ReflectHelper.getFieldValue<Any>(mgr, "mLocation")?.toString() ?: ""
        val isCc = location.contains("QS", ignoreCase = true) || location.contains("CC", ignoreCase = true)
        val extraBlocked = if (isCc) sb.hiddenControlCenterSlots else sb.hiddenStatusBarSlots

        val merged = LinkedHashSet<String>(baseList)
        // If user explicitly wants to ignore system hides or un-hide, keep baseList minus anything not hidden,
        // and add user-selected hidden slots:
        merged.addAll(extraBlocked)
        if (sb.mobileHideNoSim) {
            merged.add("no_sim")
        }
        return ArrayList(merged)
    }

    /** The system fills an icon manager from one of its lists, which already have what the user hides when it starts. */
    internal fun withoutUserHidden(blocked: List<String>): List<String> {
        val right = origRightBlockList ?: return ArrayList(blocked)
        val original = if (blocked.containsAll(right)) right else origCcBlockList.orEmpty()
        return blocked.filter { it in original || it !in addedSlots }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun applyStaticBlockLists(utilsCls: Class<*>, sb: StatusBarConfig) {
        val rightList = ReflectHelper.getStaticFieldValue<MutableList<String>>(utilsCls, "RIGHT_BLOCK_LIST")
        val miniRightList = ReflectHelper.getStaticFieldValue<MutableList<String>>(utilsCls, "MINI_RIGHT_BLOCK_LIST")
        val ccList = ReflectHelper.getStaticFieldValue<MutableList<String>>(utilsCls, "CONTROL_CENTER_BLOCK_LIST")
        addedSlots = addedSlots + sb.hiddenStatusBarSlots + sb.hiddenControlCenterSlots + "no_sim"

        if (rightList != null) {
            val base = origRightBlockList ?: ArrayList(rightList).also { origRightBlockList = it }
            val updated = LinkedHashSet(base)
            updated.addAll(sb.hiddenStatusBarSlots)
            if (sb.mobileHideNoSim) updated.add("no_sim")
            synchronized(rightList) {
                rightList.clear()
                rightList.addAll(updated)
            }
        }
        if (miniRightList != null) {
            val base = origMiniRightBlockList ?: ArrayList(miniRightList).also { origMiniRightBlockList = it }
            val updated = LinkedHashSet(base)
            updated.addAll(sb.hiddenStatusBarSlots)
            if (sb.mobileHideNoSim) updated.add("no_sim")
            synchronized(miniRightList) {
                miniRightList.clear()
                miniRightList.addAll(updated)
            }
        }
        if (ccList != null) {
            val base = origCcBlockList ?: ArrayList(ccList).also { origCcBlockList = it }
            val updated = LinkedHashSet(base)
            updated.addAll(sb.hiddenControlCenterSlots)
            if (sb.mobileHideNoSim) updated.add("no_sim")
            synchronized(ccList) {
                ccList.clear()
                ccList.addAll(updated)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun refreshLiveControllerState(sb: StatusBarConfig) {
        val ctrl = iconCtrlRef?.get() ?: return
        if (sb.ignoreSysIconHide != showsSystemHidden) {
            showsSystemHidden = sb.ignoreSysIconHide
            reloadSystemHiddenIcons(ctrl)
        }
        val iconListObj = ReflectHelper.getFieldValue<Any>(ctrl, "mStatusBarIconList")
        if (iconListObj != null) {
            captureDefaultSlotOrder(iconListObj)
            reorderSlotsAndSyncViews(ctrl, iconListObj, sb)
        }

        refreshAlarmIcon()

        val groups = ReflectHelper.getFieldValue<Iterable<*>>(ctrl, "mIconGroups") ?: return
        for (mgr in groups) {
            if (mgr == null) continue
            val groupView = ReflectHelper.getFieldValue<View>(mgr, "mGroup")
            if (groupView?.tag == LeftAndCompoundIconStrategy.LEFT_HOST_TAG) continue

            val mBlockList = ReflectHelper.getFieldValue<MutableList<String>>(mgr, "mBlockList")
            if (mBlockList != null) {
                val base = managerBaseBlockLists[mgr] ?: run {
                    val location = ReflectHelper.getFieldValue<Any>(mgr, "mLocation")?.toString() ?: ""
                    val isCc = location.contains("QS", ignoreCase = true) || location.contains("CC", ignoreCase = true)
                    (if (isCc) origCcBlockList else origRightBlockList) ?: ArrayList(mBlockList)
                }
                managerBaseBlockLists[mgr] = base
                val effective = computeEffectiveBlockList(mgr, base, sb)
                mBlockList.clear()
                mBlockList.addAll(effective)
            }
            ReflectHelper.invokeMethod(ctrl, "refreshIconGroup", mgr)
        }
    }

    /** The system only reads its list when it starts and when the list changes. This is what it does then. */
    private fun reloadSystemHiddenIcons(ctrl: Any) {
        val observer = ReflectHelper.getFieldValue<Any>(ctrl, "mStatusBarIconObserver") ?: return
        val hidden = ReflectHelper.invokeMethod(observer, "loadStatusBarIcon") as? String ?: return
        ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(observer, "statusBarIconShow"), "setValue", hidden)
    }

    private fun refreshAlarmIconSoon(sb: StatusBarConfig) {
        if (sb.alarmPreRingHours <= 0) return
        mainHandler.removeCallbacks(alarmRefresh)
        mainHandler.post(alarmRefresh)
    }

    /** Asks again for what the system wants, which goes through [showsAlarm]. */
    private fun refreshAlarmIcon() {
        val isSet = isAlarmSet ?: return
        ReflectHelper.invokeMethod(iconCtrlRef?.get(), "setIconVisibility", "alarm_clock", isSet)
    }

    private fun showsAlarm(ctrl: Any?, isSet: Boolean, hoursBefore: Int): Boolean {
        isAlarmSet = isSet
        val alarms = ReflectHelper.getFieldValue<Context>(ctrl, "mContext")?.getSystemService(AlarmManager::class.java) ?: return isSet
        val ringsAt = if (isSet && hoursBefore > 0) nextAlarm(alarms)?.triggerTime else null
        val answer = AlarmIconRule.at(System.currentTimeMillis(), isSet, ringsAt, hoursBefore, isTimeKnown = tellsAlarmTimes)
        // Without the timer the icon would stay away for good.
        return if (setAlarmTimer(alarms, answer.nextLookAt)) answer.isShown else isSet
    }

    /** System UI knows which user is in front, while [AlarmManager] only tells the alarm of the first one. */
    private fun nextAlarm(alarms: AlarmManager): AlarmManager.AlarmClockInfo? {
        val controller = nextAlarmRef?.get()
        val next = if (controller != null) {
            ReflectHelper.getFieldValue<AlarmManager.AlarmClockInfo>(controller, "mNextAlarm")
        } else {
            runCatching { alarms.nextAlarmClock }.getOrNull()
        }
        if (next != null) tellsAlarmTimes = true
        return next
    }

    private fun setAlarmTimer(alarms: AlarmManager, at: Long?): Boolean {
        if (at == alarmLookAt) return true
        alarmLookAt = null
        return runCatching {
            alarms.cancel(alarmTimer)
            if (at != null) alarms.setExact(AlarmManager.RTC, at, "HyperGO:alarm_icon", alarmTimer, mainHandler)
            alarmLookAt = at
        }.isSuccess
    }

    @Suppress("UNCHECKED_CAST")
    private fun captureDefaultSlotOrder(iconListObj: Any) {
        val slots = ReflectHelper.getFieldValue<List<Any>>(iconListObj, "mSlots") ?: return
        val currentDefault = defaultSlotOrder
        if (currentDefault == null || slots.size > currentDefault.size) {
            val names = slots.mapNotNull { ReflectHelper.getFieldValue<String>(it, "mName") }
            if (currentDefault == null) {
                defaultSlotOrder = names
            } else {
                val merged = ArrayList(currentDefault)
                for (n in names) {
                    if (!merged.contains(n)) merged.add(n)
                }
                defaultSlotOrder = merged
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun findSlotIndexByName(iconListObj: Any, slotName: String): Int {
        val slots = ReflectHelper.getFieldValue<List<Any>>(iconListObj, "mSlots") ?: return -1
        return slots.indexOfFirst { ReflectHelper.getFieldValue<String>(it, "mName") == slotName }
    }

    @Suppress("UNCHECKED_CAST")
    private fun reorderSlotsAndSyncViews(ctrl: Any?, iconListObj: Any, sb: StatusBarConfig) {
        val slots = ReflectHelper.getFieldValue<MutableList<Any>>(iconListObj, "mSlots") ?: return
        if (slots.size < 2) return

        val beforeOrder = slots.map { ReflectHelper.getFieldValue<String>(it, "mName") ?: "" }

        synchronized(slots) {
            if (!sb.hasIconOrder && !sb.wifiSwapMobile) {
                val baseOrder = defaultSlotOrder ?: return
                val baseMap = baseOrder.withIndex().associate { it.value to it.index }
                slots.sortBy { slotObj ->
                    val name = ReflectHelper.getFieldValue<String>(slotObj, "mName") ?: ""
                    baseMap[name] ?: Int.MAX_VALUE
                }
            } else {
                val baseOrder = defaultSlotOrder
                val fallbackMap = baseOrder?.withIndex()?.associate { it.value to it.index } ?: emptyMap()
                if (sb.hasIconOrder && sb.effectiveIconOrder.isNotEmpty()) {
                    val orderMap = sb.effectiveIconOrder.withIndex().associate { it.value to it.index }
                    val baseSize = sb.effectiveIconOrder.size
                    slots.sortWith(
                        compareBy<Any> { slotObj ->
                            val name = ReflectHelper.getFieldValue<String>(slotObj, "mName") ?: ""
                            val rank = orderMap[name] ?: (baseSize + (fallbackMap[name] ?: 0))
                            if (sb.iconCustomOrderEnabled && sb.iconAutoMoveInvisible && !hasVisibleHolder(slotObj)) {
                                -10_000 + rank
                            } else {
                                rank
                            }
                        }
                    )
                } else if (baseOrder != null) {
                    slots.sortBy { slotObj ->
                        val name = ReflectHelper.getFieldValue<String>(slotObj, "mName") ?: ""
                        fallbackMap[name] ?: Int.MAX_VALUE
                    }
                }

                if (sb.wifiSwapMobile && !sb.dualRowEnabled) {
                    val wifiIdx = slots.indexOfFirst { ReflectHelper.getFieldValue<String>(it, "mName") == "wifi" }
                    val mobileIdx = slots.indexOfFirst { ReflectHelper.getFieldValue<String>(it, "mName") == "mobile" }
                    if (wifiIdx >= 0 && mobileIdx >= 0 && wifiIdx != mobileIdx) {
                        val tmp = slots[wifiIdx]
                        slots[wifiIdx] = slots[mobileIdx]
                        slots[mobileIdx] = tmp
                    }
                }
            }
        }

        val afterOrder = slots.map { ReflectHelper.getFieldValue<String>(it, "mName") ?: "" }
        if (beforeOrder != afterOrder && ctrl != null) {
            syncIconGroupChildOrders(ctrl, afterOrder)
        }
    }

    /**
     * Stably reorders existing child views in every `IconManager.mGroup` using `bringChildToFront`
     * (in-array move, never detaches views or cancels coroutines!) so `mGroup.getChildAt(viewIndex)`
     * stays 100% aligned with `StatusBarIconList.getViewIndex(...)`.
     */
    private fun syncIconGroupChildOrders(ctrl: Any, slotOrder: List<String>) {
        val rankMap = slotOrder.withIndex().associate { it.value to it.index }
        val groups = ReflectHelper.getFieldValue<Iterable<*>>(ctrl, "mIconGroups") ?: return
        for (mgr in groups) {
            val group = ReflectHelper.getFieldValue<ViewGroup>(mgr, "mGroup") ?: continue
            val count = group.childCount
            if (count < 2) continue

            val children = (0 until count).map { group.getChildAt(it) }
            val sorted = children.sortedBy { child ->
                val slot = ReflectHelper.invokeMethod(child, "getSlot") as? String
                if (slot != null) (rankMap[slot] ?: Int.MAX_VALUE) else Int.MAX_VALUE
            }
            if (children != sorted) {
                for (child in sorted) {
                    group.bringChildToFront(child)
                }
                group.requestLayout()
            }
        }
    }

    private fun hasVisibleHolder(slotObj: Any): Boolean {
        val mHolder = ReflectHelper.getFieldValue<Any>(slotObj, "mHolder")
        if (mHolder != null && (ReflectHelper.invokeMethod(mHolder, "isVisible") as? Boolean) == true) {
            return true
        }
        val mSubSlots = ReflectHelper.getFieldValue<Iterable<*>>(slotObj, "mSubSlots")
        if (mSubSlots != null) {
            for (sub in mSubSlots) {
                if (sub != null && (ReflectHelper.invokeMethod(sub, "isVisible") as? Boolean) == true) {
                    return true
                }
            }
        }
        return false
    }

    companion object {
        @Volatile
        private var origRightBlockList: List<String>? = null

        /** What the system itself never shows on the right side. Its own list also has what the user hides, once that was added. */
        fun systemRightBlockList(utilsCls: Class<*>): List<String> =
            origRightBlockList ?: ReflectHelper.getStaticFieldValue<List<String>>(utilsCls, "RIGHT_BLOCK_LIST")?.toList().orEmpty()
    }
}
