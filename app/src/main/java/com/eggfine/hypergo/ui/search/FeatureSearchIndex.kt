package com.eggfine.hypergo.ui.search

import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage

/**
 * Searchable entry for global instant feature search across all 56 Pure HyperOS 4 scopes & 75 strategies.
 * `title` matches the exact row title inside `targetPage` so `openSubPageFromSearch` can scroll
 * to and highlight the matching item accurately. Boolean entries also expose inline toggles.
 */
data class SearchableFeature(
    val id: String,
    val title: String,
    val groupLabel: String,
    val keywords: String,
    val targetPage: HyperGoSubPage,
    val getStatusBarBool: ((StatusBarConfig) -> Boolean)? = null,
    val setStatusBarBool: ((StatusBarConfig, Boolean) -> StatusBarConfig)? = null,
    val getSystemBool: ((SystemModulesConfig) -> Boolean)? = null,
    val setSystemBool: ((SystemModulesConfig, Boolean) -> SystemModulesConfig)? = null
) {
    fun matches(query: String): Boolean {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        val haystack = "$title $groupLabel $keywords".lowercase()
        return tokens.all { haystack.contains(it) }
    }
}

object FeatureSearchIndex {
    private fun toggleMarketTab(
        config: SystemModulesConfig,
        tag: String,
        hidden: Boolean
    ): SystemModulesConfig {
        val next = config.market.hiddenTabs.toMutableSet()
        if (hidden) next.add(tag) else next.remove(tag)
        return config.copy(market = config.market.copy(hiddenTabs = next))
    }

