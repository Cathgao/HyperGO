package com.eggfine.hypergo.hook.rules.systemui.statusbar

import com.eggfine.hypergo.hook.core.StatusBarConfig

/**
 * The settings that each feature is drawn from, for `HookConfigStore.observeStatusBar`: a change to any other leaves it
 * alone. `RefreshOnTest` names those that a feature reads but that are missing here. It cannot see what a feature takes
 * from the views of another one, so that is noted below.
 */
internal object RefreshOn {
    private fun fonts(sb: StatusBarConfig) = listOf(sb.fileRevision, sb.fontEnabled, sb.fontMode)

    fun clock(sb: StatusBarConfig): List<Any> = fonts(sb) + listOf(
        sb.fontWeightClock, sb.fontWeightDate, sb.fontWeightBigClock, sb.fontWeightCcDate, sb.fontWeightCarrier,
        sb.clockEnabled, sb.clockGeekMode, sb.clockShowSeconds, sb.clockLeadingZero, sb.clockShowAmPm,
        sb.clockFixedWidth, sb.clockDisableAnim, sb.clockFixColor, sb.clockHidePadDate,
        sb.clockPatternStatusBar, sb.clockPatternBig, sb.clockPatternDate, sb.clockPatternLandscape, sb.clockPatternCcDate,
        sb.clockCustomSizeSp, sb.clockPaddingStartDp, sb.clockPaddingEndDp, sb.clockLineSpacing, sb.clockAlignMode,
        sb.clockSegmentsEnabled, sb.clockSegments, sb.batteryDetailCurrentRatio,
        sb.centerShadeClock, sb.centerShadeDatePattern,
        sb.dualRowEnabled, sb.dualRowLayoutCode, sb.fusedIconEnabled, sb.fusedIconCode, sb.fusedInTwoRows, sb.notifTwoLines
    )

    /** The large clock of the shade comes out of the small one, whose size it measures. */
    fun rows(sb: StatusBarConfig): List<Any> = clock(sb) + listOf(
        sb.rowScale, sb.rowOffsetYDp, sb.dualRowTopScale, sb.dualRowDistanceDp, sb.centerShadeClockScale
    )

    fun margins(sb: StatusBarConfig): List<Any> = listOf(sb.rowLeftMarginDp, sb.rowRightMarginDp)

    /** For the icons of the system and for the one that takes their place, as both work on the same views. */
    fun mobile(sb: StatusBarConfig): List<Any> = fonts(sb) + listOf(
        sb.mobileHideSim1, sb.mobileHideSim2, sb.mobileOnlyDataSim, sb.mobileHideOnWifi,
        sb.mobileCustomTypeEnabled, sb.mobileCustomTypeNames, sb.mobileStandaloneType, sb.fiveGa,
        sb.mobileTypeFontMode, sb.mobileTypeFontWeight, sb.fontWeightMobileType, sb.mobileTypeWidthScale,
        sb.mobileTypeSizeSp, sb.mobileTypeOffsetYDp, sb.mobileSwapTypeSignal,
        sb.mobileHideType, sb.mobileHideTypeOnWifi, sb.mobileHideActivity,
        sb.mobileHideRoam, sb.mobileHideSmallRoam, sb.mobileDisableGlobalRoam,
        sb.mobileHideVolte, sb.mobileHideVolteNoService, sb.mobileHideVowifi, sb.mobileHideHd,
        sb.stackedSignalEnabled, sb.stackedSignalStyle, sb.stackedSignalScale,
        sb.stackedSignalFgAlpha, sb.stackedSignalBgAlpha, sb.stackedSignalErrAlpha,
        sb.stackedSignalShowSmallType, sb.stackedSignalShowLargeType, sb.stackedSignalLargeTypeOffsetY,
        sb.stackedSignalCondensedFont, sb.stackedSignalHideDisconnected, sb.stackedSignalHideOnWifi
    )

    fun wifi(sb: StatusBarConfig): List<Any> = listOf(
        sb.fileRevision, sb.wifiCustomIconStyle, sb.wifiCustomIconScale,
        sb.wifiStandardMode, sb.wifiStandardCustomMap, sb.wifiHideActivity, sb.wifiActivityRight,
        sb.wifiHideUnavailable, sb.wifiPaddingStartDp, sb.wifiPaddingEndDp
    )

