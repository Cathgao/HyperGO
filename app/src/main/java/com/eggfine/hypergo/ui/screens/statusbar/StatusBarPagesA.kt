package com.eggfine.hypergo.ui.screens.statusbar

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.BatteryVisualStyle
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SignalIconStyle
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoClockTokenChips
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoStatusBarLivePreview
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.HyperGoVisualStyleSelector
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.rememberBatteryStyleOptions
import com.eggfine.hypergo.ui.designsystem.rememberSignalStyleOptions
import com.eggfine.hypergo.ui.designsystem.rememberWifiStyleOptions
import kotlin.math.roundToInt

@Composable
private fun FeedbackToastCard(message: String?) {
    if (LocalUiStyle.current == UiStyle.MIUIX || message.isNullOrBlank()) return
    HyperGoCard {
        M3Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = LocalHyperGoColors.current.secondaryText,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
fun ClockAndFontPage(
    config: StatusBarConfig,
    bannerMessage: String?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item { FeedbackToastCard(bannerMessage) }

        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("时钟")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "自定义状态栏时钟",
                    checked = config.clockEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(clockEnabled = v) } }
                )
                if (config.clockEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "极客模式",
                        summary = "手动填写日期时间格式串",
                        checked = config.clockGeekMode,
                        onCheckedChange = { v -> onUpdate { it.copy(clockGeekMode = v) } }
                    )
                    if (!config.clockGeekMode) {
                        HyperGoDivider()
                        HyperGoSwitchItem(
                            title = "显示秒数",
                            checked = config.clockShowSeconds,
                            onCheckedChange = { v -> onUpdate { it.copy(clockShowSeconds = v) } }
                        )
                        HyperGoDivider()
                        HyperGoSwitchItem(
                            title = "小时补零",
                            checked = config.clockLeadingZero,
                            onCheckedChange = { v -> onUpdate { it.copy(clockLeadingZero = v) } }
                        )
                        HyperGoDivider()
                        HyperGoSwitchItem(
                            title = "显示 AM/PM",
                            checked = config.clockShowAmPm,
                            onCheckedChange = { v -> onUpdate { it.copy(clockShowAmPm = v) } }
                        )
                    }
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "固定宽度防抖动",
                        checked = config.clockFixedWidth,
                        onCheckedChange = { v -> onUpdate { it.copy(clockFixedWidth = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "禁用过渡动画",
                        checked = config.clockDisableAnim,
                        onCheckedChange = { v -> onUpdate { it.copy(clockDisableAnim = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "修复深浅色异常",
                        checked = config.clockFixColor,
                        onCheckedChange = { v -> onUpdate { it.copy(clockFixColor = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "隐藏平板日期时钟",
                        checked = config.clockHidePadDate,
                        onCheckedChange = { v -> onUpdate { it.copy(clockHidePadDate = v) } }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (config.clockEnabled && config.clockGeekMode) {
            item {
                HyperGoSectionTitle("格式串")
                HyperGoCard {
                    HyperGoTextInputItem(
                        title = "状态栏时间",
                        value = config.clockPatternStatusBar,
                        placeholder = "HH:mm:ss",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternStatusBar = v) } }
                    )
                    HyperGoDivider()
                    HyperGoClockTokenChips(
                        currentPattern = config.clockPatternStatusBar,
                        onPatternChange = { pat -> onUpdate { it.copy(clockPatternStatusBar = pat) } }
                    )
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = "通知中心大时钟",
                        value = config.clockPatternBig,
                        placeholder = "HH:mm:ss",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternBig = v) } }
                    )
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = "日期格式",
                        value = config.clockPatternDate,
                        placeholder = "M月d日 E",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternDate = v) } }
                    )
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = "横屏时间",
                        value = config.clockPatternLandscape,
                        placeholder = "HH:mm",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternLandscape = v) } }
                    )
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = "控制中心日期",
                        value = config.clockPatternCcDate,
                        placeholder = "M月d日 E",
                        onValueConfirm = { v -> onUpdate { it.copy(clockPatternCcDate = v) } }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        if (config.clockEnabled) {
            item {
                HyperGoSectionTitle("排版")
                HyperGoCard {
                    HyperGoSliderItem(
                        title = "字号",
                        value = config.clockCustomSizeSp,
                        valueRange = 0f..24f,
                        defaultValue = 0f,
                        unitSuffix = "sp",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { if (it < 1f) "默认" else "%.1f sp".format((it * 2f).roundToInt() / 2f) },
                        onValueChangeFinished = { v ->
                            val snapped = if (v < 1f) 0f else (v * 2f).roundToInt() / 2f
                            onUpdate { it.copy(clockCustomSizeSp = snapped) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "左内边距",
                        value = config.clockPaddingStartDp.toFloat(),
                        valueRange = -1f..24f,
                        defaultValue = -1f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { if (it < 0f) "默认" else "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(clockPaddingStartDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "右内边距",
                        value = config.clockPaddingEndDp.toFloat(),
                        valueRange = -1f..24f,
                        defaultValue = -1f,
                        unitSuffix = "dp",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { if (it < 0f) "默认" else "${it.roundToInt()} dp" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(clockPaddingEndDp = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = "双排对齐",
                        options = listOf("左对齐", "居中", "右对齐"),
                        selectedIndex = config.clockAlignMode,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(clockAlignMode = idx) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "行间距",
                        value = config.clockLineSpacing,
                        valueRange = 0.6f..1.6f,
                        defaultValue = 1.0f,
                        unitSuffix = "x",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "%.2fx".format((it * 20f).roundToInt() / 20f) },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(clockLineSpacing = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        item {
            HyperGoSectionTitle("全局可变字体与字重")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "启用可变字体",
                    checked = config.fontEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(fontEnabled = v) } }
                )
                if (config.fontEnabled) {
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = "字体来源",
                        options = listOf("系统默认", "系统 MiSansVF", "自定义字体文件"),
                        selectedIndex = config.fontMode,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(fontMode = idx) } }
                    )
                    if (config.fontMode == 2) {
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = "导入字体文件（.ttf / .otf）",
                            trailingText = "选择",
                            onClick = { onImportFile(PrefKeys.REMOTE_FILE_CUSTOM_FONT, arrayOf("*/*")) }
                        )
                    }
                    val weights: List<Triple<String, Int, (StatusBarConfig, Int) -> StatusBarConfig>> = listOf(
                        Triple("状态栏时间", config.fontWeightClock) { c, w -> c.copy(fontWeightClock = w) },
                        Triple("状态栏日期", config.fontWeightDate) { c, w -> c.copy(fontWeightDate = w) },
                        Triple("通知中心大时间", config.fontWeightBigClock) { c, w -> c.copy(fontWeightBigClock = w) },
                        Triple("控制中心日期", config.fontWeightCcDate) { c, w -> c.copy(fontWeightCcDate = w) },
                        Triple("锁屏运营商", config.fontWeightCarrier) { c, w -> c.copy(fontWeightCarrier = w) },
                        Triple("移动网络类型", config.fontWeightMobileType) { c, w -> c.copy(fontWeightMobileType = w) },
                        Triple("电池百分比", config.fontWeightBattery) { c, w -> c.copy(fontWeightBattery = w) },
                        Triple("实时网速", config.fontWeightNetSpeed) { c, w -> c.copy(fontWeightNetSpeed = w) }
                    )
                    weights.forEach { (label, wVal, updater) ->
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = label,
                            value = wVal.toFloat(),
                            valueRange = 0f..900f,
                            defaultValue = 0f,
                            unitSuffix = "",
                            isInteger = true,
                            liveUpdateWhileDragging = true,
                            valueLabel = {
                                val w = (it / 10f).roundToInt() * 10
                                if (w < 100) "默认" else "$w"
                            },
                            onValueChangeFinished = { v ->
                                val snapped = ((v / 10f).roundToInt() * 10).let { if (it < 100) 0 else it }
                                onUpdate { updater(it, snapped) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MobileNetworkPage(
    config: StatusBarConfig,
    bannerMessage: String?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit
) {
    var expandTypeMap by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item { FeedbackToastCard(bannerMessage) }

        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("5G / 网络类型文本")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "自定义网络类型文本",
                    checked = config.mobileCustomTypeEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileCustomTypeEnabled = v) } }
                )
                if (config.mobileCustomTypeEnabled) {
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "一键将 5G 显示为 5G-A",
                        onClick = {
                            onUpdate { c ->
                                val list = c.mobileCustomTypeNames.toMutableList()
                                while (list.size < StatusBarCatalog.defaultMobileTypeNames.size) {
                                    list.add(StatusBarCatalog.defaultMobileTypeNames[list.size])
                                }
                                list[7] = "LTE+"
                                list[10] = "5G-A"
                                list[11] = "5G-A"
                                list[12] = "5G-A"
                                c.copy(mobileCustomTypeNames = list)
                            }
                        }
                    )
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = if (expandTypeMap) "收起 15 项映射表" else "编辑 15 项映射表",
                        trailingText = if (expandTypeMap) "收起" else "展开",
                        onClick = { expandTypeMap = !expandTypeMap }
                    )
                    if (expandTypeMap) {
                        StatusBarCatalog.mobileTypeLabels.forEachIndexed { idx, label ->
                            HyperGoDivider()
                            HyperGoTextInputItem(
                                title = label,
                                value = config.mobileCustomTypeNames.getOrElse(idx) { "" },
                                placeholder = StatusBarCatalog.defaultMobileTypeNames[idx],
                                onValueConfirm = { newText ->
                                    onUpdate { c ->
                                        val updated = c.mobileCustomTypeNames.toMutableList()
                                        while (updated.size <= idx) {
                                            updated.add(StatusBarCatalog.defaultMobileTypeNames.getOrElse(updated.size) { "" })
                                        }
                                        updated[idx] = newText
                                        c.copy(mobileCustomTypeNames = updated)
                                    }
                                }
                            )
                        }
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = "恢复默认映射",
                            onClick = {
                                onUpdate { it.copy(mobileCustomTypeNames = StatusBarCatalog.defaultMobileTypeNames) }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("网络类型外观与布局")
            HyperGoCard {
                HyperGoDropdownItem(
                    title = "独立网络类型图标",
                    options = listOf("默认", "强制开启", "强制关闭"),
                    selectedIndex = config.mobileStandaloneType,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(mobileStandaloneType = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "网络类型移至信号右侧",
                    checked = config.mobileSwapTypeSignal,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileSwapTypeSignal = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "类型字体",
                    options = MobileTypeFontStyle.entries.map { it.label },
                    selectedIndex = config.mobileTypeFontMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(mobileTypeFontMode = idx) } }
                )
                if (config.mobileTypeFontMode == MobileTypeFontStyle.CUSTOM_FILE.code) {
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "导入类型字体文件（.ttf / .otf）",
                        trailingText = "选择",
                        onClick = { onImportFile(PrefKeys.REMOTE_FILE_MOBILE_TYPE_FONT, arrayOf("*/*")) }
                    )
                }
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "类型字重",
                    value = config.mobileTypeFontWeight.toFloat(),
                    valueRange = 0f..900f,
                    defaultValue = 0f,
                    unitSuffix = "",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = {
                        val w = (it / 10f).roundToInt() * 10
                        if (w < 100) "默认" else "$w"
                    },
                    onValueChangeFinished = { v ->
                        val snapped = ((v / 10f).roundToInt() * 10).let { if (it < 100) 0 else it }
                        onUpdate { it.copy(mobileTypeFontWeight = snapped) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "字体宽度",
                    value = config.mobileTypeWidthScale,
                    valueRange = 0.70f..1.20f,
                    defaultValue = 1.0f,
                    unitSuffix = "x",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { "%.2fx".format((it * 50f).roundToInt() / 50f) },
                    onValueChangeFinished = { v ->
                        onUpdate { it.copy(mobileTypeWidthScale = (v * 50f).roundToInt() / 50f) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "类型字号",
                    value = if (config.mobileTypeSizeSp < 6f) 5.5f else config.mobileTypeSizeSp.coerceIn(6f, 18f),
                    valueRange = 5.5f..18f,
                    defaultValue = 5.5f,
                    unitSuffix = "sp",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 6f) "默认" else "%.1f sp".format((it * 2f).roundToInt() / 2f) },
                    onValueChangeFinished = { v ->
                        val snapped = if (v < 6f) 0f else (v * 2f).roundToInt() / 2f
                        onUpdate { it.copy(mobileTypeSizeSp = snapped) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "垂直偏移",
                    value = config.mobileTypeOffsetYDp,
                    valueRange = -4f..4f,
                    defaultValue = 0f,
                    unitSuffix = "dp",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { "%.1f dp".format((it * 2f).roundToInt() / 2f) },
                    onValueChangeFinished = { v ->
                        onUpdate { it.copy(mobileTypeOffsetYDp = (v * 2f).roundToInt() / 2f) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("SIM 卡显隐")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "仅显示上网卡",
                    checked = config.mobileOnlyDataSim,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileOnlyDataSim = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏 SIM 卡 1",
                    checked = config.mobileHideSim1,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideSim1 = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏 SIM 卡 2",
                    checked = config.mobileHideSim2,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideSim2 = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏无 SIM 卡图标",
                    checked = config.mobileHideNoSim,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideNoSim = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("隐藏附属图标")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "隐藏网络类型（5G/4G）",
                    checked = config.mobileHideType,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideType = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "连接 Wi-Fi 时隐藏网络类型",
                    checked = config.mobileHideTypeOnWifi,
                    onCheckedChange = { v ->
                        onUpdate { it.copy(mobileHideTypeOnWifi = v, stackedSignalHideOnWifi = v) }
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏上下行箭头",
                    checked = config.mobileHideActivity,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideActivity = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏漫游图标",
                    checked = config.mobileHideRoam,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideRoam = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏小漫游角标",
                    checked = config.mobileHideSmallRoam,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideSmallRoam = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "全局屏蔽漫游提示",
                    checked = config.mobileDisableGlobalRoam,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileDisableGlobalRoam = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏 VoLTE",
                    checked = config.mobileHideVolte,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideVolte = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏 VoLTE 无服务",
                    checked = config.mobileHideVolteNoService,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideVolteNoService = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏 VoWiFi",
                    checked = config.mobileHideVowifi,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideVowifi = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏高清通话（HD）",
                    checked = config.mobileHideHd,
                    onCheckedChange = { v -> onUpdate { it.copy(mobileHideHd = v) } }
                )
            }
        }
    }
}

@Composable
fun StackedSignalPage(
    config: StatusBarConfig,
    bannerMessage: String?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit,
    onOpenMobilePage: () -> Unit
) {
    val signalStyleOptions = rememberSignalStyleOptions(config)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item { FeedbackToastCard(bannerMessage) }

        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("双排 / 堆叠信号")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "启用双排堆叠信号图标",
                    checked = config.stackedSignalEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(stackedSignalEnabled = v) } }
                )
                if (config.stackedSignalEnabled) {
                    HyperGoDivider()
                    HyperGoVisualStyleSelector(
                        title = "图标风格",
                        options = signalStyleOptions,
                        selectedIndex = config.stackedSignalStyle,
                        columns = 2,
                        onSelect = { idx -> onUpdate { it.copy(stackedSignalStyle = idx) } }
                    )
                    if (config.stackedSignalStyle == SignalIconStyle.CUSTOM_SVG.code) {
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = "导入单卡 SVG",
                            trailingText = "选择",
                            onClick = { onImportFile(PrefKeys.REMOTE_FILE_SIGNAL_SINGLE_SVG, arrayOf("image/svg+xml", "*/*")) }
                        )
                        HyperGoDivider()
                        HyperGoActionItem(
                            title = "导入双卡 SVG",
                            trailingText = "选择",
                            onClick = { onImportFile(PrefKeys.REMOTE_FILE_SIGNAL_STACKED_SVG, arrayOf("image/svg+xml", "*/*")) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (config.stackedSignalEnabled) {
            item {
                HyperGoSectionTitle("尺寸与透明度")
                HyperGoCard {
                    HyperGoSliderItem(
                        title = "缩放倍率",
                        value = config.stackedSignalScale,
                        valueRange = 0.7f..1.4f,
                        defaultValue = 1.0f,
                        unitSuffix = "x",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "%.2fx".format((it * 20f).roundToInt() / 20f) },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalScale = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "前景不透明度",
                        value = config.stackedSignalFgAlpha,
                        valueRange = 0.3f..1.0f,
                        defaultValue = 1.0f,
                        unitSuffix = "",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalFgAlpha = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "背景不透明度",
                        value = config.stackedSignalBgAlpha,
                        valueRange = 0.1f..0.8f,
                        defaultValue = 0.35f,
                        unitSuffix = "",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalBgAlpha = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "无服务不透明度",
                        value = config.stackedSignalErrAlpha,
                        valueRange = 0.2f..1.0f,
                        defaultValue = 0.55f,
                        unitSuffix = "",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${(it * 100).roundToInt()}%" },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(stackedSignalErrAlpha = (v * 20f).roundToInt() / 20f) }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            item {
                HyperGoSectionTitle("网络类型集成")
                HyperGoCard {
                    HyperGoSwitchItem(
                        title = "集成小字网络类型",
                        checked = config.stackedSignalShowSmallType,
                        onCheckedChange = { v -> onUpdate { it.copy(stackedSignalShowSmallType = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "独立大字网络类型",
                        checked = config.stackedSignalShowLargeType,
                        onCheckedChange = { v -> onUpdate { it.copy(stackedSignalShowLargeType = v) } }
                    )
                    if (config.stackedSignalShowLargeType) {
                        HyperGoDivider()
                        HyperGoSliderItem(
                            title = "大字垂直偏移",
                            value = config.stackedSignalLargeTypeOffsetY,
                            valueRange = -4f..4f,
                            defaultValue = 0f,
                            unitSuffix = "dp",
                            isInteger = false,
                            liveUpdateWhileDragging = true,
                            valueLabel = { "%.1f dp".format((it * 2f).roundToInt() / 2f) },
                            onValueChangeFinished = { v ->
                                onUpdate { it.copy(stackedSignalLargeTypeOffsetY = (v * 2f).roundToInt() / 2f) }
                            }
                        )
                    }
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "类型字体、字重与字号",
                        trailingText = MobileTypeFontStyle.fromCode(config.mobileTypeFontMode).label,
                        onClick = onOpenMobilePage
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "连接 Wi-Fi 时隐藏网络类型",
                        checked = config.stackedSignalHideOnWifi || config.mobileHideTypeOnWifi,
                        onCheckedChange = { v ->
                            onUpdate { it.copy(stackedSignalHideOnWifi = v, mobileHideTypeOnWifi = v) }
                        }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "无连接时隐藏类型",
                        checked = config.stackedSignalHideDisconnected,
                        onCheckedChange = { v -> onUpdate { it.copy(stackedSignalHideDisconnected = v) } }
                    )
                }
            }
        }
    }
}

@Composable
fun WifiIconPage(
    config: StatusBarConfig,
    bannerMessage: String?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit,
    onImportFile: (String, Array<String>) -> Unit
) {
    val wifiStyleOptions = rememberWifiStyleOptions(config)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item { FeedbackToastCard(bannerMessage) }

        item {
            HyperGoStatusBarLivePreview(config = config)
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("图标风格与边距")
            HyperGoCard {
                HyperGoVisualStyleSelector(
                    title = "自定义 WLAN 图标",
                    options = wifiStyleOptions,
                    selectedIndex = config.wifiCustomIconStyle,
                    columns = 3,
                    onSelect = { idx -> onUpdate { it.copy(wifiCustomIconStyle = idx) } }
                )
                if (config.wifiCustomIconStyle == WifiIconStyle.CUSTOM_SVG.code) {
                    HyperGoDivider()
                    HyperGoActionItem(
                        title = "导入 WLAN SVG",
                        trailingText = "选择",
                        onClick = { onImportFile(PrefKeys.REMOTE_FILE_WIFI_SVG, arrayOf("image/svg+xml", "*/*")) }
                    )
                }
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "图标缩放",
                    value = config.wifiCustomIconScale,
                    valueRange = 0.7f..1.4f,
                    defaultValue = 1.0f,
                    unitSuffix = "x",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { "%.2fx".format((it * 20f).roundToInt() / 20f) },
                    onValueChangeFinished = { v ->
                        onUpdate { it.copy(wifiCustomIconScale = (v * 20f).roundToInt() / 20f) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "左内边距",
                    value = config.wifiPaddingStartDp.toFloat(),
                    valueRange = -1f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) "默认" else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(wifiPaddingStartDp = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "右内边距",
                    value = config.wifiPaddingEndDp.toFloat(),
                    valueRange = -1f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) "默认" else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(wifiPaddingEndDp = v.roundToInt()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("显示与交互")
            HyperGoCard {
                HyperGoDropdownItem(
                    title = "Wi-Fi 标准角标（5/6/7）",
                    options = listOf("默认", "强制常显", "隐藏", "自定义映射"),
                    selectedIndex = config.wifiStandardMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(wifiStandardMode = idx) } }
                )
                if (config.wifiStandardMode == 3) {
                    HyperGoDivider()
                    HyperGoTextInputItem(
                        title = "标准映射表",
                        value = config.wifiStandardCustomMap,
                        placeholder = "4:4,5:5,6:6,7:7",
                        onValueConfirm = { v -> onUpdate { it.copy(wifiStandardCustomMap = v) } }
                    )
                }
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏 Wi-Fi 信号指示箭头",
                    checked = config.wifiHideActivity,
                    onCheckedChange = { v -> onUpdate { it.copy(wifiHideActivity = v) } }
                )
                if (!config.wifiHideActivity) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "活动箭头置右",
                        checked = config.wifiActivityRight,
                        onCheckedChange = { v -> onUpdate { it.copy(wifiActivityRight = v) } }
                    )
                }
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "无网络时隐藏图标",
                    summary = "网络不可用或受限时自动收起无线图标",
                    checked = config.wifiHideUnavailable,
                    onCheckedChange = { v -> onUpdate { it.copy(wifiHideUnavailable = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "交换移动网络与 WLAN 位置",
                    summary = "将无线网络图标移至移动信号柱左侧",
                    checked = config.wifiSwapMobile,
                    onCheckedChange = { v -> onUpdate { it.copy(wifiSwapMobile = v) } }
                )
            }
        }
    }
}

@Composable
fun BatteryPage(
    config: StatusBarConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit
) {
    val batteryStyleOptions = rememberBatteryStyleOptions(config)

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
            HyperGoSectionTitle("电池样式")
            HyperGoCard {
                HyperGoVisualStyleSelector(
                    title = "状态栏样式",
                    options = batteryStyleOptions,
                    selectedIndex = config.batteryStyleStatusBar,
                    columns = 2,
                    onSelect = { idx -> onUpdate { it.copy(batteryStyleStatusBar = idx) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "控制中心样式",
                    options = BatteryVisualStyle.entries.map { it.label },
                    selectedIndex = config.batteryStyleControlCenter,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(batteryStyleControlCenter = idx) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏充电闪电图标",
                    checked = config.batteryHideChargingIcon,
                    onCheckedChange = { v -> onUpdate { it.copy(batteryHideChargingIcon = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "交换图标与百分比位置",
                    checked = config.batterySwapIconPercent,
                    onCheckedChange = { v -> onUpdate { it.copy(batterySwapIconPercent = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "百分号（%）",
                    options = listOf("默认", "匹配数字大小", "隐藏"),
                    selectedIndex = config.batteryMarkMode,
                    onSelectedIndexChange = { idx -> onUpdate { it.copy(batteryMarkMode = idx) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("尺寸与微调")
            HyperGoCard {
                HyperGoSliderItem(
                    title = "电池图标大小",
                    value = (config.batteryIconScale * 100f).roundToInt().toFloat().coerceIn(60f, 160f),
                    valueRange = 60f..160f,
                    defaultValue = 100f,
                    unitSuffix = "%",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = {
                        val pct = it.roundToInt().coerceIn(60, 160)
                        if (pct == 100) "100%（默认）" else "$pct%"
                    },
                    onValueChangeFinished = { v ->
                        val pct = v.roundToInt().coerceIn(60, 160)
                        onUpdate { it.copy(batteryIconScale = pct / 100f) }
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "图标与内部电量同比例缩放",
                    summary = "开启后图标缩放时内部电量数字同步按比例缩放，关闭则仅缩放图标大小",
                    checked = config.batteryIconScaleWithInsideText,
                    onCheckedChange = { v -> onUpdate { it.copy(batteryIconScaleWithInsideText = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "外显百分比字号",
                    value = config.batteryPercentSizeSp,
                    valueRange = 0f..20f,
                    defaultValue = 0f,
                    unitSuffix = "sp",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 1f) "默认" else "%.1f sp".format((it * 2f).roundToInt() / 2f) },
                    onValueChangeFinished = { v ->
                        val snapped = if (v < 1f) 0f else (v * 2f).roundToInt() / 2f
                        onUpdate { it.copy(batteryPercentSizeSp = snapped) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "内显百分比字号",
                    value = config.batteryInsideSizeSp,
                    valueRange = 0f..16f,
                    defaultValue = 0f,
                    unitSuffix = "sp",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 1f) "默认" else "%.1f sp".format((it * 2f).roundToInt() / 2f) },
                    onValueChangeFinished = { v ->
                        val snapped = if (v < 1f) 0f else (v * 2f).roundToInt() / 2f
                        onUpdate { it.copy(batteryInsideSizeSp = snapped) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "百分号垂直偏移",
                    value = config.batteryMarkOffsetYDp,
                    valueRange = -4f..4f,
                    defaultValue = 0f,
                    unitSuffix = "dp",
                    isInteger = false,
                    liveUpdateWhileDragging = true,
                    valueLabel = { "%.1f dp".format((it * 2f).roundToInt() / 2f) },
                    onValueChangeFinished = { v ->
                        onUpdate { it.copy(batteryMarkOffsetYDp = (v * 2f).roundToInt() / 2f) }
                    }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "左内边距",
                    value = config.batteryPaddingStartDp.toFloat(),
                    valueRange = -1f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) "默认" else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(batteryPaddingStartDp = v.roundToInt()) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "右内边距",
                    value = config.batteryPaddingEndDp.toFloat(),
                    valueRange = -1f..16f,
                    defaultValue = -1f,
                    unitSuffix = "dp",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { if (it < 0f) "默认" else "${it.roundToInt()} dp" },
                    onValueChangeFinished = { v -> onUpdate { it.copy(batteryPaddingEndDp = v.roundToInt()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("实时电池信息（温度 / 电流 / 功率）")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "状态栏显示实时电池信息",
                    checked = config.batteryDetailEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(batteryDetailEnabled = v) } }
                )
                if (config.batteryDetailEnabled) {
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "温度（℃）",
                        checked = config.batteryDetailShowTemp,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailShowTemp = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "电流（mA）",
                        checked = config.batteryDetailShowCurrent,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailShowCurrent = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "功率（W）",
                        checked = config.batteryDetailShowPower,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailShowPower = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "仅充电时显示",
                        checked = config.batteryDetailChargingOnly,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailChargingOnly = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "双排显示",
                        checked = config.batteryDetailDualRow,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailDualRow = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "显示在电池左侧",
                        checked = config.batteryDetailLeftSide,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailLeftSide = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "反序排列",
                        checked = config.batteryDetailReverse,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailReverse = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "电流始终显示正值",
                        checked = config.batteryDetailPositiveCurrent,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailPositiveCurrent = v) } }
                    )
                    HyperGoDivider()
                    HyperGoDropdownItem(
                        title = "电流比例修复",
                        options = listOf("自动识别", "原始值（mA）", "÷1000（μA）"),
                        selectedIndex = config.batteryDetailCurrentRatio,
                        onSelectedIndexChange = { idx -> onUpdate { it.copy(batteryDetailCurrentRatio = idx) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "温度显示小数",
                        checked = config.batteryDetailDecimalTemp,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailDecimalTemp = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "隐藏单位",
                        checked = config.batteryDetailHideUnit,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailHideUnit = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "文字加粗",
                        checked = config.batteryDetailBold,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailBold = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "固定宽度",
                        checked = config.batteryDetailFixedWidth,
                        onCheckedChange = { v -> onUpdate { it.copy(batteryDetailFixedWidth = v) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "刷新间隔",
                        value = config.batteryDetailRefreshSec.toFloat(),
                        valueRange = 1f..10f,
                        defaultValue = 2f,
                        unitSuffix = "秒",
                        isInteger = true,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "${it.roundToInt()} 秒" },
                        onValueChangeFinished = { v -> onUpdate { it.copy(batteryDetailRefreshSec = v.roundToInt()) } }
                    )
                    HyperGoDivider()
                    HyperGoSliderItem(
                        title = "字号",
                        value = config.batteryDetailTextSizeSp,
                        valueRange = 6.5f..14f,
                        defaultValue = 9.5f,
                        unitSuffix = "sp",
                        isInteger = false,
                        liveUpdateWhileDragging = true,
                        valueLabel = { "%.1f sp".format((it * 2f).roundToInt() / 2f) },
                        onValueChangeFinished = { v ->
                            onUpdate { it.copy(batteryDetailTextSizeSp = (v * 2f).roundToInt() / 2f) }
                        }
                    )
                }
            }
        }
    }
}
