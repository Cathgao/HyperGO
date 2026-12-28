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

为 HyperOS 4 制作的 LSPosed 模块：改状态栏、超级岛、桌面手势和系统应用，每一项都能单独开关

**[下载](https://github.com/EggFine/HyperGO/releases)** &emsp; [功能](#功能) &emsp; [安装](#安装) &emsp; [常见问题](#常见问题) &emsp; [反馈](https://github.com/EggFine/HyperGO/issues/new/choose)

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
- **时钟**：日期、农历、电池数据、倒计时和自己的文字随意组合，每一段都能单独设置字体和颜色
- **电池、信号、网速**：多种样式，设置页里就能看到状态栏的实时预览

**超级岛、桌面与手势**

- **超级岛**：常驻显示、尺寸调整、第三方应用进度
- **单手小屏**：在小白条上下滑，整个屏幕缩小到左下或右下角
- **小白条和 AI 键**：轻触、双击、长按、下滑各做什么由你定，可以是手电筒、相机、小爱识屏、打开应用，或执行一条命令
- **小窗、侧滑返回、最近任务、负一屏**

**系统与应用**

- **「我的设备」页**：换背景、文字和卡片，内置八种模板
- **字体工坊、动态壁纸、系统设置里的隐藏选项**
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
| **状态栏** | 整体布局、双排状态栏、融合图标、显示的图标、图标排列、点击手势、时钟、字体与粗细、移动信号、双排信号、5G / 4G 标识、Wi-Fi、网速、电池、实时电池信息 |
| **超级岛** | 常驻显示、应用通知、第三方应用进度、小窗与手势 |
| **桌面与手势** | 手势提示线、侧滑返回、AI 键、单手小屏、最近任务与负一屏、小窗 |
| **通知与控制中心** | 通知中心、气泡与弹幕通知、控制中心、锁屏手电筒 |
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

从 1.4.0 起可以在应用内更新：HyperGO 每天最多查询一次新版本，由你决定要不要下载和安装，也可以在设置里关掉。打开「关于」页时还会查一下 GitHub 上的 Star 数，关掉检查更新后也不再查。Alive 壁纸里的花卉、文字和部分照片动画需要另外的素材，点一下才会从 [HyperGO-Extras](https://github.com/EggFine/HyperGO-Extras) 下载。除此之外，HyperGO 自己不联网。

## 常见问题

<details>
<summary><b>打开功能后没有变化</b></summary>

<br>

先确认首页是「已激活」，对应的应用在作用域里，并且已经重开过。系统框架相关的功能要重启手机。

不同机型和系统版本的内部实现不一样，个别功能可能不生效。「设置 > 运行记录」会列出没生效的功能和原因，不需要 Root。

欢迎从「关于 > 反馈问题」提交，机型和版本会自动填好。请附上在「运行记录」里导出的排错包。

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

## 从源码构建

需要 JDK 17、Android SDK Platform 37、NDK 28.2.13676358 和 CMake 3.22.1：

```shell
./gradlew assembleDebug
```

自己构建的版本和发布版签名不同，不能互相覆盖安装。

## 致谢

[libxposed](https://github.com/libxposed)、[DexKit](https://github.com/LuckyPray/DexKit)、[miuix](https://github.com/compose-miuix-ui/miuix) 和 [Jetpack Compose](https://github.com/androidx/androidx)，均以 Apache-2.0 许可证发布。

## 许可证与免责声明

HyperGO 以 [GPL-3.0-or-later](LICENSE) 发布，是第三方开源项目，与小米公司无关。HyperOS 是小米公司的商标。

> [!WARNING]
> HyperGO 会修改系统组件，可能导致系统界面崩溃、功能异常甚至无法开机。使用前请备份，并确认自己有办法恢复。核心破解、关闭反诈与数据上传等功能会降低安全性，请想清楚再开。本软件不提供任何担保，后果由使用者自己承担。
