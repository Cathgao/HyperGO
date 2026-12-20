package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.MarketConfig
import com.eggfine.hypergo.hook.core.PackageInstallerConfig
import com.eggfine.hypergo.hook.core.SecurityAndAntiFraudConfig
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.hook.core.UpdaterConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem

@Composable
fun PackageInstallerPage(
    config: PackageInstallerConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((PackageInstallerConfig) -> PackageInstallerConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("界面净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "屏蔽安装页广告与推荐",
                    summary = "隐藏应用推荐卡片与推广横幅",
                    checked = config.disableAdsAndRecommend,
                    onCheckedChange = { v -> onUpdate { it.copy(disableAdsAndRecommend = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "安装页显示完整应用信息",
                    summary = "额外展示包名、版本号、Target SDK 与体积",
                    checked = config.showExtendedApkInfo,
                    onCheckedChange = { v -> onUpdate { it.copy(showExtendedApkInfo = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("限制解除")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除纯净模式与风险拦截",
                    summary = "关闭安全守护提示与 FullSafe 限制",
                    checked = config.disableRiskAndSafeMode,
                    onCheckedChange = { v -> onUpdate { it.copy(disableRiskAndSafeMode = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除频繁安装次数限制",
                    summary = "将风控等级固定为 0，避免弹出密码验证",
                    checked = config.disableInstallCountLimit,
                    onCheckedChange = { v -> onUpdate { it.copy(disableInstallCountLimit = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "跳过云端安全扫描",
                    summary = "安装前不阻塞等待在线风险查杀",
                    checked = config.disableCloudVirusScan,
                    onCheckedChange = { v -> onUpdate { it.copy(disableCloudVirusScan = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "伪装无网极速安装",
                    summary = "让安装器判定离线以跳过联网检查与广告",
                    checked = config.pretendOfflineInstall,
                    onCheckedChange = { v -> onUpdate { it.copy(pretendOfflineInstall = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "全部视为系统应用安装",
                    checked = config.treatAllAsSystemApp,
                    onCheckedChange = { v -> onUpdate { it.copy(treatAllAsSystemApp = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("来源伪装")
            HyperGoCard {
                HyperGoTextInputItem(
                    title = "自定义安装来源包名",
                    value = config.spoofInstallerSource,
                    placeholder = "留空默认，例如 com.xiaomi.market",
                    onValueConfirm = { v -> onUpdate { it.copy(spoofInstallerSource = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun MarketPage(
    config: MarketConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((MarketConfig) -> MarketConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("广告与弹窗净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "跳过开屏广告",
                    checked = config.skipSplashAd,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSplashAd = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "净化搜索与推荐广告",
                    summary = "过滤热词、搜索推荐、我的页推广与横幅广告",
                    checked = config.blockPageAndSearchAds,
                    onCheckedChange = { v -> onUpdate { it.copy(blockPageAndSearchAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "屏蔽更新弹窗与自动更新卡片",
                    checked = config.blockUpdateDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(blockUpdateDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏应用安全检测",
                    summary = "移除我的页与设置中的应用安全检测卡片",
                    checked = config.hideAppSecurityCheck,
                    onCheckedChange = { v -> onUpdate { it.copy(hideAppSecurityCheck = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁止后台监控应用安装卸载",
                    summary = "拦截应用商店后台 PackageMonitor 静默监听与列表上报",
                    checked = config.blockBgAppMonitor,
                    onCheckedChange = { v -> onUpdate { it.copy(blockBgAppMonitor = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("外观定制与机型伪装")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "禁止商店营销换标",
                    checked = config.disableCustomizeIcon,
                    onCheckedChange = { v -> onUpdate { it.copy(disableCustomizeIcon = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "强制开启底栏模糊",
                    checked = config.forceBottomBarBlur,
                    onCheckedChange = { v -> onUpdate { it.copy(forceBottomBarBlur = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "商店机型伪装",
                    value = config.spoofMarketDevice,
                    placeholder = "留空默认，例如 2509FPN0BC 或 pandora",
                    onValueConfirm = { v -> onUpdate { it.copy(spoofMarketDevice = v.trim()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("隐藏底部标签页")
            HyperGoCard {
                SystemModuleCatalog.marketBottomTabs.forEachIndexed { idx, tab ->
                    if (idx > 0) HyperGoDivider()
                    HyperGoSwitchItem(
                        title = "隐藏「${tab.label}」标签",
                        checked = config.hiddenTabs.contains(tab.tag),
                        onCheckedChange = { hide ->
                            onUpdate { c ->
                                val next = c.hiddenTabs.toMutableSet()
                                if (hide) next.add(tab.tag) else next.remove(tab.tag)
                                c.copy(hiddenTabs = next)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun UpdaterPage(
    config: UpdaterConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((UpdaterConfig) -> UpdaterConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("更新控制")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "禁用本地包 OTA 校验",
                    summary = "关闭 support_ota_validate，允许手动选择卡刷包",
                    checked = config.disableOtaValidate,
                    onCheckedChange = { v -> onUpdate { it.copy(disableOtaValidate = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "屏蔽新版本弹窗与自动下载",
                    checked = config.blockAutoUpdateDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(blockAutoUpdateDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "拦截 SOTA 静默组件更新",
                    summary = "全局清空 XmsUpdateInfo 静默更新列表",
                    checked = config.blockSotaUpdates,
                    onCheckedChange = { v -> onUpdate { it.copy(blockSotaUpdates = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "按包名细粒度过滤 SOTA",
                    value = config.sotaFilterPackages,
                    placeholder = "逗号分隔包名，全局拦截关闭时仅屏蔽指定包",
                    onValueConfirm = { v -> onUpdate { it.copy(sotaFilterPackages = v.trim()) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("版本检测伪装")
            HyperGoCard {
                HyperGoTextInputItem(
                    title = "伪装机型代号（mod_device）",
                    value = config.spoofModDevice,
                    placeholder = "留空默认，例如 pandora",
                    onValueConfirm = { v -> onUpdate { it.copy(spoofModDevice = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "伪装 Android 版本号",
                    value = config.spoofAndroidVersion,
                    placeholder = "留空默认，例如 17",
                    onValueConfirm = { v -> onUpdate { it.copy(spoofAndroidVersion = v.trim()) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "伪装 HyperOS / XMS 版本号",
                    value = config.spoofOsVersion,
                    placeholder = "留空默认，例如 OS4.0.6.0.XBLCNXM",
                    onValueConfirm = { v -> onUpdate { it.copy(spoofOsVersion = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun AntiFraudAndTelemetryPage(
    config: SecurityAndAntiFraudConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SecurityAndAntiFraudConfig) -> SecurityAndAntiFraudConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("系统内置反诈（XSOF）")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "阻止写入反诈数据库",
                    summary = "拦截 FraudDetectionProvider 写入安装、通话与网址记录",
                    checked = config.blockXsofFraudDb,
                    onCheckedChange = { v -> onUpdate { it.copy(blockXsofFraudDb = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "停用截屏、通话与录屏监听服务",
                    summary = "禁用 MiFraudDetectionService 后台事件与投屏监听",
                    checked = config.blockXsofSensorMonitor,
                    onCheckedChange = { v -> onUpdate { it.copy(blockXsofSensorMonitor = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "拒绝外部 XSOF 风险行为查询",
                    summary = "拦截 MiSafetyDetectService 与 XSOFProvider 跨进程调用",
                    checked = config.denyXsofExternalQuery,
                    onCheckedChange = { v -> onUpdate { it.copy(denyXsofExternalQuery = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁用支付页监听与反诈广播",
                    summary = "停用 PayActivityMonitorService 与 AntiFraudReceiver",
                    checked = config.blockPayAndAntiFraudMonitor,
                    onCheckedChange = { v -> onUpdate { it.copy(blockPayAndAntiFraudMonitor = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("安全守护（GuardProvider）")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "禁止静默上传 APK 与应用列表",
                    summary = "拦截 PackageUploadWorker 与 CollectPackagesAction",
                    checked = config.blockGuardApkUpload,
                    onCheckedChange = { v -> onUpdate { it.copy(blockGuardApkUpload = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "拦截远程推送指令与环境上报",
                    summary = "屏蔽远控透传消息、Root 检测及设备状态上报",
                    checked = config.blockGuardPushAndRootReport,
                    onCheckedChange = { v -> onUpdate { it.copy(blockGuardPushAndRootReport = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("云控与遥测服务")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "禁用 Joyose 云控与定时任务",
                    summary = "拦截云端温控/性能下发与后台拉取任务",
                    checked = config.blockJoyoseCloudControl,
                    onCheckedChange = { v -> onUpdate { it.copy(blockJoyoseCloudControl = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "拦截 MiTrustService 状态上报",
                    summary = "阻止硬件安全挑战与设备状态远程查询",
                    checked = config.blockMiTrustDeviceStatus,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMiTrustDeviceStatus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "拦截小米分析与 OneTrack 遥测",
                    summary = "停用 com.miui.analytics 全部上传服务与 Provider",
                    checked = config.blockMiuiAnalytics,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMiuiAnalytics = v) } }
                )
            }
        }
    }
}

@Composable
fun SecurityCenterUiPage(
    config: SecurityAndAntiFraudConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SecurityAndAntiFraudConfig) -> SecurityAndAntiFraudConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("权限与安装拦截解除")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "跳过高危确认 5s / 10s 倒计时",
                    summary = "无障碍、USB 调试模拟点击等确认弹窗无需读秒立即放行",
                    checked = config.skipHighRiskCountdown,
                    onCheckedChange = { v -> onUpdate { it.copy(skipHighRiskCountdown = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "跳过 USB 安装拦截与无障碍查杀",
                    summary = "禁用 ADB 装包二次账号验证，阻止后台静默关闭已授权无障碍服务",
                    checked = config.bypassUsbInstallAndA11yGuard,
                    onCheckedChange = { v -> onUpdate { it.copy(bypassUsbInstallAndA11yGuard = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "拦截应用链式启动确认弹窗",
                    summary = "移除「想要打开某某应用」跨应用跳转二次确认框",
                    checked = config.removeChainLaunchDialog,
                    onCheckedChange = { v -> onUpdate { it.copy(removeChainLaunchDialog = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "禁止发送「发现恶意应用」通知",
                    summary = "关闭风险应用警告弹窗与强制断网拦截",
                    checked = config.blockMalwareAppNotification,
                    onCheckedChange = { v -> onUpdate { it.copy(blockMalwareAppNotification = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "移除应用信息页「举报」按钮",
                    summary = "隐藏应用详情页右上角或底部的违规举报入口",
                    checked = config.removeAppInfoReportButton,
                    onCheckedChange = { v -> onUpdate { it.copy(removeAppInfoReportButton = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("首页净化、满分锁定与工具箱")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "锁定安全得分 100 分",
                    summary = "固定首页体检满分为 100 分并禁用自动扣分诱导",
                    checked = config.lockSecurityScore100,
                    onCheckedChange = { v -> onUpdate { it.copy(lockSecurityScore100 = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "净化首页推荐卡片与红点",
                    summary = "移除常用功能推广、热门资讯卡片与六宫格红点",
                    checked = config.cleanSecurityHomeCards,
                    onCheckedChange = { v -> onUpdate { it.copy(cleanSecurityHomeCards = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "跳过手机管家启动屏",
                    summary = "启动手机管家直达主页，跳过开屏广告过渡页",
                    checked = config.skipSecuritySplash,
                    onCheckedChange = { v -> onUpdate { it.copy(skipSecuritySplash = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "净化侧边栏与游戏视频工具箱",
                    summary = "去侧边栏推荐应用、屏蔽游戏中心广告并解除视频工具箱温控限制",
                    checked = config.cleanSidebarGameVideoToolbox,
                    onCheckedChange = { v -> onUpdate { it.copy(cleanSidebarGameVideoToolbox = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("应用管理、应用锁与省电增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "应用信息页极客详情与点击启动",
                    summary = "展示 APK 路径、UID 与 SDK 版本，点击应用图标直接启动该应用",
                    checked = config.enhanceAppInfoGeekDetails,
                    onCheckedChange = { v -> onUpdate { it.copy(enhanceAppInfoGeekDetails = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "开放系统应用联网与省电控制",
                    summary = "允许开关预装系统组件的移动数据、WLAN 联网与后台省电策略",
                    checked = config.unlockSystemAppNetworkAndBattery,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockSystemAppNetworkAndBattery = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除气泡通知应用白名单",
                    summary = "允许任意聊天与日常应用启用系统原生悬浮气泡对话",
                    checked = config.unlockBubbleWhitelist,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockBubbleWhitelist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "应用锁数字键盘随机乱序",
                    summary = "每次输入应用锁 PIN 码时随机打乱数字键位防止旁人窥视",
                    checked = config.appLockShufflePin,
                    onCheckedChange = { v -> onUpdate { it.copy(appLockShufflePin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "隐藏 20% 低电量警告弹窗",
                    summary = "电量降至 20% 时不再弹出全屏打断式省电提示框",
                    checked = config.hideLowBattery20Dialog,
                    onCheckedChange = { v -> onUpdate { it.copy(hideLowBattery20Dialog = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("耗电排行增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "耗电排行显示屏幕耗电与亮屏时长",
                    summary = "在电池使用详情中恢复屏幕硬件耗电占比与亮屏时间",
                    checked = config.showBatteryScreenUsage,
                    onCheckedChange = { v -> onUpdate { it.copy(showBatteryScreenUsage = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "耗电排行显示隐藏应用与系统耗电",
                    summary = "完整展示 Android 系统核心与后台隐藏服务的真实耗电",
                    checked = config.showBatteryHiddenAndSystem,
                    onCheckedChange = { v -> onUpdate { it.copy(showBatteryHiddenAndSystem = v) } }
                )
            }
        }
    }
}
