package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.StatusBarTapAction
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDraggableReorderList
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoVisualStyleSelector
import com.eggfine.hypergo.ui.designsystem.rememberNetSpeedStyleOptions
import kotlin.math.roundToInt

@Composable
fun NetworkSpeedPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val netSpeedStyleOptions = rememberNetSpeedStyleOptions(config)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("实时网速")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "自定义实时网速",
                    checked = config.netSpeedEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(netSpeedEnabled = v) } }
                )
                if (config.netSpeedEnabled) {
                    HyperGoDivider()
                    HyperGoVisualStyleSelector(
                        title = "显示样式",
                        options = netSpeedStyleOptions,
                        selectedIndex = config.netSpeedStyle,
                        columns = 2,
                        onSelect = { idx -> onUpdate { it.copy(netSpeedStyle = idx) } }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = "单位格式",
                        options = listOf("默认（K/s）", "极简（K）", "缩写（KB）", "完整（KB/s）", "隐藏单位"),
                        selectedIndex = config.netSpeedUnitStyle,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(netSpeedUnitStyle = idx) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "刷新间隔",
                        value = config.netSpeedRefreshSec.toFloat(),
                        valueRange = 1f..6f,
                        defaultValue = 2f,
                        unitSuffix = "秒",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} 秒" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(netSpeedRefreshSec = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "字体缩放",
                        value = config.netSpeedScale,
                        valueRange = 0.7f..1.4f,
                        defaultValue = 1.0f,
                        unitSuffix = "x",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "%.2fx".format((it * 20f).roundToInt() / 20f) },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(netSpeedScale = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "交换数值与方向图标",
                        checked = config.netSpeedSwapIcon,
                        onCheckedChange = { v -> onUpdate { it.copy(netSpeedSwapIcon = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (config.netSpeedEnabled) {
            item {
                HyperGoSectionTitle("自动隐藏")
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = "低网速自动隐藏",
                        checked = config.netSpeedAutoHide,
                        onCheckedChange = { v -> onUpdate { it.copy(netSpeedAutoHide = v) } }
                    )
                    if (config.netSpeedAutoHide) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = "慢速阈值",
                            value = config.netSpeedHideThresholdKb.toFloat(),
                            valueRange = 0f..500f,
                            defaultValue = 10f,
                            unitSuffix = "KB/s",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "${it.roundToInt()} KB/s" },
                            onValueChangeFinished = { v ->
                                onUpdate { it.copy(netSpeedHideThresholdKb = v.roundToInt()) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IconTunerPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    var targetTab by remember { mutableIntStateOf(0) }
    var expandOrder by remember { mutableStateOf(false) }
    val slotLabelMap = remember { StatusBarCatalog.allIconSlots.associate { it.slot to it.label } }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("通用规则")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "忽略系统图标隐藏设置",
                    checked = config.ignoreSysIconHide,
                    onCheckedChange = { v -> onUpdate { it.copy(ignoreSysIconHide = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "最大通知图标数量",
                    value = config.notifMaxIcons.toFloat(),
                    valueRange = 0f..10f,
                    defaultValue = 0f,
                    unitSuffix = "个",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it.roundToInt() == 0) "默认" else "${it.roundToInt()} 个" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(notifMaxIcons = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "闹钟仅响铃前显示",
                    value = config.alarmPreRingHours.toFloat(),
                    valueRange = 0f..24f,
                    defaultValue = 0f,
                    unitSuffix = "小时",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it.roundToInt() == 0) "关闭" else "前 ${it.roundToInt()} 小时" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(alarmPreRingHours = v.roundToInt()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("自定义顺序")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "启用图标自定义排序",
                    checked = config.iconCustomOrderEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(iconCustomOrderEnabled = v) } }
                )
                if (config.iconCustomOrderEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "自动前移不可见图标",
                        checked = config.iconAutoMoveInvisible,
                        onCheckedChange = { v -> onUpdate { it.copy(iconAutoMoveInvisible = v) } }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = if (expandOrder) "收起排序列表" else "调整图标顺序",
                        summary = if (expandOrder) "按住拖动柄或长按条目即可自由排序" else null,
                        trailingText = if (expandOrder) "收起" else "展开",
                        onClick = { expandOrder = !expandOrder }
                    )
                    if (expandOrder) {
                        val reorderItems = remember(config.iconCustomOrder, slotLabelMap) {
                            config.iconCustomOrder.map { slot -> slot to (slotLabelMap[slot] ?: slot) }
                        }
                        HyperGoDivider()
                        HyperGoDraggableReorderList(
                            items = reorderItems,
                            onMove = { fromIdx, toIdx ->
                                onUpdate { c ->
                                    val list = c.iconCustomOrder.toMutableList()
                                    if (fromIdx in list.indices && toIdx in list.indices && fromIdx != toIdx) {
                                        val moved = list.removeAt(fromIdx)
                                        list.add(toIdx, moved)
                                    }
                                    c.copy(iconCustomOrder = list)
                                }
                            }
                        )
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = "恢复默认顺序",
                            onClick = { onUpdate { it.copy(iconCustomOrder = StatusBarCatalog.defaultIconOrder) } }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("图标隐藏")
            HyperGoCard {
                HyperGoDropdownItem(
                    title = "生效位置",
                    options = listOf(
                        "状态栏（已藏 ${config.hiddenStatusBarSlots.size} 项）",
                        "控制中心（已藏 ${config.hiddenControlCenterSlots.size} 项）"
                    ),
                    selectedIndex = targetTab,
                    onSelectedIndexChange = { targetTab = it }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        val grouped = StatusBarCatalog.allIconSlots.groupBy { it.category }
        grouped.forEach { (category, specs) ->
            item {
                HyperGoSectionTitle(category)
                HyperGoCard {
                    specs.forEachIndexed { idx, spec ->
                        if (idx > 0) HyperGoDivider()
                        val isHidden = if (targetTab == 0) {
                            config.hiddenStatusBarSlots.contains(spec.slot)
                        } else {
                            config.hiddenControlCenterSlots.contains(spec.slot)
                        }
                        HyperGoSwitchItem(
                            title = spec.label,
                            checked = isHidden,
                            onCheckedChange = { hide ->
                                onUpdate { c ->
                                    if (targetTab == 0) {
                                        val next = c.hiddenStatusBarSlots.toMutableSet()
                                        if (hide) next.add(spec.slot) else next.remove(spec.slot)
                                        c.copy(hiddenStatusBarSlots = next)
                                    } else {
                                        val next = c.hiddenControlCenterSlots.toMutableSet()
                                        if (hide) next.add(spec.slot) else next.remove(spec.slot)
                                        c.copy(hiddenControlCenterSlots = next)
                                    }
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
fun LeftAndCompoundPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val movableSlots = remember {
        listOf(
            "alarm_clock" to "闹钟",
            "zen" to "勿扰模式",
            "volume" to "静音 / 震动",
            "location" to "定位",
            "bluetooth" to "蓝牙",
            "bluetooth_handsfree_battery" to "蓝牙电量",
            "headset" to "有线耳机",
            "wireless_headset" to "无线耳机",
            "nfc" to "NFC",
            "vpn" to "VPN",
            "hotspot" to "热点",
            "airplane" to "飞行模式",
            "network_speed" to "实时网速"
        )
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("图标左移")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "启用左侧状态图标容器",
                    summary = "移至时钟与通知图标之间",
                    checked = config.leftContainerEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(leftContainerEnabled = v) } }
                )
                if (config.leftContainerEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "仅解锁后生效",
                        checked = config.leftContainerUnlockedOnly,
                        onCheckedChange = { v -> onUpdate { it.copy(leftContainerUnlockedOnly = v) } }
                    )
                    movableSlots.forEach { (slot, label) ->
                        HyperGoDivider()
                        HyperGoSwitchItem(
                            title = label,
                            checked = config.leftContainerSlots.contains(slot),
                            onCheckedChange = { checked ->
                                onUpdate { c ->
                                    val next = c.leftContainerSlots.toMutableSet()
                                    if (checked) next.add(slot) else next.remove(slot)
                                    c.copy(leftContainerSlots = next)
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("组合图标")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "单槽合并显示",
                    summary = "按优先级合并勿扰、静音、闹钟与定位（按住拖动调整优先级）",
                    checked = config.compoundIconEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(compoundIconEnabled = v) } }
                )
                if (config.compoundIconEnabled) {
                    val compoundItems = remember(config.compoundIconPriority) {
                        config.compoundIconPriority.map { slot ->
                            slot to (StatusBarCatalog.compoundSlotLabels[slot] ?: slot)
                        }
                    }
                    HyperGoDivider()
                    HyperGoDraggableReorderList(
                        items = compoundItems,
                        onMove = { fromIdx, toIdx ->
                            onUpdate { c ->
                                val list = c.compoundIconPriority.toMutableList()
                                if (fromIdx in list.indices && toIdx in list.indices && fromIdx != toIdx) {
                                    val moved = list.removeAt(fromIdx)
                                    list.add(toIdx, moved)
                                }
                                c.copy(compoundIconPriority = list)
                            }
                        }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "恢复默认优先级",
                        onClick = { onUpdate { it.copy(compoundIconPriority = StatusBarCatalog.defaultCompoundPriority) } }
                    )
                }
            }
        }
    }
}

@Composable
fun IslandAndGesturePage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("超级岛常驻")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "开启超级岛常驻",
                    summary = "下拉通知与控制中心时保持常驻与原生弹性形变",
                    checked = config.islandAlwaysOn,
                    onCheckedChange = { v -> onUpdate { it.copy(islandAlwaysOn = v) } }
                )
                if (config.islandAlwaysOn) {
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "常驻时的宽度",
                        value = config.islandAlwaysOnWidthDp.toFloat(),
                        valueRange = 76f..190f,
                        defaultValue = 118f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(islandAlwaysOnWidthDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "常驻时的高度",
                        value = config.islandAlwaysOnHeightDp.toFloat(),
                        valueRange = 18f..40f,
                        defaultValue = 28f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(islandAlwaysOnHeightDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "顶部垂直微调",
                        value = config.islandAlwaysOnTopMarginDp.toFloat(),
                        valueRange = -6f..14f,
                        defaultValue = 0f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(islandAlwaysOnTopMarginDp = v.roundToInt()) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("超级岛与灵动舞台")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除超级岛 / 焦点通知白名单",
                    summary = "允许任意应用发送带焦点参数的实时胶囊通知",
                    checked = config.islandUnlockWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(islandUnlockWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除媒体超级岛下拉小窗白名单",
                    summary = "音乐与视频胶囊下滑即可直接呼出自由小窗",
                    checked = config.islandUnlockMediaMiniWindow,
                    onCheckedChange = { v -> onUpdate { it.copy(islandUnlockMediaMiniWindow = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏灵动舞台",
                    summary = "屏蔽充电、静音等系统状态切换时的顶部悬浮横条",
                    checked = config.hideStrongToast,
                    onCheckedChange = { v -> onUpdate { it.copy(hideStrongToast = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("状态栏点击手势")
            HyperGoCard {
                HyperGoDropdownItem(
                    title = "单击空白处",
                    options = StatusBarTapAction.entries.map { it.label },
                    selectedIndex = config.gestureSingleTapAction,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(gestureSingleTapAction = idx) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "双击空白处",
                    options = StatusBarTapAction.entries.map { it.label },
                    selectedIndex = config.gestureDoubleTapAction,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(gestureDoubleTapAction = idx) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("区域采样")
            HyperGoCard {
                HyperGoDropdownItem(
                    title = "深浅色自适应采样",
                    options = listOf("默认", "强制启用", "强制禁用"),
                    selectedIndex = config.regionSamplingMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(regionSamplingMode = idx) } }
                )
            }
        }
    }
}
