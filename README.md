<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/banner-dark.webp">
  <img src="docs/images/banner-light.webp" alt="HyperGO：HyperOS 4 系统增强与定制" width="100%">
</picture>

<br>
<br>

<a href="https://github.com/EggFine/HyperGO/releases"><img src="https://img.shields.io/github/v/release/EggFine/HyperGO?include_prereleases&display_name=release&style=flat-square&labelColor=0D2430&color=1F86AE&label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC" alt="最新版本"></a>
<img src="https://img.shields.io/badge/HyperOS-4-1F86AE?style=flat-square&labelColor=0D2430" alt="HyperOS 4">
<img src="https://img.shields.io/badge/LSPosed-API%20102%2B-2A9AA5?style=flat-square&labelColor=0D2430" alt="LSPosed API 102+">
<a href="LICENSE"><img src="https://img.shields.io/badge/%E8%AE%B8%E5%8F%AF%E8%AF%81-GPL--3.0-3DB39C?style=flat-square&labelColor=0D2430" alt="GPL-3.0"></a>

<br>
<br>

**简体中文** &emsp; [English](docs/README.en.md) &emsp; [日本語](docs/README.ja.md) &emsp; [한국어](docs/README.ko.md) &emsp; [Deutsch](docs/README.de.md) &emsp; [Français](docs/README.fr.md) &emsp; [العربية](docs/README.ar.md)

<br>

为 HyperOS 4 制作的 LSPosed 模块：改状态栏、超级岛、桌面手势和系统应用，每一项都能单独开关

