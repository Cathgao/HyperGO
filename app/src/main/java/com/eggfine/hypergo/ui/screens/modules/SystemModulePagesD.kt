package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.CommAndModemConfig
import com.eggfine.hypergo.hook.core.HyperAiConfig
import com.eggfine.hypergo.hook.core.Island4AndFlashlightConfig
import com.eggfine.hypergo.hook.core.SubScreenConfig
import com.eggfine.hypergo.hook.core.UtilitiesAndImeConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoSliderItem
import com.eggfine.hypergo.ui.designsystem.HyperGoSwitchItem
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import kotlin.math.roundToInt

@Composable
fun SubScreenPage(
    config: SubScreenConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((SubScreenConfig) -> SubScreenConfig) -> Unit,
    onRestartSubScreen: () -> Unit = {}
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("小米 17 Pro 妙享背屏生态")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除贴背屏与背屏应用白名单",
                    summary = "开放任意三方应用投送与贴背屏固定，解除包名白名单限制",
                    checked = config.unlockAllAppsAndPin,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAllAppsAndPin = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解锁背屏实时看板与全音乐歌词",
                    summary = "解除便签贴纸字数限制，允许三方音乐应用在背屏显示实时歌词",
                    checked = config.enableLiveBoardAndLyric,
                    onCheckedChange = { v -> onUpdate { it.copy(enableLiveBoardAndLyric = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "自定义背屏显示超时秒数",
                    value = config.customDisplayTimeoutSec.toFloat(),
                    valueRange = 0f..300f,
                    defaultValue = 0f,
                    unitSuffix = "s",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val sec = raw.roundToInt()
                        if (sec < 15) "系统默认" else "${sec}s"
                    },
                    onLiveValueChange = { raw ->
                        val sec = raw.roundToInt()
                        val normalized = if (sec < 8) 0 else sec.coerceIn(15, 300)
                        onUpdate { it.copy(customDisplayTimeoutSec = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val sec = raw.roundToInt()
                        val normalized = if (sec < 8) 0 else sec.coerceIn(15, 300)
                        onUpdate { it.copy(customDisplayTimeoutSec = normalized) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("智能助理负一屏增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除负一屏小部件数量上限",
                    summary = "突破智能助理卡片添加数量限制并优化小部件毛玻璃模糊质感",
                    checked = config.paUnlockUnlimitedWidgets,
                    onCheckedChange = { v -> onUpdate { it.copy(paUnlockUnlimitedWidgets = v) } }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = "重开妙享背屏与智能助理生效",
                    summary = "一键重启背屏中心与智能助理进程使最新配置立即生效",
                    trailingText = "立即重开",
                    onClick = onRestartSubScreen
                )
            }
        }
    }
}

@Composable
fun Island4AndFlashlightPage(
    config: Island4AndFlashlightConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((Island4AndFlashlightConfig) -> Island4AndFlashlightConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("超级岛 4.0 × Android 17 实时通知")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "三方进度与实时状态桥接上岛",
                    summary = "将下载、外卖、打车与 Android 17 Live Updates 进度通知转化为超级岛胶囊",
                    checked = config.bridgeProgressToIsland,
                    onCheckedChange = { v -> onUpdate { it.copy(bridgeProgressToIsland = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除焦点通知与 AI 摘要白名单",
                    summary = "开放全部应用使用焦点通知卡片与通知中心 AI 智能摘要",
                    checked = config.unlockAiNotifSummaryAndFocus,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockAiNotifSummaryAndFocus = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "增强超级岛多岛切换与快捷手势",
                    summary = "优化超级岛左右滑动切换多任务胶囊与长按展开小窗手感",
                    checked = config.enhanceIslandGestures,
                    onCheckedChange = { v -> onUpdate { it.copy(enhanceIslandGestures = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("锁屏手电筒增强")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "锁屏手电筒入口触发时自动点亮",
                    summary = "从锁屏左下角唤起手电筒调光面板时立即点亮照明，无需二次点击",
                    checked = config.lockscreenFlashlightAutoOn,
                    onCheckedChange = { v -> onUpdate { it.copy(lockscreenFlashlightAutoOn = v) } }
                )
            }
        }
    }
}

@Composable
fun HyperAiPage(
    config: HyperAiConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((HyperAiConfig) -> HyperAiConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("澎湃 AI、超级小爱与语音唤醒")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除小爱识屏与圈选应用黑名单",
                    summary = "移除哔哩哔哩、抖音、小红书、相册等 24 款应用的识屏封锁",
                    checked = config.unlockRecognizeBlacklist,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockRecognizeBlacklist = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "开放全局 AI 写作与设备记忆白名单",
                    summary = "解除全局 AI 写作面板与小爱设备记忆的应用场景及机型限制",
                    checked = config.unlockGlobalAiWritingAndMemory,
                    onCheckedChange = { v -> onUpdate { it.copy(unlockGlobalAiWritingAndMemory = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "允许无网离线录入语音唤醒词",
                    summary = "无需连接互联网即可在本地完成超级小爱语音唤醒词录制",
                    checked = config.voiceTriggerOfflineEnroll,
                    onCheckedChange = { v -> onUpdate { it.copy(voiceTriggerOfflineEnroll = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "全链路去除澎湃 AI 与内测水印",
                    summary = "清除超级小爱识屏、AI 写作与生成图片的底部水印标识",
                    checked = config.removeAllAiWatermarks,
                    onCheckedChange = { v -> onUpdate { it.copy(removeAllAiWatermarks = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("传送门、浏览器解绑与目录净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "允许 AI 搜索与复制链接用任意浏览器",
                    summary = "解除澎湃 AI 引擎卡片强绑小米浏览器限制，支持调用默认浏览器",
                    checked = config.openAiLinksInAnyBrowser,
                    onCheckedChange = { v -> onUpdate { it.copy(openAiLinksInAnyBrowser = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "传送门链接使用任意浏览器打开",
                    summary = "小米传送门分词搜索与网址点击直接交由系统默认或自选浏览器处理",
                    checked = config.portalOpenInAnyBrowser,
                    onCheckedChange = { v -> onUpdate { it.copy(portalOpenInAnyBrowser = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "重定向根目录 AIVS 缓存文件夹",
                    summary = "阻止超级小爱在内置存储根目录生成 AIVS 垃圾目录",
                    checked = config.redirectAivsFolder,
                    onCheckedChange = { v -> onUpdate { it.copy(redirectAivsFolder = v) } }
                )
                HyperGoDivider()
                HyperGoTextInputItem(
                    title = "超级小爱自定义搜索 URL",
                    value = config.xiaoaiCustomSearchEngineUrl,
                    placeholder = "含 %s 关键词占位符，留空使用系统默认",
                    onValueConfirm = { v -> onUpdate { it.copy(xiaoaiCustomSearchEngineUrl = v.trim()) } }
                )
            }
        }
    }
}

@Composable
fun CommAndModemPage(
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
            HyperGoSectionTitle("短信净化与验证码提取")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "屏蔽短信推广卡片与底部菜单",
                    summary = "隐藏通知类短信服务号底部推广按钮、卡片广告与营销入口",
                    checked = config.mmsBlockAdsAndButtons,
                    onCheckedChange = { v -> onUpdate { it.copy(mmsBlockAdsAndButtons = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "收到短信验证码自动复制到剪贴板",
                    summary = "智能提取新收到的数字或字母验证码并自动写入剪贴板",
                    checked = config.mmsAutoCopyOtp,
                    onCheckedChange = { v -> onUpdate { it.copy(mmsAutoCopyOtp = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "关闭境外短信与疑似诈骗风险横幅",
                    summary = "移除短信会话顶部的境外号码与疑似风险警示条",
                    checked = config.mmsDisableFraudTips,
                    onCheckedChange = { v -> onUpdate { it.copy(mmsDisableFraudTips = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("通讯录与拨号净化")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "屏蔽通讯录与拨号页营业厅广告",
                    summary = "移除拨号黄页弹窗、好物卡片与双卡推广横幅并停用离线云控",
                    checked = config.contactsBlockAds,
                    onCheckedChange = { v -> onUpdate { it.copy(contactsBlockAds = v) } }
                )
            }
        }
    }
}

@Composable
fun UtilitiesAndImePage(
    config: UtilitiesAndImeConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: ((UtilitiesAndImeConfig) -> UtilitiesAndImeConfig) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item {
            HyperGoSectionTitle("弹幕通知与万能遥控")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "屏蔽万能遥控开屏与信息流广告",
                    summary = "净化万能遥控启动页、插屏及首页推广位",
                    checked = config.remoteControllerBlockAds,
                    onCheckedChange = { v -> onUpdate { it.copy(remoteControllerBlockAds = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除弹幕通知应用白名单限制",
                    summary = "允许在游戏与横屏场景下接收全部三方应用的弹幕通知",
                    checked = config.barrageUnlockAllApps,
                    onCheckedChange = { v -> onUpdate { it.copy(barrageUnlockAllApps = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "弹幕通知设为不可点击防误触",
                    summary = "飘过屏幕的弹幕穿透触控事件，防止全屏游戏激战时误点跳转",
                    checked = config.barrageNonClickable,
                    onCheckedChange = { v -> onUpdate { it.copy(barrageNonClickable = v) } }
                )
                HyperGoDivider()
                HyperGoSliderItem(
                    title = "自定义弹幕最大显示字数",
                    value = config.barrageMaxLength.toFloat(),
                    valueRange = 0f..120f,
                    defaultValue = 0f,
                    unitSuffix = "字",
                    isInteger = true,
                    liveUpdateWhileDragging = true,
                    valueLabel = { raw ->
                        val len = raw.roundToInt()
                        if (len < 16) "系统默认" else "${len} 字"
                    },
                    onLiveValueChange = { raw ->
                        val len = raw.roundToInt()
                        val normalized = if (len < 8) 0 else len.coerceIn(16, 120)
                        onUpdate { it.copy(barrageMaxLength = normalized) }
                    },
                    onValueChangeFinished = { raw ->
                        val len = raw.roundToInt()
                        val normalized = if (len < 8) 0 else len.coerceIn(16, 120)
                        onUpdate { it.copy(barrageMaxLength = normalized) }
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("备份换机、云同步与通行密钥")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解除小米备份与换机应用限制",
                    summary = "允许完整备份与迁移受限系统组件及全部三方应用数据",
                    checked = config.backupAndHuanjiUnlockAll,
                    onCheckedChange = { v -> onUpdate { it.copy(backupAndHuanjiUnlockAll = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "补全小米云同步列表与动态令牌同步",
                    summary = "开放完整云同步应用开关并启用密码管理 TOTP 动态口令云同步",
                    checked = config.cloudAndPasswordsUnlockSync,
                    onCheckedChange = { v -> onUpdate { it.copy(cloudAndPasswordsUnlockSync = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除 MI FIDO 通行密钥三方限制",
                    summary = "绕过厂商签名与域名白名单校验，允许任意应用调用系统 Passkeys",
                    checked = config.miFidoUnlockPasskeys,
                    onCheckedChange = { v -> onUpdate { it.copy(miFidoUnlockPasskeys = v) } }
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        item {
            HyperGoSectionTitle("三方输入法与常用语剪贴板")
            HyperGoCard {
                HyperGoSwitchItem(
                    title = "解锁三方输入法全面屏底部优化",
                    summary = "为任意第三方输入法开放系统原生底部抬高与收起键盘栏支持",
                    checked = config.imeUnlockFullScreenBar,
                    onCheckedChange = { v -> onUpdate { it.copy(imeUnlockFullScreenBar = v) } }
                )
                HyperGoDivider()
                HyperGoSwitchItem(
                    title = "解除常用语与系统剪贴板条数及时限",
                    summary = "突破常用语数量上限并阻止系统剪贴板历史自动过期清空",
                    checked = config.phraseUnlockClipboardLimits,
                    onCheckedChange = { v -> onUpdate { it.copy(phraseUnlockClipboardLimits = v) } }
                )
            }
        }
    }
}
