package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.CommAndModemConfig
import com.eggfine.hypergo.hook.core.ConnectAndAudioConfig
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.ShareSearchNfcConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem

@Composable
fun NotifAndControlCenterPage(
    config: NotifAndControlCenterConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((NotifAndControlCenterConfig) -> NotifAndControlCenterConfig) -> Unit
) {
    val tileColumnOptions = listOf("系统默认（4 列）", "3 列", "4 列", "5 列", "6 列")
    val tileColumnSelectedIndex = when (config.ccCustomTileColumns) {
        3 -> 1
        4 -> 2
        5 -> 3
        6 -> 4
        else -> 0
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("通知中心体验增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "自动展开通知详情",
                    summary = "下拉通知栏时自动展开普通通知内容，保留超级岛焦点卡片原样",
                    checked = config.autoExpandNotifications,
                    onCheckedChange = { v -> onUpdate { it.copy(autoExpandNotifications = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁用不重要与历史通知折叠",
                    summary = "全部通知直接在主列表平铺展示，不再收入折叠收纳夹",
                    checked = config.disableHistoryNotifFold,
                    onCheckedChange = { v -> onUpdate { it.copy(disableHistoryNotifFold = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "允许通知下拉小窗打开",
                    summary = "解除通知小窗白名单，下滑横幅或通知卡片直接进入自由小窗",
                    checked = config.allowNotifPullDownFreeform,
                    onCheckedChange = { v -> onUpdate { it.copy(allowNotifPullDownFreeform = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除锁屏与通知栏条数上限",
                    summary = "取消系统单应用与全局通知数量截断限制",
                    checked = config.unlockNotifMaxCount,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockNotifMaxCount = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "亮屏使用手机时通知自动静音",
                    summary = "屏幕解锁亮屏期间新通知仅静默展示，不发提示音干扰操作",
                    checked = config.muteNotifWhenScreenOn,
                    onCheckedChange = { v -> onUpdate { it.copy(muteNotifWhenScreenOn = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("澎湃 4 控制中心精调")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "隐藏控制中心顶栏编辑按钮",
                    summary = "移除下拉控制中心右上角的编辑入口，保持顶栏简洁",
                    checked = config.ccHideEditButton,
                    onCheckedChange = { v -> onUpdate { it.copy(ccHideEditButton = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏控制中心运营商名称",
                    summary = "隐藏状态头部双卡运营商文字与分隔符",
                    checked = config.ccHideCarrierLabels,
                    onCheckedChange = { v -> onUpdate { it.copy(ccHideCarrierLabels = v) } }
                )
                HyperGoDivider()
                HyperGoDropdownItem(
                    title = "快捷磁贴每行列数",
                    options = tileColumnOptions,
                    selectedIndex = tileColumnSelectedIndex,
                    onSelectedIndexChange = { idx ->
                        val cols = when (idx) {
                            1 -> 3
                            2 -> 4
                            3 -> 5
                            4 -> 6
                            else -> 0
                        }
                        onUpdate { it.copy(ccCustomTileColumns = cols) }
                    }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "亮度条与音量条显示百分比",
                    summary = "在控制中心亮度滑块及系统音量条上实时显示精确百分比",
                    checked = config.ccShowBrightnessAndVolumePct,
                    onCheckedChange = { v -> onUpdate { it.copy(ccShowBrightnessAndVolumePct = v) } }
                )
            }
        }
    }
}

@Composable
fun BluetoothAndAudioPage(
    config: ConnectAndAudioConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("蓝牙超级岛与三方耳机增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除蓝牙快连超级岛弹窗白名单",
                    summary = "允许更多蓝牙设备连接时触发顶部超级岛电量胶囊与半屏卡片",
                    checked = config.btUnlockIslandPopupWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(btUnlockIslandPopupWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "增强 AirPods 电量识别与耳机播报",
                    summary = "解锁 AirPods 精确电量、响铃查找及任意蓝牙耳机通知语音播报",
                    checked = config.btEnhanceAirPodsAndHeadset,
                    onCheckedChange = { v -> onUpdate { it.copy(btEnhanceAirPodsAndHeadset = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解锁 Auracast 广播音频",
                    summary = "开放 LE Audio 蓝牙广播音频发射与接收开关",
                    checked = config.btUnlockAuracast,
                    onCheckedChange = { v -> onUpdate { it.copy(btUnlockAuracast = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("无线收音与跨端音频流转")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "开放全机型蓝牙收音与跨端音频",
                    summary = "解除相机蓝牙麦克风收音及跨设备音频流转的耳机型号限制",
                    checked = config.voipUnlockBtAndDistAudio,
                    onCheckedChange = { v -> onUpdate { it.copy(voipUnlockBtAndDistAudio = v) } }
                )
            }
        }
    }
}

@Composable
fun CarWithConnectPage(
    config: ConnectAndAudioConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("CarWith 4.0 车载互联解禁")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除车机全应用投屏白名单",
                    summary = "允许将手机内任意视频、导航及日常应用窗口投屏到车载中控",
                    checked = config.carWithUnlockAllApps,
                    onCheckedChange = { v -> onUpdate { it.copy(carWithUnlockAllApps = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "绕过车型黑名单与云控限制",
                    summary = "屏蔽 CarModelBlockItem 车型拦截，兼容更多原厂与改装车机盒",
                    checked = config.carWithBypassModelAndCloud,
                    onCheckedChange = { v -> onUpdate { it.copy(carWithBypassModelAndCloud = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解锁车机投屏高分辨率与高帧率",
                    summary = "解除车载投屏画质与 60fps 帧率档位锁限",
                    checked = config.carWithUnlockResAndFps,
                    onCheckedChange = { v -> onUpdate { it.copy(carWithUnlockResAndFps = v) } }
                )
            }
        }
    }
}

@Composable
fun HyperConnectPage(
    config: ConnectAndAudioConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("苹果生态与跨屏流转")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除 Apple Watch 通知同步白名单",
                    summary = "允许将全部手机应用通知与焦点状态实时推送至配对的 Apple Watch",
                    checked = config.hcUnlockAppleWatchNotifFilter,
                    onCheckedChange = { v -> onUpdate { it.copy(hcUnlockAppleWatchNotifFilter = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "增强苹果接力通话与 AI 通话摘要",
                    summary = "开放跨端接力通话门控并解锁通话结束后的 AI 智能纪要卡片",
                    checked = config.hcEnhanceAppleRelayAndAiSummary,
                    onCheckedChange = { v -> onUpdate { it.copy(hcEnhanceAppleRelayAndAiSummary = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解锁全应用跨屏流转与电脑剪贴板",
                    summary = "开放妙享桌面任意应用窗口流转、相机协同及跨电脑剪贴板同步",
                    checked = config.hcUnlockMirrorCastAndClipboard,
                    onCheckedChange = { v -> onUpdate { it.copy(hcUnlockMirrorCastAndClipboard = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("投屏目录净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "阻止生成乐播投屏垃圾目录",
                    summary = "拦截妙享互联服务在存储根目录创建乐播缓存与日志文件",
                    checked = config.hcBlockLeboJunkFiles,
                    onCheckedChange = { v -> onUpdate { it.copy(hcBlockLeboJunkFiles = v) } }
                )
            }
        }
    }
}

@Composable
fun ModemAndNetworkPage(
    config: CommAndModemConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((CommAndModemConfig) -> CommAndModemConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("5G 频段与双卡通信增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解锁隐藏网络类型与 NR 频段菜单",
                    summary = "在移动网络设置中开放完整网络制式及 SA 与 N1/N5/N8/N28 频段开关",
                    checked = config.phoneUnlockNetworkMenus,
                    onCheckedChange = { v -> onUpdate { it.copy(phoneUnlockNetworkMenus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解锁智能双卡与 WLAN 通话开关",
                    summary = "强制显示被运营商隐藏的 VoWiFi 开关与双卡辅助选项",
                    checked = config.phoneUnlockSmartDualSimAndWlan,
                    onCheckedChange = { v -> onUpdate { it.copy(phoneUnlockSmartDualSimAndWlan = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "副卡 VoLTE 通话自动切换数据",
                    summary = "副卡接打电话期间自动临时接管移动数据，保持通话不断网",
                    checked = config.phoneDualSimVolteDataSwitch,
                    onCheckedChange = { v -> onUpdate { it.copy(phoneDualSimVolteDataSwitch = v) } }
                )
            }
        }
    }
}

@Composable
fun ShareAndSearchPage(
    config: ShareSearchNfcConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ShareSearchNfcConfig) -> ShareSearchNfcConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("系统分享面板定制")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "屏蔽分享面板「问小爱 / 贴背屏」置顶",
                    summary = "移除系统分享列表首行强插的 AI 与互传推荐入口",
                    checked = config.shareBlockPinnedXiaoaiAndPin,
                    onCheckedChange = { v -> onUpdate { it.copy(shareBlockPinnedXiaoaiAndPin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "启用简洁原生 AOSP 分享面板",
                    summary = "使用清爽无推广的 Android 原生分享样式",
                    checked = config.shareUseAospStyle,
                    onCheckedChange = { v -> onUpdate { it.copy(shareUseAospStyle = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "置顶分享应用包名",
                    value = config.sharePinnedPackages,
                    placeholder = "逗号分隔，按填写顺序排在最前",
                    onValueConfirm = { v -> onUpdate { it.copy(sharePinnedPackages = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "隐藏分享应用包名",
                    value = config.shareHiddenPackages,
                    placeholder = "逗号分隔，从分享列表中彻底隐藏",
                    onValueConfirm = { v -> onUpdate { it.copy(shareHiddenPackages = v.trim()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("全局搜索引擎扩展")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "添加必应与 Google 搜索引擎",
                    summary = "在系统全局搜索中直接提供 Bing 与 Google 网页搜索选项",
                    checked = config.searchAddBingAndGoogle,
                    onCheckedChange = { v -> onUpdate { it.copy(searchAddBingAndGoogle = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "自定义搜索引擎名称",
                    value = config.searchCustomEngineName,
                    placeholder = "留空不启用，例如 DuckDuckGo",
                    onValueConfirm = { v -> onUpdate { it.copy(searchCustomEngineName = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "自定义搜索引擎 URL 模板",
                    value = config.searchCustomEngineUrl,
                    placeholder = "使用 %s 代表关键词，例如 https://duckduckgo.com/?q=%s",
                    onValueConfirm = { v -> onUpdate { it.copy(searchCustomEngineUrl = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun NfcAndRoamingPage(
    config: ShareSearchNfcConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ShareSearchNfcConfig) -> ShareSearchNfcConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("NFC 与小米智能卡")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "息屏与锁屏状态响应 NFC 刷卡",
                    summary = "无需点亮或解锁屏幕即可感应门禁卡、交通卡与 NFC 标签",
                    checked = config.nfcScreenOffDetect,
                    onCheckedChange = { v -> onUpdate { it.copy(nfcScreenOffDetect = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "关闭 NFC 刷卡系统提示音",
                    summary = "刷门禁或公交卡时保持静音，不播放叮咚音效",
                    checked = config.nfcDisableTapSound,
                    onCheckedChange = { v -> onUpdate { it.copy(nfcDisableTapSound = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "打开智能卡自动开关 NFC",
                    summary = "进入刷卡页自动开启 NFC，退出后若原先关闭则自动关回省电",
                    checked = config.tsmAutoToggleNfc,
                    onCheckedChange = { v -> onUpdate { it.copy(tsmAutoToggleNfc = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("境外与漫游防护")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "禁止副卡漫游触发小米 SIM 激活",
                    summary = "阻止境外或漫游状态下后台自动发送国际激活短信产生扣费",
                    checked = config.blockSim2RoamActivate,
                    onCheckedChange = { v -> onUpdate { it.copy(blockSim2RoamActivate = v) } }
                )
            }
        }
    }
}