**[下载](https://github.com/EggFine/HyperGO/releases)** &emsp; [官网](https://hypergo.eggfine.com) &emsp; [功能](#功能) &emsp; [安装](#安装) &emsp; [常见问题](#常见问题) &emsp; [反馈](https://github.com/EggFine/HyperGO/issues/new/choose) &emsp; [捐赠](https://hypergo.eggfine.com/sponsor)

</div>

<br>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/app-dark.webp">
  <img src="docs/images/app-light.webp" alt="HyperGO 的四个页面：首页显示已激活和固定的功能，功能页按类别排列，融合图标页有六种预设，双排状态栏页可以拖动排列图标" width="100%">
</picture>

## 功能

**状态栏**

- **双排状态栏**：图标分成四个区域，拖动就能排列，高度不变
- **融合图标**：电量、Wi-Fi 和双卡信号画成一个图标，有六种预设，样式可以用代码分享
- **时钟**：日期、农历、天气、电池数据、倒计时和自己的文字随意组合，每一段都能单独设置字体和颜色
- **整行调整**：整行的大小和上下位置一起调，单个图标还能在此基础上再调
- **电池、信号、网速**：多种样式，设置页里就能看到状态栏的实时预览

**超级岛、桌面与手势**

- **超级岛**：常驻显示、尺寸调整、第三方应用进度
- **单手小屏**：在小白条上下滑，整个屏幕缩小到左下或右下角
- **小白条和 AI 键**：轻触、双击、长按、下滑各做什么由你定，可以是手电筒、相机、小爱识屏、打开应用，或执行一条命令
- **小窗、侧滑返回、最近任务、负一屏**

**通知与控制中心**

- **控制中心布局**：拖动卡片、改大小，把几个开关装进一张卡片，圆角和磁贴形状都能调。米家的设备可以直接放上来，点一下就开关
- **双卡 5G**：长按移动数据磁贴，一次切换两张卡的 5G，也可以阻止非上网卡使用 5G
- **音乐卡片和亮度**：音乐卡片可以用专辑封面作背景，进度条可以换成细线或波浪。点一下亮度图标就能切换自动亮度

**Flyme 专题**

- **mBack**：轻触和长按底部横条，各做什么由你定，原来的滑动手势不变
- **桌面侧边索引**：在桌面边缘滑到首字母，移到图标上松手打开
- **边角快捷小窗、下拉悬停、轻量打开**：从底部两角滑出常用应用，整屏下移方便单手点按，跨应用跳转优先用小窗
- **Flyme 小窗**：不管从哪里打开的小窗，都能像 Flyme 那样拖横条调大小，快速滑动变迷你、全屏，或收成屏幕边缘的一条细线
- **历代 Flyme**：从 Flyme 1 到 Flyme AIOS 2，每一代的特性都能亲手试，配上那一代的铃声
- **系统应用图标**：换成 Flyme 1 到 Flyme 12 的样子
- **Alive 壁纸**：画面随息屏、锁屏和解锁变化。可以改颜色、照片、文字和动作，做出自己的壁纸，分享给别人，也能每天或按时段自动更换
- **Flyme 铃声**：43 首原版铃声，来电时各按自己的节奏振动。短信、邮件、日历和其他通知也能各用一种 Flyme 提示音
- **Flyme 通知栏和控制中心**：换成 Flyme 的布局、外观和动画，横竖屏都适配。通知栏背后可以显示锁屏壁纸，状态栏里的彩色通知图标会变成单色

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/flyme-dark.webp">
  <img src="docs/images/flyme-light.webp" alt="Flyme 专题的四个页面：专题首页，历代 Flyme 里 Flyme 6 的开场和图标特性，以及 Alive 壁纸列表" width="100%">
</picture>

**系统与应用**

- **「我的设备」页**：换背景、文字和卡片，内置八种模板
- **字体工坊、动态壁纸、系统设置里的隐藏选项**
- **锁屏密码**：数字键盘可以随机排列，也可以像 Flyme 那样滑动输入
- **应用**：给单个应用设最高刷新率，长按桌面图标分享安装包，选中文字后的菜单里只留想要的应用
- **净化**：系统应用的广告和推荐、安装时的拦截与提示
- **互联**：小爱、蓝牙耳机、CarWith、跨设备互联、背屏

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/more-dark.webp">
  <img src="docs/images/more-light.webp" alt="另外三个页面：「我的设备」页的模板，单手小屏的位置和缩放比例，以及界面风格与光效" width="100%">
</picture>

<details>
<summary><b>全部功能页</b></summary>

<br>

| 分类 | 包含 |
| :-- | :-- |
| **状态栏** | 整体布局、双排状态栏、融合图标、显示的图标、图标排列、点击手势、时钟、字体与粗细、移动信号、双排信号、5G / 4G 标识、Wi-Fi、网速、电池、实时硬件信息 |
| **超级岛** | 常驻显示、超级岛通知、小窗与手势 |
| **桌面与手势** | 手势提示线、侧滑返回、AI 键、单手小屏、最近任务与负一屏、小窗 |
| **通知与控制中心** | 通知中心、控制中心、控制中心布局、锁屏手电筒 |
| **Flyme 专项复刻专题** | mBack、桌面侧边索引、下拉悬停、边角快捷小窗、轻量打开、Flyme 小窗、外观与动效、历代 Flyme、通知栏、控制中心、Alive 壁纸、Flyme 铃声、Flyme 通知铃声、系统应用图标、抛硬币 |
| **AI 与互联** | 小爱与传送门、蓝牙耳机、跨设备互联、CarWith 车载互联、背屏 |
| **应用与安装** | 安装限制、应用安装器、隐藏广告、应用商店、系统更新、浏览器与下载、主题壁纸、字体工坊 |
| **隐私与安全** | 反诈与数据上传、权限与手机管家、锁屏、截屏与剪贴板 |
| **系统** | 显示与声音、后台与性能、无线调试、通话与短信、双卡与 NFC、输入法、文件与备份、分享与搜索、系统设置、「我的设备」页 |

</details>

HyperGO 自己的界面有玻璃、原版和 Material 3 三种风格。光效可以换，也可以在光效工坊里自己做。支持简体中文、English、日本語、한국어、Deutsch、Français 和 العربية。

## 安装

需要 **HyperOS 4**、**arm64-v8a**，以及支持 libxposed API 102 的 **LSPosed**，建议用最新版。

1. 从 [Releases](https://github.com/EggFine/HyperGO/releases) 下载 APK 并安装，在 LSPosed 管理器里启用 HyperGO。
2. 重启手机，打开 HyperGO。首页显示「已激活」就可以用了，缺少作用域时按提示添加。
3. 打开想要的功能，再按底部的提示重开对应的应用或系统界面。

> [!TIP]
> 刚开始一次只开几项，确认稳定后再加。出问题时更容易知道是哪一项。

带 Canary 的是预览版，更新快，但不保证稳定。每个版本都附有 APK 的 SHA-256，可以用来核对下载的文件。

### 联网

HyperGO 只在下面这些时候联网，连接的都是 GitHub：

- **检查更新**：每天最多一次，由你决定要不要下载和安装。打开「关于」页时还会查一下 Star 数。在设置里关掉检查更新后，两者都不再查
- **公告**：最多每 6 小时一次，读取作者发布的已知问题等消息。设置里有单独的开关，没有动过时跟随检查更新，关掉检查更新后也不再查
- **Flyme 专题的素材**：历代 Flyme 的铃声和图标共 9.3 MB，第一次进入专题时会问你要不要下载。来电铃声（11.9 MB），通知铃声、控制中心和通知图标（共 2.4 MB），以及部分 Alive 壁纸也需要素材，由你点下载才会开始。文件都在 [HyperGO-Extras](https://github.com/EggFine/HyperGO-Extras)，也可以用其他设备下载，再从文件导入

## 常见问题

<details>
<summary><b>打开功能后没有变化</b></summary>

<br>

先确认首页是「已激活」，对应的应用在作用域里，并且已经重开过。系统框架相关的功能要重启手机。

不同机型和系统应用版本的内部实现不一样，个别功能可能不生效。「设置 > 运行记录」会列出没生效的功能和原因，不需要 Root。

欢迎从「关于 > 反馈问题」提交，机型、版本和运行情况会自动填好，提交前可以改。请附上在「运行记录」里导出的排错包。

</details>

<details>
<summary><b>系统界面或某个应用反复崩溃</b></summary>

<br>

某项功能连续出错三次后，HyperGO 会自动停用它，恢复系统原来的行为。次数可以在设置里改，首页会显示停用了几项。

如果系统界面、某个应用或整个系统接连崩溃，HyperGO 会暂停在其中运行，重启也不会自动恢复，直到你在「运行记录」里点「恢复运行」。

如果还是不正常，在 HyperGO 里关掉刚打开的功能，或者在 LSPosed 管理器里停用 HyperGO，然后重启。

</details>

<details>
<summary><b>怎么把自己的配置分享给别人</b></summary>

<br>

点功能页右上角的分享按钮，分享这一页的设置；想一次分享多个页面，用「设置 > 分享配置」。可以复制成代码，也可以发带二维码的图片或文件。

对方在「设置 > 导入配置」里粘贴代码，或打开图片和文件，确认每一项的变化后再导入。有风险的设置和个人内容默认不选，字体和图片不会包含在内。

</details>

<details>
<summary><b>换手机或重装后怎么恢复设置</b></summary>

<br>

在「设置 > 完整备份」导出文件，到新手机上用「导入配置」打开。备份里有你填写的文字，不建议发给别人。

</details>

<details>
<summary><b>卸载前要做什么</b></summary>

<br>

如果换过系统应用图标，先在「Flyme 专项复刻专题 > 系统应用图标」里点「恢复 HyperOS 图标」。图标保存在系统里，不会随 HyperGO 一起消失。其他功能在卸载并重启后不再生效。

</details>

## 从源码构建

需要 JDK 17、Android SDK Platform 37、NDK 28.2.13676358 和 CMake 3.22.1：

```shell
git submodule update --init
./gradlew assembleDebug
```

自己构建的版本和发布版签名不同，不能互相覆盖安装。

系统应用更新后怎样适配新版本，又不影响旧版本，见[应用版本兼容](docs/compat.md)。

## 支持 HyperGO

如果 HyperGO 帮到了你，欢迎点个 Star，让更多人看到它，也可以[赞助作者](https://hypergo.eggfine.com/sponsor)。所有功能都免费，不赞助也能直接用。

## 致谢

[libxposed](https://github.com/libxposed)、[DexKit](https://github.com/LuckyPray/DexKit)、[miuix](https://github.com/compose-miuix-ui/miuix) 和 [Jetpack Compose](https://github.com/androidx/androidx)，均以 Apache-2.0 许可证发布。

## 许可证与免责声明

HyperGO 以 [GPL-3.0-or-later](LICENSE) 发布，是第三方开源项目，与小米公司和魅族公司无关。HyperOS 是小米公司的商标，Flyme 是魅族公司的商标。

> [!WARNING]
> HyperGO 会修改系统组件，可能导致系统界面崩溃、功能异常甚至无法开机。使用前请备份，并确认自己有办法恢复。核心破解、关闭反诈与数据上传等功能会降低安全性，请想清楚再开。本软件不提供任何担保，后果由使用者自己承担。