    fun battery(sb: StatusBarConfig): List<Any> = fonts(sb) + listOf(
        sb.fontWeightBattery, sb.fontWeightNetSpeed, sb.fontWeightClock, sb.fusedIconEnabled,
        sb.batteryStyleStatusBar, sb.batteryStyleControlCenter, sb.batteryHideChargingIcon, sb.batterySwapIconPercent,
        sb.batteryPercentSizeSp, sb.batteryInsideSizeSp, sb.batteryIconScale, sb.batteryIconScaleWithInsideText,
        sb.batteryMarkMode, sb.batteryMarkOffsetYDp, sb.batteryPaddingStartDp, sb.batteryPaddingEndDp,
        sb.batteryDetailEnabled, sb.batteryDetailShowTemp, sb.batteryDetailTempSource, sb.batteryDetailShowCurrent,
        sb.batteryDetailShowPower, sb.batteryDetailChargingOnly, sb.batteryDetailDualRow, sb.batteryDetailLeftSide,
        sb.batteryDetailAfterClock, sb.batteryDetailBeforeIcon, sb.batteryDetailReverse, sb.batteryDetailPositiveCurrent,
        sb.batteryDetailCurrentRatio, sb.batteryDetailDecimalTemp, sb.batteryDetailHideUnit, sb.batteryDetailRefreshSec,
        sb.batteryDetailTextSizeSp, sb.batteryDetailBold, sb.batteryDetailFixedWidth,
        sb.iconCustomOrderEnabled, sb.iconCustomOrder, sb.wifiSwapMobile, sb.dualRowEnabled, sb.dualRowLayoutCode
    )

    fun netSpeed(sb: StatusBarConfig): List<Any> = fonts(sb) + listOf(
        sb.fontWeightNetSpeed, sb.netSpeedEnabled, sb.netSpeedStyle, sb.netSpeedUnitStyle, sb.netSpeedRefreshSec,
        sb.netSpeedScale, sb.netSpeedAutoHide, sb.netSpeedHideThresholdKb, sb.netSpeedSwapIcon, sb.netSpeedAlignMode
    )

    /** Which icons there are, where and in what order. Shared, as the order and the combined icon both set what is visible. */
    fun icons(sb: StatusBarConfig): List<Any> = listOf(
        sb.ignoreSysIconHide, sb.hiddenStatusBarSlots, sb.hiddenControlCenterSlots, sb.mobileHideNoSim, sb.alarmPreRingHours,
        sb.iconCustomOrderEnabled, sb.iconCustomOrder, sb.iconAutoMoveInvisible, sb.wifiSwapMobile,
        sb.leftContainerEnabled, sb.leftContainerUnlockedOnly, sb.leftContainerSlots, sb.leftContainerBlockSlots,
        sb.compoundIconEnabled, sb.compoundIconPriority,
        sb.dualRowEnabled, sb.dualRowLayoutCode
    )

    /**
     * The texts look like the clock, and the hardware info beside it moves into the rows. The rest is followed before every frame.
     *
     * An icon at the start of the first row is put in anew each time. Only then does HyperOS ask whether to show its parts,
     * so what hides those is here as well.
     */
    fun dualRow(sb: StatusBarConfig): List<Any> = clock(sb) + listOf(
        sb.dualRowEnabled, sb.dualRowLayoutCode, sb.dualRowTopScale, sb.dualRowBottomScale, sb.dualRowDistanceDp,
        sb.dualRowItemGapDp, sb.dualRowBottomInsetDp, sb.rowScale, sb.rowOffsetYDp,
        sb.notifTwoLines, sb.fusedIconEnabled, sb.fusedInTwoRows, sb.batteryDetailEnabled, sb.batteryDetailAfterClock,
        sb.mobileHideType, sb.mobileStandaloneType, sb.mobileHideActivity, sb.mobileHideRoam, sb.mobileHideSmallRoam,
        sb.mobileDisableGlobalRoam, sb.mobileHideVolteNoService, sb.mobileHideVowifi, sb.mobileHideHd, sb.stackedSignalEnabled,
        sb.wifiHideActivity, sb.wifiStandardMode, sb.wifiActivityRight
    )

    /** They stay level with the clock, in a row that has a scale of its own. */
    fun notificationLines(sb: StatusBarConfig): List<Any> = listOf(
        sb.notifTwoLines, sb.notifIconScale, sb.notifMaxIcons, sb.dualRowDistanceDp,
        sb.rowScale, sb.dualRowTopScale
    )

    fun fusedIcon(sb: StatusBarConfig): List<Any> = fonts(sb) + listOf(
        sb.fontWeightBattery, sb.fusedIconEnabled, sb.fusedIconCode, sb.fusedHidesOriginals, sb.fiveGa,
        sb.mobileHideSim1, sb.mobileHideSim2, sb.mobileOnlyDataSim,
        sb.clockEnabled, sb.clockSegmentsEnabled, sb.clockSegments, sb.dualRowEnabled, sb.dualRowLayoutCode,
        sb.fusedInTwoRows, sb.notifTwoLines
    )

    /** The space that is kept free for the island makes up for a margin that is wider on one side. */
    fun island(sb: StatusBarConfig): List<Any> = margins(sb) + listOf(
        sb.islandAlwaysOn, sb.islandAlwaysOnWidthDp, sb.islandAlwaysOnHeightDp, sb.islandAlwaysOnTopMarginDp,
        sb.islandTapFeedback, sb.islandUnlockWhitelist, sb.islandUnlockMediaMiniWindow, sb.hideStrongToast
    )
}
