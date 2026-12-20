package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.BrowserConfig
import com.eggfine.hypergo.hook.core.ConnectAndAudioConfig
import com.eggfine.hypergo.hook.core.DownloadsConfig
import com.eggfine.hypergo.hook.core.TelecomConfig
import com.eggfine.hypergo.hook.core.ThemeManagerConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem

@Composable
fun DownloadsPage(
    config: DownloadsConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((DownloadsConfig) -> DownloadsConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("下载目录与界面净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "阻止创建 .xlDownload 目录",
                    summary = "拦截下载引擎在内置存储根目录生成迅雷缓存文件夹",
                    checked = config.blockXlDownloadDir,
                    onCheckedChange = { v -> onUpdate { it.copy(blockXlDownloadDir = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏迅雷品牌图标与文案",
                    summary = "净化下载管理界面中的迅雷加速标识与推广文案",
                    checked = config.hideXunleiBrand,
                    onCheckedChange = { v -> onUpdate { it.copy(hideXunleiBrand = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "始终显示完整下载链接",
                    summary = "下载详情页完整展示原始 URL 并支持直接复制",
                    checked = config.showFullDownloadUrl,
                    onCheckedChange = { v -> onUpdate { it.copy(showFullDownloadUrl = v) } }
                )
            }
        }
    }
}

@Composable
fun BrowserPage(
    config: BrowserConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((BrowserConfig) -> BrowserConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("广告与更新净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "跳过开屏并屏蔽营销广告",
                    summary = "拦截开屏广告、首页营销弹窗与信息流广告位",
                    checked = config.skipSplashAndAds,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSplashAndAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁用应用内更新检查与弹窗",
                    summary = "阻止浏览器自动检测新版本及弹出升级提示",
                    checked = config.blockUpdateCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(blockUpdateCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏简洁版主页顶栏",
                    summary = "移除简洁主页顶部冗余导航与天气推广栏",
                    checked = config.hideSimpleHomeHeader,
                    onCheckedChange = { v -> onUpdate { it.copy(hideSimpleHomeHeader = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("浏览体验与高级调试")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "恢复「搜索精选」开关",
                    summary = "在浏览器设置中重新显示被隐藏的搜索精选控制项",
                    checked = config.restoreSearchSelection,
                    onCheckedChange = { v -> onUpdate { it.copy(restoreSearchSelection = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "切换 UA 时同步更新 Client Hints",
                    summary = "桌面与手机 UA 切换时同步修正 navigator.userAgentData",
                    checked = config.syncClientHintsUa,
                    onCheckedChange = { v -> onUpdate { it.copy(syncClientHintsUa = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "修复返回键并禁用网址黑名单",
                    summary = "防止网页劫持返回手势，解除内置云端网址访问拦截",
                    checked = config.fixBackKeyAndDisableBlacklist,
                    onCheckedChange = { v -> onUpdate { it.copy(fixBackKeyAndDisableBlacklist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "启用旧版 Debug 与预发切换入口",
                    summary = "解锁内置调试面板与高级网页排错选项",
                    checked = config.enableDebugAndPreRelease,
                    onCheckedChange = { v -> onUpdate { it.copy(enableDebugAndPreRelease = v) } }
                )
            }
        }
    }
}

@Composable
fun ThemeManagerPage(
    config: ThemeManagerConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((ThemeManagerConfig) -> ThemeManagerConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("界面净化与下载限制")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "跳过开屏并去除主题壁纸广告",
                    summary = "屏蔽启动页广告、推荐横幅与详情页推广卡片",
                    checked = config.skipSplashAndAds,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSplashAndAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "未登录突破免费资源下载限制",
                    summary = "解除游客模式下每日 10 次免费主题壁纸下载上限",
                    checked = config.unlockFreeAndGuestLimit,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockFreeAndGuestLimit = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("本地导入与隐藏功能")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "恢复本地主题导入按钮",
                    summary = "在我的页面重新开放本地 mtz 主题包导入入口",
                    checked = config.restoreLocalThemeImport,
                    onCheckedChange = { v -> onUpdate { it.copy(restoreLocalThemeImport = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解锁 AI 壁纸创作入口",
                    summary = "开启机型受限的 AI 动态与生成式壁纸功能",
                    checked = config.unlockAiWallpaperEntry,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAiWallpaperEntry = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "兼容旧版系统主题包",
                    summary = "调整主题版本兼容检测，正常应用旧版主题资源",
                    checked = config.bypassOldThemeVersionCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassOldThemeVersionCheck = v) } }
                )
            }
        }
    }
}

@Composable
fun TelecomPage(
    config: TelecomConfig,
    connectConfig: ConnectAndAudioConfig = ConnectAndAudioConfig(),
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((TelecomConfig) -> TelecomConfig) -> Unit,
    onUpdateConnect: ((ConnectAndAudioConfig) -> ConnectAndAudioConfig) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("全应用 AI VoIP 通话录音")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解锁全应用 VoIP 无痕通话录音",
                    summary = "开放微信、飞书、Telegram 等全应用系统级录音与超级岛胶囊指示",
                    checked = connectConfig.voipUnlockAllAppsRecording,
                    onCheckedChange = { v -> onUpdateConnect { it.copy(voipUnlockAllAppsRecording = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "开放全机型蓝牙收音与跨端音频",
                    summary = "解除蓝牙耳机通话收音与跨设备音频流转型号白名单",
                    checked = connectConfig.voipUnlockBtAndDistAudio,
                    onCheckedChange = { v -> onUpdateConnect { it.copy(voipUnlockBtAndDistAudio = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("系统电话与拨号净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "隐藏视频彩铃（CRBT）",
                    summary = "来去电保持纯净通话界面，不加载运营商视频彩铃画面",
                    checked = config.hideVideoCrbt,
                    onCheckedChange = { v -> onUpdate { it.copy(hideVideoCrbt = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "悬浮通知接听不跳全屏",
                    summary = "横幅来电点击接听后保持顶部状态胶囊通话，不打断前台应用",
                    checked = config.floatingAnswerNoFullScreen,
                    onCheckedChange = { v -> onUpdate { it.copy(floatingAnswerNoFullScreen = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "允许直接拨打呼叫转移 MMI 码",
                    summary = "放行标准呼叫转移补充业务码拨号，跳过反诈丢弃拦截",
                    checked = config.allowCallForwardMmi,
                    onCheckedChange = { v -> onUpdate { it.copy(allowCallForwardMmi = v) } }
                )
            }
        }
    }
}