    val allFeatures: List<SearchableFeature> = listOf(
        // === 1. 状态栏与超级岛：时钟与字体 ===
        SearchableFeature(
            id = "sb_row_scale",
            title = "整行大小",
            groupLabel = "整行大小与位置",
            keywords = "状态栏整体缩放 所有图标大小 整行缩放 图标放大 图标缩小 状态栏大小",
            targetPage = HyperGoSubPage.STATUSBAR_ROW
        ),
        SearchableFeature(
            id = "sb_row_offset_y",
            title = "整行垂直位置",
            groupLabel = "整行大小与位置",
            keywords = "状态栏整体上移 下移 垂直偏移 图标位置 整行位置 高度对齐",
            targetPage = HyperGoSubPage.STATUSBAR_ROW
        ),
        SearchableFeature(
            id = "clock_en",
            title = "自定义状态栏时钟",
            groupLabel = "时钟与字体",
            keywords = "时钟 时间 状态栏时钟自定义 clock format",
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockEnabled },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = v) }
        ),
        SearchableFeature(
            id = "clock_sec",
            title = "显示秒数",
            groupLabel = "时钟与字体",
            keywords = "时钟显秒 秒钟 实时刷新 seconds ss",
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockShowSeconds },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockShowSeconds = v) }
        ),
        SearchableFeature(
            id = "clock_zero",
            title = "小时补零",
            groupLabel = "时钟与字体",
            keywords = "小时前导补零 前导0 09 hh",
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockLeadingZero },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockLeadingZero = v) }
        ),
        SearchableFeature(
            id = "clock_ampm",
            title = "显示 AM/PM",
            groupLabel = "时钟与字体",
            keywords = "上午 下午 am pm 12小时 十二小时",
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockShowAmPm },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockShowAmPm = v) }
        ),
        SearchableFeature(
            id = "clock_geek",
            title = "极客模式",
            groupLabel = "时钟与字体",
            keywords = "时钟极客格式串 自定义格式 日期 星期 双排时钟 通知中心大时钟 控制中心日期 simpledateformat",
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockGeekMode },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockGeekMode = v) }
        ),
        SearchableFeature(
            id = "clock_fix_color",
            title = "修复深浅色异常",
            groupLabel = "时钟与字体",
            keywords = "时钟反色 颜色 深色 浅色 白底黑字",
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.clockFixColor },
            setStatusBarBool = { c, v -> c.copy(clockEnabled = true, clockFixColor = v) }
        ),
        SearchableFeature(
            id = "clock_size",
            title = "字号",
            groupLabel = "时钟与字体",
            keywords = "时钟字号 大小 内边距 间距 padding 行距 双排对齐",
            targetPage = HyperGoSubPage.CLOCK_FONT
        ),
        SearchableFeature(
            id = "font_vf",
            title = "启用可变字体",
            groupLabel = "时钟与字体",
            keywords = "全局可变字体与字重 粗细 misans vf wght ttf otf 运营商字重 电量字重 网速字重",
            targetPage = HyperGoSubPage.CLOCK_FONT,
            getStatusBarBool = { it.fontEnabled },
            setStatusBarBool = { c, v -> c.copy(fontEnabled = v) }
        ),

        // === 1. 状态栏与超级岛：移动网络与 5G ===
        SearchableFeature(
            id = "mobile_5g_text",
            title = "自定义网络类型文本",
            groupLabel = "移动网络与 5G",
            keywords = "5g 5ga 5g-a 5g+ 4g 4g+ lte 图标文字 映射",
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileCustomTypeEnabled },
            setStatusBarBool = { c, v -> c.copy(mobileCustomTypeEnabled = v) }
        ),
        SearchableFeature(
            id = "mobile_standalone",
            title = "独立网络类型图标",
            groupLabel = "移动网络与 5G",
            keywords = "大图标 独立 5g字号 类型字号 类型字体 字重 粗细 宽度 窄体 misans roboto sfpro 垂直偏移",
            targetPage = HyperGoSubPage.MOBILE
        ),
        SearchableFeature(
            id = "mobile_swap",
            title = "网络类型移至信号右侧",
            groupLabel = "移动网络与 5G",
            keywords = "左右互换 交换 位置 右边 右侧 信号右边 5g右边 顺序",
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileSwapTypeSignal },
            setStatusBarBool = { c, v -> c.copy(mobileSwapTypeSignal = v) }
        ),
        SearchableFeature(
            id = "mobile_only_data_sim",
            title = "仅显示上网卡",
            groupLabel = "移动网络与 5G",
            keywords = "双卡 副卡 流量卡 隐藏sim1 隐藏sim2 无sim卡",
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileOnlyDataSim },
            setStatusBarBool = { c, v -> c.copy(mobileOnlyDataSim = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_type_wifi",
            title = "连接 Wi-Fi 时隐藏网络类型",
            groupLabel = "移动网络与 5G",
            keywords = "wifi wlan 连接wifi 不显示网络类型 隐藏5g 隐藏4g",
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideTypeOnWifi },
            setStatusBarBool = { c, v -> c.copy(mobileHideTypeOnWifi = v, stackedSignalHideOnWifi = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_act",
            title = "隐藏上下行箭头",
            groupLabel = "移动网络与 5G",
            keywords = "移动网络 活动指示器 箭头 上下行",
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideActivity },
            setStatusBarBool = { c, v -> c.copy(mobileHideActivity = v) }
        ),
        SearchableFeature(
            id = "mobile_hide_hd",
            title = "隐藏高清通话（HD）",
            groupLabel = "移动网络与 5G",
            keywords = "hd volte vowifi 漫游 附属图标 高清语音",
            targetPage = HyperGoSubPage.MOBILE,
            getStatusBarBool = { it.mobileHideHd },
            setStatusBarBool = { c, v -> c.copy(mobileHideHd = v) }
        ),

        // === 1. 状态栏与超级岛：双排信号、WLAN、电池、网速、排序、左移、常驻岛 ===
        SearchableFeature(
            id = "stacked_sig",
            title = "启用双排堆叠信号图标",
            groupLabel = "双排信号图标",
            keywords = "双排 堆叠 双卡 信号柱 ios26 ios27 果味 svg 缩放 透明度",
            targetPage = HyperGoSubPage.STACKED_SIGNAL,
            getStatusBarBool = { it.stackedSignalEnabled },
            setStatusBarBool = { c, v -> c.copy(stackedSignalEnabled = v) }
        ),
        SearchableFeature(
            id = "wifi_std",
            title = "Wi-Fi 标准角标（5/6/7）",
            groupLabel = "WLAN 图标",
            keywords = "wifi6 wifi7 wlan 标准 代数 数字 角标 常显 隐藏",
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "wifi_act",
            title = "隐藏 Wi-Fi 信号指示箭头",
            groupLabel = "WLAN 图标",
            keywords = "wifi wlan 箭头 上下行 信号指示箭头 活动箭头",
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiHideActivity },
            setStatusBarBool = { c, v -> c.copy(wifiHideActivity = v) }
        ),
        SearchableFeature(
            id = "wifi_swap_mobile",
            title = "交换移动网络与 WLAN 位置",
            groupLabel = "WLAN 图标",
            keywords = "wifi 信号 位置互换 左移 右移 ios顺序",
            targetPage = HyperGoSubPage.WIFI,
            getStatusBarBool = { it.wifiSwapMobile },
            setStatusBarBool = { c, v -> c.copy(wifiSwapMobile = v) }
        ),
        SearchableFeature(
            id = "wifi_custom",
            title = "自定义 WLAN 图标",
            groupLabel = "WLAN 图标",
            keywords = "wifi wlan svg 缩放 ios26 ios27 无线风格",
            targetPage = HyperGoSubPage.WIFI
        ),
        SearchableFeature(
            id = "bat_style",
            title = "状态栏样式",
            groupLabel = "电池与电量",
            keywords = "电池样式 仅图标 仅数字 百分比内显 百分比外显 顶部细条 top line 隐藏电池 控制中心电池",
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale",
            title = "电池图标大小",
            groupLabel = "电池与电量",
            keywords = "电池大小 电池缩放 电池图标缩放 放大 缩小 电池尺寸",
            targetPage = HyperGoSubPage.BATTERY
        ),
        SearchableFeature(
            id = "bat_icon_scale_inside",
            title = "图标与内部电量同比例缩放",
            groupLabel = "电池与电量",
            keywords = "电池大小 电池缩放 电池图标缩放 内部电量 内显数字 同比例缩放",
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryIconScaleWithInsideText },
            setStatusBarBool = { c, v -> c.copy(batteryIconScaleWithInsideText = v) }
        ),
        SearchableFeature(
            id = "bat_hide_chg",
            title = "隐藏充电闪电图标",
            groupLabel = "电池与电量",
            keywords = "充电 闪电 电池图标 百分号",
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryHideChargingIcon },
            setStatusBarBool = { c, v -> c.copy(batteryHideChargingIcon = v) }
        ),
        SearchableFeature(
            id = "bat_detail",
            title = "状态栏显示实时电池信息",
            groupLabel = "电池与电量",
            keywords = "温度 电流 功率 功耗 瓦数 w ma 充电信息 实时电池详情",
            targetPage = HyperGoSubPage.BATTERY,
            getStatusBarBool = { it.batteryDetailEnabled },
            setStatusBarBool = { c, v -> c.copy(batteryDetailEnabled = v) }
        ),
        SearchableFeature(
            id = "netspeed_en",
            title = "自定义实时网速",
            groupLabel = "实时网速",
            keywords = "网速 速率 单排 双排 上下行分离 刷新间隔 单位 箭头 三角 kb mb",
            targetPage = HyperGoSubPage.NET_SPEED,
            getStatusBarBool = { it.netSpeedEnabled },
            setStatusBarBool = { c, v -> c.copy(netSpeedEnabled = v) }
        ),
        SearchableFeature(
            id = "netspeed_autohide",
            title = "低网速自动隐藏",
            groupLabel = "实时网速",
            keywords = "网速隐藏 慢速阈值 空闲隐藏",
            targetPage = HyperGoSubPage.NET_SPEED,
            getStatusBarBool = { it.netSpeedAutoHide },
            setStatusBarBool = { c, v -> c.copy(netSpeedEnabled = true, netSpeedAutoHide = v) }
        ),
        SearchableFeature(
            id = "notif_max_icons",
            title = "最大通知图标数量",
            groupLabel = "图标显隐与排序",
            keywords = "通知图标 数量上限 更多通知 折叠 点号",
            targetPage = HyperGoSubPage.ICON_TUNER
        ),
        SearchableFeature(
            id = "icon_order",
            title = "启用图标自定义排序",
            groupLabel = "图标显隐与排序",
            keywords = "拖拽排序 图标顺序 蓝牙 nfc 耳机 定位 热点 vpn 飞行 闹钟 静音 勿扰 澎湃智联 隐藏图标",
            targetPage = HyperGoSubPage.ICON_TUNER,
            getStatusBarBool = { it.iconCustomOrderEnabled },
            setStatusBarBool = { c, v -> c.copy(iconCustomOrderEnabled = v) }
        ),
        SearchableFeature(
            id = "icon_ignore_sys_hide",
            title = "忽略系统图标隐藏设置",
            groupLabel = "图标显隐与排序",
            keywords = "系统隐藏 强制显示 状态栏图标",
            targetPage = HyperGoSubPage.ICON_TUNER,
            getStatusBarBool = { it.ignoreSysIconHide },
            setStatusBarBool = { c, v -> c.copy(ignoreSysIconHide = v) }
        ),
        SearchableFeature(
            id = "left_container",
            title = "启用左侧状态图标容器",
            groupLabel = "左移与组合图标",
            keywords = "状态图标左移 左侧 时钟旁 闹钟左移 勿扰左移 静音左移",
            targetPage = HyperGoSubPage.LEFT_COMPOUND,
            getStatusBarBool = { it.leftContainerEnabled },
            setStatusBarBool = { c, v -> c.copy(leftContainerEnabled = v) }
        ),
        SearchableFeature(
            id = "compound_icon",
            title = "单槽合并显示",
            groupLabel = "左移与组合图标",
            keywords = "组合图标 合并 优先级 勿扰 静音 闹钟 定位",
            targetPage = HyperGoSubPage.LEFT_COMPOUND,
            getStatusBarBool = { it.compoundIconEnabled },
            setStatusBarBool = { c, v -> c.copy(compoundIconEnabled = v) }
        ),
        SearchableFeature(
            id = "island_always_on",
            title = "开启超级岛常驻",
            groupLabel = "超级岛常驻与状态栏手势",
            keywords = "超级岛常驻 宽度 高度 顶部微调 灵动岛 iphone 果味 胶囊 药丸 居中",
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.islandAlwaysOn },
            setStatusBarBool = { c, v -> c.copy(islandAlwaysOn = v) }
        ),
        SearchableFeature(
            id = "island_wl",
            title = "解除超级岛 / 焦点通知白名单",
            groupLabel = "超级岛常驻与状态栏手势",
            keywords = "超级岛 灵动岛 焦点通知 白名单 任意应用 上岛",
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.islandUnlockWhitelist },
            setStatusBarBool = { c, v -> c.copy(islandUnlockWhitelist = v) }
        ),
        SearchableFeature(
            id = "island_media_mw",
            title = "解除媒体超级岛下拉小窗白名单",
            groupLabel = "超级岛常驻与状态栏手势",
            keywords = "媒体岛 音乐岛 下拉小窗 小窗白名单",
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.islandUnlockMediaMiniWindow },
            setStatusBarBool = { c, v -> c.copy(islandUnlockMediaMiniWindow = v) }
        ),
        SearchableFeature(
            id = "island_hide_toast",
            title = "隐藏灵动舞台",
            groupLabel = "超级岛常驻与状态栏手势",
            keywords = "灵动舞台 strongtoast 顶部气泡 弹窗屏蔽",
            targetPage = HyperGoSubPage.ISLAND_GESTURE,
            getStatusBarBool = { it.hideStrongToast },
            setStatusBarBool = { c, v -> c.copy(hideStrongToast = v) }
        ),
        SearchableFeature(
            id = "sb_tap_gesture",
            title = "双击空白处",
            groupLabel = "超级岛常驻与状态栏手势",
            keywords = "状态栏手势 单击空白处 双击锁屏 息屏 截屏 小窗 超级小爱 传送门 识屏 滚回顶部",
            targetPage = HyperGoSubPage.ISLAND_GESTURE
        ),
        SearchableFeature(
            id = "sb_region_sampling",
            title = "深浅色自适应采样",
            groupLabel = "超级岛常驻与状态栏手势",
            keywords = "区域采样 反色 状态栏变色 黑字 白字",
            targetPage = HyperGoSubPage.ISLAND_GESTURE
        ),

        // === 1. 状态栏与超级岛：超级岛 4.0 与锁屏手电筒 ===
        SearchableFeature(
            id = "isl4_bridge_progress",
            title = "三方进度与实时状态桥接上岛",
            groupLabel = "超级岛 4.0 与锁屏手电筒",
            keywords = "超级岛4.0 live updates 实时通知 进度通知 外卖 打车 下载 桥接上岛",
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.bridgeProgressToIsland },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(bridgeProgressToIsland = v)) }
        ),
        SearchableFeature(
            id = "isl4_ai_focus",
            title = "解除焦点通知与 AI 摘要白名单",
            groupLabel = "超级岛 4.0 与锁屏手电筒",
            keywords = "焦点通知 ai摘要 通知摘要 白名单 miui.notification",
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.unlockAiNotifSummaryAndFocus },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(unlockAiNotifSummaryAndFocus = v)) }
        ),
        SearchableFeature(
            id = "isl4_gestures",
            title = "增强超级岛多岛切换与快捷手势",
            groupLabel = "超级岛 4.0 与锁屏手电筒",
            keywords = "超级岛 多岛切换 左右滑 长按手势 灵动岛手势",
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.enhanceIslandGestures },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(enhanceIslandGestures = v)) }
        ),
        SearchableFeature(
            id = "isl4_flashlight_auto",
            title = "锁屏手电筒入口触发时自动点亮",
            groupLabel = "超级岛 4.0 与锁屏手电筒",
            keywords = "锁屏手电筒 手电筒自动开启 自动点亮 照明 flashlight",
            targetPage = HyperGoSubPage.ISLAND4_FLASHLIGHT,
            getSystemBool = { it.island4.lockscreenFlashlightAutoOn },
            setSystemBool = { c, v -> c.copy(island4 = c.island4.copy(lockscreenFlashlightAutoOn = v)) }
        ),

        // === 2. 桌面、通知与控制中心：通知与控制中心 ===
        SearchableFeature(
            id = "ncc_auto_expand",
            title = "自动展开通知详情",
            groupLabel = "通知与控制中心",
            keywords = "通知展开 自动展开 通知中心 详情展开",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.autoExpandNotifications },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(autoExpandNotifications = v)) }
        ),
        SearchableFeature(
            id = "ncc_disable_fold",
            title = "禁用不重要与历史通知折叠",
            groupLabel = "通知与控制中心",
            keywords = "不重要通知 历史通知 通知折叠 收纳夹 foldnotif",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.disableHistoryNotifFold },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(disableHistoryNotifFold = v)) }
        ),
        SearchableFeature(
            id = "ncc_pull_freeform",
            title = "允许通知下拉小窗打开",
            groupLabel = "通知与控制中心",
            keywords = "通知小窗 下拉小窗 自由小窗 横幅小窗",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.allowNotifPullDownFreeform },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(allowNotifPullDownFreeform = v)) }
        ),
        SearchableFeature(
            id = "ncc_max_count",
            title = "解除锁屏与通知栏条数上限",
            groupLabel = "通知与控制中心",
            keywords = "通知上限 锁屏通知条数 单应用通知限制",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.unlockNotifMaxCount },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(unlockNotifMaxCount = v)) }
        ),
        SearchableFeature(
            id = "ncc_mute_screen_on",
            title = "亮屏使用手机时通知自动静音",
            groupLabel = "通知与控制中心",
            keywords = "亮屏静音 解锁通知静音 免打扰 提示音",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.muteNotifWhenScreenOn },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(muteNotifWhenScreenOn = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_hide_edit",
            title = "隐藏控制中心顶栏编辑按钮",
            groupLabel = "通知与控制中心",
            keywords = "控制中心 编辑按钮 顶栏净化 editbutton",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccHideEditButton },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccHideEditButton = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_hide_carrier",
            title = "隐藏控制中心运营商名称",
            groupLabel = "通知与控制中心",
            keywords = "控制中心 运营商 中国移动 中国联通 中国电信 隐藏运营商",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccHideCarrierLabels },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccHideCarrierLabels = v)) }
        ),
        SearchableFeature(
            id = "ncc_cc_tile_cols",
            title = "快捷磁贴每行列数",
            groupLabel = "通知与控制中心",
            keywords = "控制中心 磁贴列数 5列 6列 3列 快捷开关列数",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER
        ),
        SearchableFeature(
            id = "ncc_cc_bright_vol_pct",
            title = "亮度条与音量条显示百分比",
            groupLabel = "通知与控制中心",
            keywords = "亮度百分比 音量百分比 控制中心亮度条 音量条读数",
            targetPage = HyperGoSubPage.NOTIF_CONTROL_CENTER,
            getSystemBool = { it.notifCc.ccShowBrightnessAndVolumePct },
            setSystemBool = { c, v -> c.copy(notifCc = c.notifCc.copy(ccShowBrightnessAndVolumePct = v)) }
        ),

        // === 2. 桌面、通知与控制中心：手势与最近任务 ===
        SearchableFeature(
            id = "nav_hide_bar",
            title = "隐藏底部手势提示线",
            groupLabel = "手势与最近任务",
            keywords = "小白条 手势提示线 全面屏提示线 隐藏",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.hideGestureBar },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideGestureBar = v)) }
        ),
        SearchableFeature(
            id = "nav_hide_freeform_bar",
            title = "隐藏小窗底部手势提示线",
            groupLabel = "手势与最近任务",
            keywords = "自由小窗 小窗横条 小窗小白条 隐藏",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.hideFreeformGestureBar },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideFreeformGestureBar = v)) }
        ),
        SearchableFeature(
            id = "nav_bar_height_dp",
            title = "自定义底部导航栏容器高度",
            groupLabel = "手势与最近任务",
            keywords = "导航栏高度 底部留白 小白条高度 dp",
            targetPage = HyperGoSubPage.GESTURE_NAV
        ),
        SearchableFeature(
            id = "nav_custom_size",
            title = "自定义提示线尺寸与透明度",
            groupLabel = "手势与最近任务",
            keywords = "小白条宽度 厚度 粗细 长短 透明度",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.customGestureBarSize },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customGestureBarSize = v)) }
        ),
        SearchableFeature(
            id = "nav_custom_color",
            title = "自定义提示线深浅色颜色",
            groupLabel = "手势与最近任务",
            keywords = "小白条颜色 提示线颜色 十六进制 颜色自定义",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.customGestureBarColorEnabled },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customGestureBarColorEnabled = v)) }
        ),
        SearchableFeature(
            id = "nav_edge_back_land",
            title = "横屏全屏时禁用边缘返回",
            groupLabel = "手势与最近任务",
            keywords = "横屏 防误触 游戏 视频 边缘返回手势",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.disableEdgeBackInLandscape },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(disableEdgeBackInLandscape = v)) }
        ),
        SearchableFeature(
            id = "nav_fix_pred_back",
            title = "修复预测性返回触发行程过短",
            groupLabel = "手势与最近任务",
            keywords = "预测性返回 侧滑返回 行程过短 防误触",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.fixPredictiveBackTravel },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(fixPredictiveBackTravel = v)) }
        ),
        SearchableFeature(
            id = "nav_back_haptic",
            title = "侧滑返回震动反馈模式",
            groupLabel = "手势与最近任务",
            keywords = "返回震动 触感 马达 侧滑震动",
            targetPage = HyperGoSubPage.GESTURE_NAV
        ),
        SearchableFeature(
            id = "nav_custom_back_zone",
            title = "自定义侧滑返回触发区域",
            groupLabel = "手势与最近任务",
            keywords = "返回热区 侧滑宽度 顶部不响应 防误触区域",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.customBackGestureZone },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(customBackGestureZone = v)) }
        ),
        SearchableFeature(
            id = "nav_snapshot_mask",
            title = "解除最近任务卡片安全遮罩",
            groupLabel = "手势与最近任务",
            keywords = "最近任务 多任务 模糊 遮罩 白屏 银行 隐私预览",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.disableTaskSnapshotMask },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(disableTaskSnapshotMask = v)) }
        ),
        SearchableFeature(
            id = "nav_hidden_recents",
            title = "隐藏指定应用最近任务卡片",
            groupLabel = "手势与最近任务",
            keywords = "隐藏多任务卡片 隐藏最近任务 隐私隐藏",
            targetPage = HyperGoSubPage.GESTURE_NAV
        ),
        SearchableFeature(
            id = "nav_hide_recents_clear",
            title = "隐藏最近任务底部一键清理按钮",
            groupLabel = "手势与最近任务",
            keywords = "最近任务 多任务 一键清理 清理按钮 垃圾桶 桌面 home",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.hideRecentsClearButton },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(hideRecentsClearButton = v)) }
        ),
        SearchableFeature(
            id = "nav_zero_dex_native",
            title = "启用零 DEX 桌面 Native Hook 原型",
            groupLabel = "手势与最近任务",
            keywords = "零dex rust flutter native hook libhypergo_native 原生桌面清理按钮",
            targetPage = HyperGoSubPage.GESTURE_NAV,
            getSystemBool = { it.gestureNav.enableZeroDexNativeHomePatch },
            setSystemBool = { c, v -> c.copy(gestureNav = c.gestureNav.copy(enableZeroDexNativeHomePatch = v)) }
        ),

        // === 2. 桌面、通知与控制中心：妙享背屏与负一屏 ===
        SearchableFeature(
            id = "sub_unlock_apps",
            title = "解除贴背屏与背屏应用白名单",
            groupLabel = "妙享背屏与负一屏",
            keywords = "背屏 副屏 妙享背屏 贴背屏 应用白名单 subscreencenter 小米17pro",
            targetPage = HyperGoSubPage.SUB_SCREEN,
            getSystemBool = { it.subScreen.unlockAllAppsAndPin },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(unlockAllAppsAndPin = v)) }
        ),
        SearchableFeature(
            id = "sub_live_board",
            title = "解锁背屏实时看板与全音乐歌词",
            groupLabel = "妙享背屏与负一屏",
            keywords = "背屏 副屏 实时看板 歌词 便签贴纸 网易云 qq音乐 applemusic",
            targetPage = HyperGoSubPage.SUB_SCREEN,
            getSystemBool = { it.subScreen.enableLiveBoardAndLyric },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(enableLiveBoardAndLyric = v)) }
        ),
        SearchableFeature(
            id = "sub_timeout",
            title = "自定义背屏显示超时秒数",
            groupLabel = "妙享背屏与负一屏",
            keywords = "背屏超时 背屏亮屏时间 副屏时长 常亮 秒数",
            targetPage = HyperGoSubPage.SUB_SCREEN
        ),
        SearchableFeature(
            id = "sub_pa_widgets",
            title = "解除负一屏小部件数量上限",
            groupLabel = "妙享背屏与负一屏",
            keywords = "负一屏 智能助理 小部件上限 毛玻璃 personalassistant",
            targetPage = HyperGoSubPage.SUB_SCREEN,
            getSystemBool = { it.subScreen.paUnlockUnlimitedWidgets },
            setSystemBool = { c, v -> c.copy(subScreen = c.subScreen.copy(paUnlockUnlimitedWidgets = v)) }
        ),

        // === 3. 澎湃 AI 与跨端互联：澎湃 AI 与传送门 ===
        SearchableFeature(
            id = "hai_recognize_bl",
            title = "解除小爱识屏与圈选应用黑名单",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "小爱识屏 超级小爱 圈选 传送门 黑名单 哔哩哔哩 抖音 小红书 contentcatcher",
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.unlockRecognizeBlacklist },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(unlockRecognizeBlacklist = v)) }
        ),
        SearchableFeature(
            id = "hai_writing_memory",
            title = "开放全局 AI 写作与设备记忆白名单",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "ai写作 全局写作 设备记忆 小爱记忆 aicr 白名单",
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.unlockGlobalAiWritingAndMemory },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(unlockGlobalAiWritingAndMemory = v)) }
        ),
        SearchableFeature(
            id = "hai_voice_offline",
            title = "允许无网离线录入语音唤醒词",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "语音唤醒 离线录入 小爱同学 voicetrigger",
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.voiceTriggerOfflineEnroll },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(voiceTriggerOfflineEnroll = v)) }
        ),
        SearchableFeature(
            id = "hai_no_watermark",
            title = "全链路去除澎湃 AI 与内测水印",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "ai水印 超级小爱水印 识屏水印 内测水印 去除水印",
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.removeAllAiWatermarks },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(removeAllAiWatermarks = v)) }
        ),
        SearchableFeature(
            id = "hai_any_browser",
            title = "允许 AI 搜索与复制链接用任意浏览器",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "澎湃ai 链接打开 默认浏览器 第三方浏览器 解绑小米浏览器",
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.openAiLinksInAnyBrowser },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(openAiLinksInAnyBrowser = v)) }
        ),
        SearchableFeature(
            id = "hai_portal_browser",
            title = "传送门链接使用任意浏览器打开",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "传送门 分词搜索 默认浏览器 第三方浏览器 contentextension",
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.portalOpenInAnyBrowser },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(portalOpenInAnyBrowser = v)) }
        ),
        SearchableFeature(
            id = "hai_aivs_folder",
            title = "重定向根目录 AIVS 缓存文件夹",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "aivs 小爱缓存目录 垃圾文件夹 重定向",
            targetPage = HyperGoSubPage.HYPER_AI,
            getSystemBool = { it.hyperAi.redirectAivsFolder },
            setSystemBool = { c, v -> c.copy(hyperAi = c.hyperAi.copy(redirectAivsFolder = v)) }
        ),
        SearchableFeature(
            id = "hai_xiaoai_search_url",
            title = "超级小爱自定义搜索 URL",
            groupLabel = "澎湃 AI 与传送门",
            keywords = "小爱搜索 自定义搜索引擎 google bing",
            targetPage = HyperGoSubPage.HYPER_AI
        ),

        // === 3. 澎湃 AI 与跨端互联：蓝牙、CarWith、HyperConnect ===
        SearchableFeature(
            id = "con_bt_island",
            title = "解除蓝牙快连超级岛弹窗白名单",
            groupLabel = "蓝牙与音频增强",
            keywords = "蓝牙弹窗 蓝牙超级岛 快连白名单 bluetooth",
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btUnlockIslandPopupWhitelist },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btUnlockIslandPopupWhitelist = v)) }
        ),
        SearchableFeature(
            id = "con_bt_airpods",
            title = "增强 AirPods 电量识别与耳机播报",
            groupLabel = "蓝牙与音频增强",
            keywords = "airpods 苹果耳机 蓝牙耳机电量 语音播报 响铃查找",
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btEnhanceAirPodsAndHeadset },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btEnhanceAirPodsAndHeadset = v)) }
        ),
        SearchableFeature(
            id = "con_bt_auracast",
            title = "解锁 Auracast 广播音频",
            groupLabel = "蓝牙与音频增强",
            keywords = "auracast le audio 广播音频 蓝牙音频共享",
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.btUnlockAuracast },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(btUnlockAuracast = v)) }
        ),
        SearchableFeature(
            id = "con_bt_dist_audio",
            title = "开放全机型蓝牙收音与跨端音频",
            groupLabel = "蓝牙与音频增强",
            keywords = "蓝牙麦克风 相机蓝牙收音 跨端音频流转 distaudio",
            targetPage = HyperGoSubPage.BLUETOOTH_AUDIO,
            getSystemBool = { it.connectAudio.voipUnlockBtAndDistAudio },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(voipUnlockBtAndDistAudio = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_apps",
            title = "解除车机全应用投屏白名单",
            groupLabel = "CarWith 车载互联",
            keywords = "carwith 车载互联 车机投屏 全应用投屏 carlink",
            targetPage = HyperGoSubPage.CARWITH_CONNECT,
            getSystemBool = { it.connectAudio.carWithUnlockAllApps },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithUnlockAllApps = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_model",
            title = "绕过车型黑名单与云控限制",
            groupLabel = "CarWith 车载互联",
            keywords = "carwith 车型黑名单 车机盒 云控解除",
            targetPage = HyperGoSubPage.CARWITH_CONNECT,
            getSystemBool = { it.connectAudio.carWithBypassModelAndCloud },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithBypassModelAndCloud = v)) }
        ),
        SearchableFeature(
            id = "con_carwith_fps",
            title = "解锁车机投屏高分辨率与高帧率",
            groupLabel = "CarWith 车载互联",
            keywords = "carwith 60帧 高分辨率 车机画质",
            targetPage = HyperGoSubPage.CARWITH_CONNECT,
            getSystemBool = { it.connectAudio.carWithUnlockResAndFps },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(carWithUnlockResAndFps = v)) }
        ),
        SearchableFeature(
            id = "con_hc_apple_watch",
            title = "解除 Apple Watch 通知同步白名单",
            groupLabel = "HyperConnect 跨端互通",
            keywords = "apple watch 苹果手表 通知同步 跨端互通 milink",
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcUnlockAppleWatchNotifFilter },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcUnlockAppleWatchNotifFilter = v)) }
        ),
        SearchableFeature(
            id = "con_hc_apple_relay",
            title = "增强苹果接力通话与 AI 通话摘要",
            groupLabel = "HyperConnect 跨端互通",
            keywords = "苹果生态 接力通话 ai通话摘要 hyperphone",
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcEnhanceAppleRelayAndAiSummary },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcEnhanceAppleRelayAndAiSummary = v)) }
        ),
        SearchableFeature(
            id = "con_hc_mirror",
            title = "解锁全应用跨屏流转与电脑剪贴板",
            groupLabel = "HyperConnect 跨端互通",
            keywords = "妙享桌面 跨屏流转 电脑管家 剪贴板同步 mirror",
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcUnlockMirrorCastAndClipboard },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcUnlockMirrorCastAndClipboard = v)) }
        ),
        SearchableFeature(
            id = "con_hc_lebo",
            title = "阻止生成乐播投屏垃圾目录",
            groupLabel = "HyperConnect 跨端互通",
            keywords = "乐播投屏 垃圾文件夹 lebo 投屏目录净化",
            targetPage = HyperGoSubPage.HYPER_CONNECT,
            getSystemBool = { it.connectAudio.hcBlockLeboJunkFiles },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(hcBlockLeboJunkFiles = v)) }
        ),

        // === 4. 应用净化与下载 ===
        SearchableFeature(
            id = "pkg_ads",
            title = "屏蔽安装页广告与推荐",
            groupLabel = "应用包管理组件",
            keywords = "安装器 广告 推荐 应用推荐 净化 packageinstaller",
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableAdsAndRecommend },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableAdsAndRecommend = v)) }
        ),
        SearchableFeature(
            id = "pkg_ext_info",
            title = "安装页显示完整应用信息",
            groupLabel = "应用包管理组件",
            keywords = "apk信息 包名 版本号 targetsdk 安装包体积",
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.showExtendedApkInfo },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(showExtendedApkInfo = v)) }
        ),
        SearchableFeature(
            id = "pkg_safe",
            title = "解除纯净模式与风险拦截",
            groupLabel = "应用包管理组件",
            keywords = "纯净模式 安全守护 风险拦截 fullsafe 高危安装包",
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableRiskAndSafeMode },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableRiskAndSafeMode = v)) }
        ),
        SearchableFeature(
            id = "pkg_count_limit",
            title = "解除频繁安装次数限制",
            groupLabel = "应用包管理组件",
            keywords = "频繁安装 次数限制 密码验证 账号验证",
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableInstallCountLimit },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableInstallCountLimit = v)) }
        ),
        SearchableFeature(
            id = "pkg_cloud_scan",
            title = "跳过云端安全扫描",
            groupLabel = "应用包管理组件",
            keywords = "病毒扫描 云端查杀 安装卡顿 扫描跳过",
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.disableCloudVirusScan },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(disableCloudVirusScan = v)) }
        ),
        SearchableFeature(
            id = "pkg_offline",
            title = "伪装无网极速安装",
            groupLabel = "应用包管理组件",
            keywords = "无网 离线 极速安装 跳过联网检查",
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER,
            getSystemBool = { it.packageInstaller.pretendOfflineInstall },
            setSystemBool = { c, v -> c.copy(packageInstaller = c.packageInstaller.copy(pretendOfflineInstall = v)) }
        ),
        SearchableFeature(
            id = "pkg_spoof_source",
            title = "自定义安装来源包名",
            groupLabel = "应用包管理组件",
            keywords = "安装来源 伪装来源 应用商店来源",
            targetPage = HyperGoSubPage.PACKAGE_INSTALLER
        ),
        SearchableFeature(
            id = "mkt_splash",
            title = "跳过开屏广告",
            groupLabel = "小米应用商店",
            keywords = "应用商店 market 开屏广告 启动广告",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.skipSplashAd },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(skipSplashAd = v)) }
        ),
        SearchableFeature(
            id = "mkt_ads",
            title = "净化搜索与推荐广告",
            groupLabel = "小米应用商店",
            keywords = "应用商店 搜索热词 我的页推广 信息流 推荐卡片 横幅广告",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.blockPageAndSearchAds },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockPageAndSearchAds = v)) }
        ),
        SearchableFeature(
            id = "mkt_upd_dialog",
            title = "屏蔽更新弹窗与自动更新卡片",
            groupLabel = "小米应用商店",
            keywords = "商店更新弹窗 夜间升级 推荐更新",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.blockUpdateDialog },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockUpdateDialog = v)) }
        ),
        SearchableFeature(
            id = "mkt_hide_sec",
            title = "隐藏应用安全检测",
            groupLabel = "小米应用商店",
            keywords = "我的页 安全检测 卡片移除",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hideAppSecurityCheck },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(hideAppSecurityCheck = v)) }
        ),
        SearchableFeature(
            id = "mkt_bg_monitor",
            title = "禁止后台监控应用安装卸载",
            groupLabel = "小米应用商店",
            keywords = "应用商店 后台监控 安装监听 卸载监听 packagemonitor 隐私",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.blockBgAppMonitor },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(blockBgAppMonitor = v)) }
        ),
        SearchableFeature(
            id = "mkt_blur",
            title = "强制开启底栏模糊",
            groupLabel = "小米应用商店",
            keywords = "应用商店 底部栏 高斯模糊 毛玻璃 营销换标",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.forceBottomBarBlur },
            setSystemBool = { c, v -> c.copy(market = c.market.copy(forceBottomBarBlur = v)) }
        ),
        SearchableFeature(
            id = "mkt_spoof_device",
            title = "商店机型伪装",
            groupLabel = "小米应用商店",
            keywords = "应用商店 机型伪装 设备型号 pandora 不兼容下载",
            targetPage = HyperGoSubPage.MARKET
        ),
        SearchableFeature(
            id = "mkt_tab_shortplay",
            title = "隐藏「短剧」标签",
            groupLabel = "小米应用商店",
            keywords = "短剧 shortplay 应用商店底栏 底部标签页 精简底栏",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hiddenTabs.contains("shortplay") },
            setSystemBool = { c, v -> toggleMarketTab(c, "shortplay", v) }
        ),
        SearchableFeature(
            id = "mkt_tab_game",
            title = "隐藏「游戏」标签",
            groupLabel = "小米应用商店",
            keywords = "游戏 game 榜单 排行 ai 智能体 福利 发现 分类 我的 应用商店底栏 隐藏标签",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hiddenTabs.contains("game") },
            setSystemBool = { c, v -> toggleMarketTab(c, "game", v) }
        ),
        SearchableFeature(
            id = "mkt_tab_agent",
            title = "隐藏「AI / 智能体」标签",
            groupLabel = "小米应用商店",
            keywords = "ai 智能体 agent 应用商店底栏 底部标签页",
            targetPage = HyperGoSubPage.MARKET,
            getSystemBool = { it.market.hiddenTabs.contains("agent") },
            setSystemBool = { c, v -> toggleMarketTab(c, "agent", v) }
        ),
        SearchableFeature(
            id = "upd_ota",
            title = "禁用本地包 OTA 校验",
            groupLabel = "系统更新控制",
            keywords = "系统更新 ota 校验 手动选择安装包 卡刷 support_ota_validate",
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.disableOtaValidate },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(disableOtaValidate = v)) }
        ),
        SearchableFeature(
            id = "upd_block",
            title = "屏蔽新版本弹窗与自动下载",
            groupLabel = "系统更新控制",
            keywords = "系统更新 更新弹窗 自动下载 防更新",
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.blockAutoUpdateDialog },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(blockAutoUpdateDialog = v)) }
        ),
        SearchableFeature(
            id = "upd_sota",
            title = "拦截 SOTA 静默组件更新",
            groupLabel = "系统更新控制",
            keywords = "sota xms 静默更新 系统组件更新",
            targetPage = HyperGoSubPage.UPDATER,
            getSystemBool = { it.updater.blockSotaUpdates },
            setSystemBool = { c, v -> c.copy(updater = c.updater.copy(blockSotaUpdates = v)) }
        ),
        SearchableFeature(
            id = "upd_sota_filter",
            title = "按包名细粒度过滤 SOTA",
            groupLabel = "系统更新控制",
            keywords = "sota 细粒度 包名过滤 指定包 静默更新屏蔽",
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_mod_device",
            title = "伪装机型代号（mod_device）",
            groupLabel = "系统更新控制",
            keywords = "机型伪装 mod_device pandora 版本检测",
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_android",
            title = "伪装 Android 版本号",
            groupLabel = "系统更新控制",
            keywords = "系统更新 伪装android版本 android17 版本号伪装",
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "upd_spoof_os",
            title = "伪装 HyperOS / XMS 版本号",
            groupLabel = "系统更新控制",
            keywords = "系统更新 伪装hyperos版本 xms版本 澎湃版本伪装",
            targetPage = HyperGoSubPage.UPDATER
        ),
        SearchableFeature(
            id = "dl_block_xldir",
            title = "阻止创建 .xlDownload 目录",
            groupLabel = "下载管理净化",
            keywords = "下载管理 xldownload 迅雷缓存目录 文件夹 垃圾目录 downloads",
            targetPage = HyperGoSubPage.DOWNLOADS,
            getSystemBool = { it.downloads.blockXlDownloadDir },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(blockXlDownloadDir = v)) }
        ),
        SearchableFeature(
            id = "dl_hide_xunlei",
            title = "隐藏迅雷品牌图标与文案",
            groupLabel = "下载管理净化",
            keywords = "下载管理 迅雷 加速图标 推广文案 净化 xunlei",
            targetPage = HyperGoSubPage.DOWNLOADS,
            getSystemBool = { it.downloads.hideXunleiBrand },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(hideXunleiBrand = v)) }
        ),
        SearchableFeature(
            id = "dl_full_url",
            title = "始终显示完整下载链接",
            groupLabel = "下载管理净化",
            keywords = "下载管理 下载链接 完整url 复制链接 原始地址",
            targetPage = HyperGoSubPage.DOWNLOADS,
            getSystemBool = { it.downloads.showFullDownloadUrl },
            setSystemBool = { c, v -> c.copy(downloads = c.downloads.copy(showFullDownloadUrl = v)) }
        ),
        SearchableFeature(
            id = "brw_splash_ads",
            title = "跳过开屏并屏蔽营销广告",
            groupLabel = "小米浏览器",
            keywords = "浏览器 小米浏览器 browser 开屏广告 信息流 营销弹窗 去广告",
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.skipSplashAndAds },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(skipSplashAndAds = v)) }
        ),
        SearchableFeature(
            id = "brw_block_upd",
            title = "禁用应用内更新检查与弹窗",
            groupLabel = "小米浏览器",
            keywords = "浏览器 小米浏览器 更新弹窗 自动升级 防更新",
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.blockUpdateCheck },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(blockUpdateCheck = v)) }
        ),
        SearchableFeature(
            id = "brw_simple_header",
            title = "隐藏简洁版主页顶栏",
            groupLabel = "小米浏览器",
            keywords = "浏览器 简洁版 主页顶栏 天气栏 顶部导航",
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.hideSimpleHomeHeader },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(hideSimpleHomeHeader = v)) }
        ),
        SearchableFeature(
            id = "brw_search_sel",
            title = "恢复「搜索精选」开关",
            groupLabel = "小米浏览器",
            keywords = "浏览器 搜索精选 热搜推荐 开关恢复",
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.restoreSearchSelection },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(restoreSearchSelection = v)) }
        ),
        SearchableFeature(
            id = "brw_client_hints",
            title = "切换 UA 时同步更新 Client Hints",
            groupLabel = "小米浏览器",
            keywords = "浏览器 ua useragent client hints 桌面版 电脑版 useragentdata",
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.syncClientHintsUa },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(syncClientHintsUa = v)) }
        ),
        SearchableFeature(
            id = "brw_back_blacklist",
            title = "修复返回键并禁用网址黑名单",
            groupLabel = "小米浏览器",
            keywords = "浏览器 返回键劫持 网址拦截 黑名单 安全网址",
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.fixBackKeyAndDisableBlacklist },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(fixBackKeyAndDisableBlacklist = v)) }
        ),
        SearchableFeature(
            id = "brw_debug_pre",
            title = "启用旧版 Debug 与预发切换入口",
            groupLabel = "小米浏览器",
            keywords = "浏览器 debug 调试菜单 预发环境 开发者选项",
            targetPage = HyperGoSubPage.BROWSER,
            getSystemBool = { it.browser.enableDebugAndPreRelease },
            setSystemBool = { c, v -> c.copy(browser = c.browser.copy(enableDebugAndPreRelease = v)) }
        ),
        SearchableFeature(
            id = "thm_splash_ads",
            title = "跳过开屏并去除主题壁纸广告",
            groupLabel = "主题壁纸",
            keywords = "主题壁纸 个性主题 thememanager 开屏广告 去广告 推广横幅",
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.skipSplashAndAds },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(skipSplashAndAds = v)) }
        ),
        SearchableFeature(
            id = "thm_guest_limit",
            title = "未登录突破免费资源下载限制",
            groupLabel = "主题壁纸",
            keywords = "主题壁纸 未登录 游客 免登录 10次限制 免费下载",
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.unlockFreeAndGuestLimit },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(unlockFreeAndGuestLimit = v)) }
        ),
        SearchableFeature(
            id = "thm_local_import",
            title = "恢复本地主题导入按钮",
            groupLabel = "主题壁纸",
            keywords = "主题壁纸 本地导入 mtz 第三方主题 从SD卡导入",
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.restoreLocalThemeImport },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(restoreLocalThemeImport = v)) }
        ),
        SearchableFeature(
            id = "thm_ai_wallpaper",
            title = "解锁 AI 壁纸创作入口",
            groupLabel = "主题壁纸",
            keywords = "主题壁纸 ai壁纸 动态壁纸 生成式壁纸 机型解锁",
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.unlockAiWallpaperEntry },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(unlockAiWallpaperEntry = v)) }
        ),
        SearchableFeature(
            id = "thm_old_ver",
            title = "兼容旧版系统主题包",
            groupLabel = "主题壁纸",
            keywords = "主题壁纸 旧版主题 兼容性检测 版本过低",
            targetPage = HyperGoSubPage.THEME_MANAGER,
            getSystemBool = { it.themeManager.bypassOldThemeVersionCheck },
            setSystemBool = { c, v -> c.copy(themeManager = c.themeManager.copy(bypassOldThemeVersionCheck = v)) }
        ),

        // === 5. 通信、隐私与安全：通话与 VoIP 录音 ===
        SearchableFeature(
            id = "con_voip_all_rec",
            title = "解锁全应用 VoIP 无痕通话录音",
            groupLabel = "通话与 VoIP 录音",
            keywords = "voip 通话录音 微信录音 飞书录音 telegram录音 无痕录音 audiomonitor",
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.connectAudio.voipUnlockAllAppsRecording },
            setSystemBool = { c, v -> c.copy(connectAudio = c.connectAudio.copy(voipUnlockAllAppsRecording = v)) }
        ),
        SearchableFeature(
            id = "tel_hide_crbt",
            title = "隐藏视频彩铃（CRBT）",
            groupLabel = "通话与 VoIP 录音",
            keywords = "通话 电话 incallui 视频彩铃 crbt 来电视频 运营商彩铃",
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.telecom.hideVideoCrbt },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(hideVideoCrbt = v)) }
        ),
        SearchableFeature(
            id = "tel_float_answer",
            title = "悬浮通知接听不跳全屏",
            groupLabel = "通话与 VoIP 录音",
            keywords = "通话 电话 悬浮来电 横幅接听 不跳全屏 游戏来电 小条通话",
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.telecom.floatingAnswerNoFullScreen },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(floatingAnswerNoFullScreen = v)) }
        ),
        SearchableFeature(
            id = "tel_call_fwd_mmi",
            title = "允许直接拨打呼叫转移 MMI 码",
            groupLabel = "通话与 VoIP 录音",
            keywords = "通话 电话 telecom 呼叫转移 mmi 补充业务码 *21# 反诈拦截",
            targetPage = HyperGoSubPage.TELECOM,
            getSystemBool = { it.telecom.allowCallForwardMmi },
            setSystemBool = { c, v -> c.copy(telecom = c.telecom.copy(allowCallForwardMmi = v)) }
        ),

        // === 5. 通信、隐私与安全：短信与通讯录 + 基带与双卡网络 ===
        SearchableFeature(
            id = "com_mms_ads",
            title = "屏蔽短信推广卡片与底部菜单",
            groupLabel = "短信与通讯录",
            keywords = "短信 mms 服务号 底部菜单 推广卡片 去广告 净化",
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.mmsBlockAdsAndButtons },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsBlockAdsAndButtons = v)) }
        ),
        SearchableFeature(
            id = "com_mms_otp",
            title = "收到短信验证码自动复制到剪贴板",
            groupLabel = "短信与通讯录",
            keywords = "短信验证码 自动复制 otp 剪贴板 提取验证码",
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.mmsAutoCopyOtp },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsAutoCopyOtp = v)) }
        ),
        SearchableFeature(
            id = "com_mms_fraud_tip",
            title = "关闭境外短信与疑似诈骗风险横幅",
            groupLabel = "短信与通讯录",
            keywords = "境外短信 风险提示 疑似诈骗 横幅 短信警告",
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.mmsDisableFraudTips },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(mmsDisableFraudTips = v)) }
        ),
        SearchableFeature(
            id = "com_contacts_ads",
            title = "屏蔽通讯录与拨号页营业厅广告",
            groupLabel = "短信与通讯录",
            keywords = "通讯录 拨号 黄页 营业厅 好物卡片 广告 contacts",
            targetPage = HyperGoSubPage.COMM_MODEM,
            getSystemBool = { it.commModem.contactsBlockAds },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(contactsBlockAds = v)) }
        ),
        SearchableFeature(
            id = "com_phone_menus",
            title = "解锁隐藏网络类型与 NR 频段菜单",
            groupLabel = "基带与双卡网络",
            keywords = "5g频段 nr sa n1 n5 n8 n28 隐藏网络类型 锁频 基带 phone",
            targetPage = HyperGoSubPage.MODEM_NETWORK,
            getSystemBool = { it.commModem.phoneUnlockNetworkMenus },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneUnlockNetworkMenus = v)) }
        ),
        SearchableFeature(
            id = "com_phone_vowifi",
            title = "解锁智能双卡与 WLAN 通话开关",
            groupLabel = "基带与双卡网络",
            keywords = "wlan通话 vowifi 智能双卡 无线通话 电话设置",
            targetPage = HyperGoSubPage.MODEM_NETWORK,
            getSystemBool = { it.commModem.phoneUnlockSmartDualSimAndWlan },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneUnlockSmartDualSimAndWlan = v)) }
        ),
        SearchableFeature(
            id = "com_phone_dual_volte_data",
            title = "副卡 VoLTE 通话自动切换数据",
            groupLabel = "基带与双卡网络",
            keywords = "副卡通话 通话不断网 volte 临时切换数据 双卡数据切换",
            targetPage = HyperGoSubPage.MODEM_NETWORK,
            getSystemBool = { it.commModem.phoneDualSimVolteDataSwitch },
            setSystemBool = { c, v -> c.copy(commModem = c.commModem.copy(phoneDualSimVolteDataSwitch = v)) }
        ),

        // === 5. 通信、隐私与安全：云控反诈与遥测 + 手机管家增强 ===
        SearchableFeature(
            id = "sec_xsof_db",
            title = "阻止写入反诈数据库",
            groupLabel = "云控反诈与遥测",
            keywords = "反诈 xsof 数据库 隐私 frauddetection 安装记录 网址记录",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockXsofFraudDb },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockXsofFraudDb = v)) }
        ),
        SearchableFeature(
            id = "sec_xsof_monitor",
            title = "停用截屏、通话与录屏监听服务",
            groupLabel = "云控反诈与遥测",
            keywords = "反诈 xsof 监听 截屏 录屏 投屏 通话 mifraud",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockXsofSensorMonitor },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockXsofSensorMonitor = v)) }
        ),
        SearchableFeature(
            id = "sec_xsof_query",
            title = "拒绝外部 XSOF 风险行为查询",
            groupLabel = "云控反诈与遥测",
            keywords = "xsof 外部查询 misafetydetect 支付页监听 反诈广播",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.denyXsofExternalQuery },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(denyXsofExternalQuery = v)) }
        ),
        SearchableFeature(
            id = "sec_guard_upload",
            title = "禁止静默上传 APK 与应用列表",
            groupLabel = "云控反诈与遥测",
            keywords = "guardprovider 上传 apk 应用列表 安全守护 collectpackages",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockGuardApkUpload },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockGuardApkUpload = v)) }
        ),
        SearchableFeature(
            id = "sec_guard_push",
            title = "拦截远程推送指令与环境上报",
            groupLabel = "云控反诈与遥测",
            keywords = "guardprovider 远控 推送 root检测 环境上报",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockGuardPushAndRootReport },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockGuardPushAndRootReport = v)) }
        ),
        SearchableFeature(
            id = "sec_joyose",
            title = "禁用 Joyose 云控与定时任务",
            groupLabel = "云控反诈与遥测",
            keywords = "joyose 云控 温控下发 性能限制 后台任务",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockJoyoseCloudControl },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockJoyoseCloudControl = v)) }
        ),
        SearchableFeature(
            id = "sec_mitrust",
            title = "拦截 MiTrustService 状态上报",
            groupLabel = "云控反诈与遥测",
            keywords = "mitrustservice trustservice 硬件安全 状态上报",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockMiTrustDeviceStatus },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMiTrustDeviceStatus = v)) }
        ),
        SearchableFeature(
            id = "sec_analytics",
            title = "拦截小米分析与 OneTrack 遥测",
            groupLabel = "云控反诈与遥测",
            keywords = "analytics onetrack 遥测 统计 埋点 隐私",
            targetPage = HyperGoSubPage.ANTIFRAUD_TELEMETRY,
            getSystemBool = { it.security.blockMiuiAnalytics },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMiuiAnalytics = v)) }
        ),
        SearchableFeature(
            id = "sec_countdown",
            title = "跳过高危确认 5s / 10s 倒计时",
            groupLabel = "手机管家增强",
            keywords = "倒计时 5秒 10秒 高危 确认 adb root 模拟点击 无障碍 手机管家 自动勾选",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.skipHighRiskCountdown },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(skipHighRiskCountdown = v)) }
        ),
        SearchableFeature(
            id = "sec_usb_a11y",
            title = "跳过 USB 安装拦截与无障碍查杀",
            groupLabel = "手机管家增强",
            keywords = "usb安装 adb装包 无障碍保活 无障碍被关 账号验证",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.bypassUsbInstallAndA11yGuard },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(bypassUsbInstallAndA11yGuard = v)) }
        ),
        SearchableFeature(
            id = "sec_chain_dialog",
            title = "拦截应用链式启动确认弹窗",
            groupLabel = "手机管家增强",
            keywords = "链式启动 想要打开 跳转弹窗 二次确认",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.removeChainLaunchDialog },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(removeChainLaunchDialog = v)) }
        ),
        SearchableFeature(
            id = "sec_malware_notif",
            title = "禁止发送「发现恶意应用」通知",
            groupLabel = "手机管家增强",
            keywords = "恶意应用 风险应用 通知 弹窗 联网拦截",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.blockMalwareAppNotification },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(blockMalwareAppNotification = v)) }
        ),
        SearchableFeature(
            id = "sec_report_btn",
            title = "移除应用信息页「举报」按钮",
            groupLabel = "手机管家增强",
            keywords = "举报 应用详情 按钮 移除",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.removeAppInfoReportButton },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(removeAppInfoReportButton = v)) }
        ),
        SearchableFeature(
            id = "sec_score_100",
            title = "锁定安全得分 100 分",
            groupLabel = "手机管家增强",
            keywords = "手机管家 安全得分 100分 满分 一键优化 体检分数",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.lockSecurityScore100 },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(lockSecurityScore100 = v)) }
        ),
        SearchableFeature(
            id = "sec_clean_home",
            title = "净化首页推荐卡片与红点",
            groupLabel = "手机管家增强",
            keywords = "手机管家 首页卡片 大家都在用 推荐功能 红点 净化",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.cleanSecurityHomeCards },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(cleanSecurityHomeCards = v)) }
        ),
        SearchableFeature(
            id = "sec_skip_splash",
            title = "跳过手机管家启动屏",
            groupLabel = "手机管家增强",
            keywords = "手机管家 启动屏 开屏动画 过渡页 直达首页",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.skipSecuritySplash },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(skipSecuritySplash = v)) }
        ),
        SearchableFeature(
            id = "sec_sidebar_toolbox",
            title = "净化侧边栏与游戏视频工具箱",
            groupLabel = "手机管家增强",
            keywords = "全局侧边栏 游戏加速 视频工具箱 温控解除 securityadd",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.cleanSidebarGameVideoToolbox },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(cleanSidebarGameVideoToolbox = v)) }
        ),
        SearchableFeature(
            id = "sec_app_info_geek",
            title = "应用信息页极客详情与点击启动",
            groupLabel = "手机管家增强",
            keywords = "应用详情 apk路径 uid minsdk targetsdk 点击图标启动",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.enhanceAppInfoGeekDetails },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(enhanceAppInfoGeekDetails = v)) }
        ),
        SearchableFeature(
            id = "sec_sys_app_net",
            title = "开放系统应用联网与省电控制",
            groupLabel = "手机管家增强",
            keywords = "系统应用断网 系统应用省电 联网控制",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.unlockSystemAppNetworkAndBattery },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(unlockSystemAppNetworkAndBattery = v)) }
        ),
        SearchableFeature(
            id = "sec_bubble_wl",
            title = "解除气泡通知应用白名单",
            groupLabel = "手机管家增强",
            keywords = "气泡通知 悬浮气泡 对话气泡 白名单",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.unlockBubbleWhitelist },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(unlockBubbleWhitelist = v)) }
        ),
        SearchableFeature(
            id = "sec_applock_pin",
            title = "应用锁数字键盘随机乱序",
            groupLabel = "手机管家增强",
            keywords = "应用锁 密码键盘 随机乱序 防偷窥",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.appLockShufflePin },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(appLockShufflePin = v)) }
        ),
        SearchableFeature(
            id = "sec_low_bat_20",
            title = "隐藏 20% 低电量警告弹窗",
            groupLabel = "手机管家增强",
            keywords = "低电量弹窗 20%电量 省电提示 屏蔽弹窗",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.hideLowBattery20Dialog },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(hideLowBattery20Dialog = v)) }
        ),
        SearchableFeature(
            id = "sec_bat_screen",
            title = "耗电排行显示屏幕耗电与亮屏时长",
            groupLabel = "手机管家增强",
            keywords = "耗电排行 屏幕耗电 亮屏时间 sot 省电与电池 硬件耗电",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.showBatteryScreenUsage },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(showBatteryScreenUsage = v)) }
        ),
        SearchableFeature(
            id = "sec_bat_hidden",
            title = "耗电排行显示隐藏应用与系统耗电",
            groupLabel = "手机管家增强",
            keywords = "耗电排行 系统耗电 隐藏应用 android系统 全部耗电",
            targetPage = HyperGoSubPage.SECURITY_CENTER_UI,
            getSystemBool = { it.security.showBatteryHiddenAndSystem },
            setSystemBool = { c, v -> c.copy(security = c.security.copy(showBatteryHiddenAndSystem = v)) }
        ),

        // === 6. 系统框架与极客工具 ===
        SearchableFeature(
            id = "fw_corepatch_digest",
            title = "禁用 APK 签名摘要验证",
            groupLabel = "核心破解与安装",
            keywords = "corepatch 核心破解 摘要验证 未签名 修改版apk",
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.corePatchDisableDigestVerify },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchDisableDigestVerify = v)) }
        ),
        SearchableFeature(
            id = "fw_corepatch_downgrade",
            title = "允许降级覆盖安装",
            groupLabel = "核心破解与安装",
            keywords = "corepatch 核心破解 降级安装 旧版本 保留数据",
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.corePatchAllowDowngrade },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchAllowDowngrade = v)) }
        ),
        SearchableFeature(
            id = "fw_corepatch_sign",
            title = "允许不同签名覆盖安装",
            groupLabel = "核心破解与安装",
            keywords = "corepatch 核心破解 签名不一致 覆盖安装 共享签名 低targetsdk",
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.corePatchAllowMismatchedSign },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(corePatchAllowMismatchedSign = v)) }
        ),
        SearchableFeature(
            id = "fw_native_installer",
            title = "替换为 Android 原生安装器",
            groupLabel = "核心破解与安装",
            keywords = "原生安装器 默认组件 卸载系统应用 adb安装校验 域名验证 链接打开",
            targetPage = HyperGoSubPage.COREPATCH_INSTALL,
            getSystemBool = { it.framework.useNativePackageInstaller },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(useNativePackageInstaller = v)) }
        ),
        SearchableFeature(
            id = "fw_flag_secure",
            title = "允许受保护页面截屏与录屏",
            groupLabel = "显示与安全限制",
            keywords = "flag_secure 截屏 录屏 安全限制 禁止截屏 黑屏解除",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.disableFlagSecure },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableFlagSecure = v)) }
        ),
        SearchableFeature(
            id = "fw_strong_auth",
            title = "禁用每 72 小时验证锁屏密码",
            groupLabel = "显示与安全限制",
            keywords = "72小时 锁屏密码 指纹 面容 强认证 上层显示通知",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.disableStrongAuthTimeout },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableStrongAuthTimeout = v)) }
        ),
        SearchableFeature(
            id = "fw_stop_force_store",
            title = "阻止强跳小米商店与下载管理",
            groupLabel = "显示与安全限制",
            keywords = "market链接 阻止跳转小米商店 弹出选择器 第三方下载器",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.stopForceMiStoreAndDownload },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(stopForceMiStoreAndDownload = v)) }
        ),
        SearchableFeature(
            id = "fw_all_rot",
            title = "允许 360° 全方向屏幕旋转",
            groupLabel = "显示与安全限制",
            keywords = "旋转 180 360 全方向 倒置旋转",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.allowAllRotations },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(allowAllRotations = v)) }
        ),
        SearchableFeature(
            id = "fw_rot_suggest",
            title = "屏幕角落旋转建议按钮",
            groupLabel = "显示与安全限制",
            keywords = "旋转建议按钮 横屏小图标 自动旋转提示",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY
        ),
        SearchableFeature(
            id = "fw_adv_blur",
            title = "强制开启全局高级材质",
            groupLabel = "显示与安全限制",
            keywords = "高级材质 实时模糊 高斯模糊 窗口模糊",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.forceAdvancedTextureBlur },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(forceAdvancedTextureBlur = v)) }
        ),
        SearchableFeature(
            id = "fw_force_dark",
            title = "解除强制深色模式应用白名单",
            groupLabel = "显示与安全限制",
            keywords = "强制深色 更多深色模式 暗黑模式 应用白名单",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.unlockForceDarkWhitelist },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(unlockForceDarkWhitelist = v)) }
        ),
        SearchableFeature(
            id = "fw_vol_steps",
            title = "自定义媒体音量调节阶数",
            groupLabel = "显示与安全限制",
            keywords = "音量步进 音量阶数 30级 50级 精细音量调节",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY
        ),
        SearchableFeature(
            id = "fw_high_vol_warn",
            title = "禁用高音量听力安全警告弹窗",
            groupLabel = "显示与安全限制",
            keywords = "高音量警告 耳机音量限制 听力保护弹窗",
            targetPage = HyperGoSubPage.DISPLAY_SECURITY,
            getSystemBool = { it.framework.disableHighVolumeWarning },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableHighVolumeWarning = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_wifi_keep_alive",
            title = "无线调试常驻保活",
            groupLabel = "后台与温控优化",
            keywords = "无线调试 无线调试常驻 adb 息屏 锁屏 wi-fi wifi 7天授权 7 天授权 开发者选项 断网重连 保活",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.adbWifiKeepAlive },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(adbWifiKeepAlive = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_wifi_auto_boot",
            title = "开机自动开启无线调试",
            groupLabel = "后台与温控优化",
            keywords = "无线调试 无线调试常驻 开机自动开启无线调试 adb 息屏 wi-fi wifi 7天授权 7 天授权 开发者选项 自启 软重启",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.adbWifiAutoStartOnBoot },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(adbWifiAutoStartOnBoot = v)) }
        ),
        SearchableFeature(
            id = "fw_adb_fixed_port",
            title = "固定无线调试端口（需 Root）",
            groupLabel = "后台与温控优化",
            keywords = "固定端口 5555 无线调试端口 自定义固定端口 无线调试 adb persist.adb.tcp.port 免配对 root",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL
        ),
        SearchableFeature(
            id = "fw_adb_wifi_static_ip",
            title = "当前 Wi-Fi 固定静态 IP（免路由器）",
            groupLabel = "后台与温控优化",
            keywords = "固定 ip 固定ip 静态 ip 静态ip 无线调试 ip 无线调试ip dhcp 随机 mac 随机mac 免路由器 adb wi-fi wifi 局域网",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL
        ),
        SearchableFeature(
            id = "fw_thermal",
            title = "解除温控杀进程与帧率限制",
            groupLabel = "后台与温控优化",
            keywords = "温控 降频 锁帧 90hz 120hz powerkeeper 电量与性能",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableThermalKillAndLimit },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableThermalKillAndLimit = v)) }
        ),
        SearchableFeature(
            id = "fw_bg_kill",
            title = "禁止系统后台自动查杀",
            groupLabel = "后台与温控优化",
            keywords = "杀后台 驻留 保活 processmanager 链式唤醒",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableBackgroundAutoKill },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableBackgroundAutoKill = v)) }
        ),
        SearchableFeature(
            id = "fw_non_thermal_dim",
            title = "禁止非温控屏幕自动降亮度",
            groupLabel = "后台与温控优化",
            keywords = "降亮度 暗屏 峰值亮度 激发亮度",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableNonThermalDimming },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableNonThermalDimming = v)) }
        ),
        SearchableFeature(
            id = "fw_nav_charge",
            title = "解除导航场景充电限流保护",
            groupLabel = "后台与温控优化",
            keywords = "导航断充 导航慢充 充电限流 边充边用",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.unlockNavChargingCutoff },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(unlockNavChargingCutoff = v)) }
        ),
        SearchableFeature(
            id = "fw_clip_toast",
            title = "隐藏剪贴板粘贴系统提示",
            groupLabel = "后台与温控优化",
            keywords = "剪贴板 toast 提示 粘贴气泡",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL,
            getSystemBool = { it.framework.disableClipboardToast },
            setSystemBool = { c, v -> c.copy(framework = c.framework.copy(disableClipboardToast = v)) }
        ),
        SearchableFeature(
            id = "fw_bg_clip_wl",
            title = "后台读取剪贴板白名单包名",
            groupLabel = "后台与温控优化",
            keywords = "后台剪贴板 剪贴板同步 词典 输入法白名单",
            targetPage = HyperGoSubPage.BACKGROUND_THERMAL
        ),
        SearchableFeature(
            id = "set_entry",
            title = "在系统设置首页显示 HyperGO",
            groupLabel = "系统设置增强",
            keywords = "系统设置 入口 注入 我的设备 隐藏桌面图标",
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.injectSettingsEntry },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(injectSettingsEntry = v)) }
        ),
        SearchableFeature(
            id = "set_high_risk",
            title = "解除「受限设置」锁定",
            groupLabel = "系统设置增强",
            keywords = "受限设置 ecm 增强确认 高危权限 侧载 无障碍 通知读取 悬浮窗 未知来源",
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.quickGrantHighRiskPerms },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(quickGrantHighRiskPerms = v)) }
        ),
        SearchableFeature(
            id = "set_direct_jump",
            title = "高危权限授权页一步直达",
            groupLabel = "系统设置增强",
            keywords = "一步直达 悬浮窗直达 安装未知应用直达 跳过列表",
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.directJumpHighRiskPerms },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(directJumpHighRiskPerms = v)) }
        ),
        SearchableFeature(
            id = "set_never_sleep",
            title = "解锁息屏时长「永不」选项",
            groupLabel = "系统设置增强",
            keywords = "永不锁屏 永不息屏 屏幕常亮 休眠时间",
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.unlockNeverSleepOption },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(unlockNeverSleepOption = v)) }
        ),
        SearchableFeature(
            id = "set_wifi_pwd",
            title = "已保存 WLAN 直接显示明文密码",
            groupLabel = "系统设置增强",
            keywords = "wifi密码 wlan密码 明文密码 查看无线密码",
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.showWifiPlaintextPassword },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(showWifiPlaintextPassword = v)) }
        ),
        SearchableFeature(
            id = "set_usb_nodialog",
            title = "USB 连接按默认模式免弹窗",
            groupLabel = "系统设置增强",
            keywords = "usb弹窗 文件传输 默认usb 免选择框",
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.usbDefaultModeNoDialog },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(usbDefaultModeNoDialog = v)) }
        ),
        SearchableFeature(
            id = "set_google_debug",
            title = "恢复 Google 服务与蜂窝调试入口",
            groupLabel = "系统设置增强",
            keywords = "google设置 gms 蜂窝网络调试 隐藏设置入口",
            targetPage = HyperGoSubPage.SETTINGS_ENHANCE,
            getSystemBool = { it.settingsStorage.restoreGoogleAndCellularDebugEntry },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(restoreGoogleAndCellularDebugEntry = v)) }
        ),
        SearchableFeature(
            id = "stg_android_data",
            title = "解除 Android/data 与 obb 访问限制",
            groupLabel = "文件与存储限制",
            keywords = "android/data obb saf 存储 外部存储 目录授权",
            targetPage = HyperGoSubPage.STORAGE_FILES,
            getSystemBool = { it.settingsStorage.unlockAndroidDataStorage },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(unlockAndroidDataStorage = v)) }
        ),
        SearchableFeature(
            id = "stg_file_single_line",
            title = "文件管理单行优化与长按复制",
            groupLabel = "文件与存储限制",
            keywords = "文件管理 fileexplorer 单行省略 扩展名 长按复制文件名",
            targetPage = HyperGoSubPage.STORAGE_FILES,
            getSystemBool = { it.settingsStorage.fileExplorerSingleLineFolder },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(fileExplorerSingleLineFolder = v)) }
        ),
        SearchableFeature(
            id = "stg_photopicker",
            title = "绕过系统照片选择器",
            groupLabel = "文件与存储限制",
            keywords = "照片选择器 photopicker 原生文件选择 get_content",
            targetPage = HyperGoSubPage.STORAGE_FILES,
            getSystemBool = { it.settingsStorage.bypassPhotoPicker },
            setSystemBool = { c, v -> c.copy(settingsStorage = c.settingsStorage.copy(bypassPhotoPicker = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_xiaoai",
            title = "屏蔽分享面板「问小爱 / 贴背屏」置顶",
            groupLabel = "分享与全局搜索",
            keywords = "分享面板 问小爱 贴背屏 分享置顶 intentresolver",
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.shareBlockPinnedXiaoaiAndPin },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(shareBlockPinnedXiaoaiAndPin = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_aosp",
            title = "启用简洁原生 AOSP 分享面板",
            groupLabel = "分享与全局搜索",
            keywords = "原生分享 aosp分享 简洁分享面板",
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.shareUseAospStyle },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(shareUseAospStyle = v)) }
        ),
        SearchableFeature(
            id = "ssn_share_pin_pkgs",
            title = "置顶分享应用包名",
            groupLabel = "分享与全局搜索",
            keywords = "分享排序 分享置顶 隐藏分享应用",
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_search_bing_google",
            title = "添加必应与 Google 搜索引擎",
            groupLabel = "分享与全局搜索",
            keywords = "全局搜索 必应 bing google 谷歌搜索 quicksearchbox",
            targetPage = HyperGoSubPage.SHARE_SEARCH,
            getSystemBool = { it.shareSearchNfc.searchAddBingAndGoogle },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(searchAddBingAndGoogle = v)) }
        ),
        SearchableFeature(
            id = "ssn_search_custom",
            title = "自定义搜索引擎 URL 模板",
            groupLabel = "分享与全局搜索",
            keywords = "自定义搜索引擎 duckduckgo kagi 搜索模板",
            targetPage = HyperGoSubPage.SHARE_SEARCH
        ),
        SearchableFeature(
            id = "ssn_nfc_screen_off",
            title = "息屏与锁屏状态响应 NFC 刷卡",
            groupLabel = "NFC 与漫游增强",
            keywords = "息屏nfc 锁屏刷卡 门禁卡 公交卡 nfc",
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.nfcScreenOffDetect },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(nfcScreenOffDetect = v)) }
        ),
        SearchableFeature(
            id = "ssn_nfc_mute",
            title = "关闭 NFC 刷卡系统提示音",
            groupLabel = "NFC 与漫游增强",
            keywords = "nfc静音 刷卡提示音 刷卡无声",
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.nfcDisableTapSound },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(nfcDisableTapSound = v)) }
        ),
        SearchableFeature(
            id = "ssn_tsm_auto_nfc",
            title = "打开智能卡自动开关 NFC",
            groupLabel = "NFC 与漫游增强",
            keywords = "小米智能卡 自动开nfc 自动关nfc tsmclient",
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.tsmAutoToggleNfc },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(tsmAutoToggleNfc = v)) }
        ),
        SearchableFeature(
            id = "ssn_sim2_roam",
            title = "禁止副卡漫游触发小米 SIM 激活",
            groupLabel = "NFC 与漫游增强",
            keywords = "sim激活 漫游短信 境外扣费 副卡激活 simactivate",
            targetPage = HyperGoSubPage.NFC_ROAMING,
            getSystemBool = { it.shareSearchNfc.blockSim2RoamActivate },
            setSystemBool = { c, v -> c.copy(shareSearchNfc = c.shareSearchNfc.copy(blockSim2RoamActivate = v)) }
        ),
        SearchableFeature(
            id = "utl_remote_ads",
            title = "屏蔽万能遥控开屏与信息流广告",
            groupLabel = "系统组件与输入法",
            keywords = "万能遥控 红外遥控 开屏广告 去广告 remotecontroller",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.remoteControllerBlockAds },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(remoteControllerBlockAds = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_apps",
            title = "解除弹幕通知应用白名单限制",
            groupLabel = "系统组件与输入法",
            keywords = "弹幕通知 游戏弹幕 任意应用 白名单 barrage",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.barrageUnlockAllApps },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(barrageUnlockAllApps = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_noclick",
            title = "弹幕通知设为不可点击防误触",
            groupLabel = "系统组件与输入法",
            keywords = "弹幕通知 防误触 不可点击 触控穿透 游戏防跳",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.barrageNonClickable },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(barrageNonClickable = v)) }
        ),
        SearchableFeature(
            id = "utl_barrage_len",
            title = "自定义弹幕最大显示字数",
            groupLabel = "系统组件与输入法",
            keywords = "弹幕字数 弹幕长度 截断长度 完整弹幕",
            targetPage = HyperGoSubPage.UTILITIES_IME
        ),
        SearchableFeature(
            id = "utl_backup_huanji",
            title = "解除小米备份与换机应用限制",
            groupLabel = "系统组件与输入法",
            keywords = "小米备份 小米换机 全部应用备份 系统应用迁移 碎屏备份 backup huanji",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.backupAndHuanjiUnlockAll },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(backupAndHuanjiUnlockAll = v)) }
        ),
        SearchableFeature(
            id = "utl_cloud_totp",
            title = "补全小米云同步列表与动态令牌同步",
            groupLabel = "系统组件与输入法",
            keywords = "小米云服务 密码管理 totp 动态令牌 验证码云同步 cloudservice passwords",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.cloudAndPasswordsUnlockSync },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(cloudAndPasswordsUnlockSync = v)) }
        ),
        SearchableFeature(
            id = "utl_mifido_passkey",
            title = "解除 MI FIDO 通行密钥三方限制",
            groupLabel = "系统组件与输入法",
            keywords = "通行密钥 passkey passkeys fido mifido 第三方应用密钥",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.miFidoUnlockPasskeys },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(miFidoUnlockPasskeys = v)) }
        ),
        SearchableFeature(
            id = "utl_ime_bar",
            title = "解锁三方输入法全面屏底部优化",
            groupLabel = "系统组件与输入法",
            keywords = "输入法 全面屏优化 底部抬高 搜狗 百度 微信输入法 gboard fcitx rime",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.imeUnlockFullScreenBar },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(imeUnlockFullScreenBar = v)) }
        ),
        SearchableFeature(
            id = "utl_phrase_clip",
            title = "解除常用语与系统剪贴板条数及时限",
            groupLabel = "系统组件与输入法",
            keywords = "常用语 剪贴板 条数限制 过期清空 历史记录 phrase",
            targetPage = HyperGoSubPage.UTILITIES_IME,
            getSystemBool = { it.utilitiesIme.phraseUnlockClipboardLimits },
            setSystemBool = { c, v -> c.copy(utilitiesIme = c.utilitiesIme.copy(phraseUnlockClipboardLimits = v)) }
        ),

        // === 工程与诊断 ===
        SearchableFeature(
            id = "eng_scope_hot",
            title = "允许普通 App 作用域热重载",
            groupLabel = "工程与诊断",
            keywords = "作用域同步 scope api102 热重载 hot reload 快捷重启",
            targetPage = HyperGoSubPage.SCOPE_HOT_RELOAD
        ),
        SearchableFeature(
            id = "eng_diag",
            title = "启用宿主异常熔断保护",
            groupLabel = "工程与诊断",
            keywords = "主动安全模式 熔断 日志查看器 logcat lspd 反射缓存 键值检查 root终端 诊断报告",
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS,
            getSystemBool = { it.engineering.safeModeFuseEnabled },
            setSystemBool = { c, v -> c.copy(engineering = c.engineering.copy(safeModeFuseEnabled = v)) }
        ),
        SearchableFeature(
            id = "eng_dexkit_cache",
            title = "启用 DexKit 跨进程磁盘缓存",
            groupLabel = "工程与诊断",
            keywords = "dexkit 混淆缓存 磁盘缓存 冷启动 持久化缓存",
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS,
            getSystemBool = { it.engineering.dexKitCacheEnabled },
            setSystemBool = { c, v -> c.copy(engineering = c.engineering.copy(dexKitCacheEnabled = v)) }
        ),
        SearchableFeature(
            id = "eng_dexkit_rebuild",
            title = "清理并重建 DexKit 缓存",
            groupLabel = "工程与诊断",
            keywords = "dexkit 重建缓存 清理缓存 缓存代次 epoch",
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),
        SearchableFeature(
            id = "eng_native_home_probe",
            title = "查看桌面 Native 完整探针日志",
            groupLabel = "工程与诊断",
            keywords = "零dex桌面 native探针 hypergo_native_probe 熔断哨兵",
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        ),
        SearchableFeature(
            id = "eng_native_home_fuse_clear",
            title = "清理桌面 Native 熔断哨兵",
            groupLabel = "工程与诊断",
            keywords = "桌面熔断 hypergo_native_fuse 重置桌面补丁",
            targetPage = HyperGoSubPage.DIAGNOSTICS_LOGS
        )
    )

    fun search(query: String): List<SearchableFeature> {
        if (query.isBlank()) return emptyList()
        return allFeatures.filter { it.matches(query) }
    }
}
