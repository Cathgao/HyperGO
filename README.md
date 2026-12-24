<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/banner-dark.webp">
  <img src="docs/images/banner-light.webp" alt="HyperGO：HyperOS 4 系统增强与定制" width="100%">
</picture>

<br>
<br>

<a href="https://github.com/EggFine/HyperGO/releases"><img src="https://img.shields.io/github/v/release/EggFine/HyperGO?include_prereleases&display_name=release&style=flat-square&labelColor=0C1D26&color=3DD5FF&label=Release" alt="Release"></a>
<a href="https://github.com/EggFine/HyperGO/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/EggFine/HyperGO/build.yml?branch=main&style=flat-square&labelColor=0C1D26&label=Build" alt="Build"></a>
<br>
<img src="https://img.shields.io/badge/HyperOS-4-3DD5FF?style=flat-square&labelColor=0C1D26" alt="HyperOS 4">
<img src="https://img.shields.io/badge/Android-15%2B-5FDFCB?style=flat-square&labelColor=0C1D26&logo=android&logoColor=white" alt="Android 15+">
<img src="https://img.shields.io/badge/LSPosed-API%20101%2B-A3EA6E?style=flat-square&labelColor=0C1D26" alt="LSPosed API 101+">
<img src="https://img.shields.io/badge/ABI-arm64--v8a-8CE6FF?style=flat-square&labelColor=0C1D26" alt="arm64-v8a">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-8FA6AE?style=flat-square&labelColor=0C1D26" alt="GPL-3.0"></a>

<br>
<br>

专为 HyperOS 4 原生适配的 LSPosed 系统增强与定制模块

[实机效果](#实机效果) &emsp; [功能](#功能) &emsp; [工作原理](#工作原理) &emsp; [运行要求](#运行要求) &emsp; [安装与使用](#安装与使用) &emsp; [从源码构建](#从源码构建) &emsp; [许可证](#许可证)

</div>

<br>

> [!NOTE]
> HyperGO 是第三方开源项目，与小米公司无关。HyperOS、MIUI 是小米公司的商标。

## 亮点

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/highlights-dark.webp">
  <img src="docs/images/highlights-light.webp" alt="五项亮点：两套界面风格；熔断保护，Hook 出错达到阈值（默认 3 次）时自动停用并回退系统原始逻辑；抗混淆定位，DexKit 按特征定位并缓存结果；原生层 Hook，为 Rust 与 Flutter 构建的 HyperOS 4 桌面提供支持；配置备份，设置可导出为 JSON 并恢复" width="100%">
</picture>

## 实机效果

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/showcase-dark.webp">
  <img src="docs/images/showcase-light.webp" alt="三张实机截图：双排信号图标设置页，带状态栏实时预览和 HyperOS 3、iOS 26、iOS 27、自定义 SVG 四种风格；桌面，状态栏显示双排信号与电量胶囊；超级岛，同时显示双排信号与电量胶囊" width="100%">
</picture>

<p align="center"><sub>HyperOS 4 实机截图</sub></p>

## 功能

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/statusbar-dark.webp">
  <img src="docs/images/statusbar-light.webp" alt="状态栏效果示意：常驻超级岛、iOS 27 风格的双排信号与电量数字镂空的电池胶囊；下方为三种双排信号风格、三种电池样式和超级岛常驻尺寸" width="100%">
</picture>

<p align="center"><sub>示意图，按 HyperGO 渲染代码中的实际尺寸与样式绘制，并非实机截图</sub></p>

| 分类 | 包含 |
| :-- | :-- |
| **状态栏** | 整体布局、双排状态栏、融合图标、显示的图标、图标排列、点击手势、时钟、字体与粗细、移动信号、双排信号、5G / 4G 标识、Wi-Fi、网速、电池、实时电池信息 |
| **超级岛** | 常驻显示、应用通知、第三方应用进度、小窗与手势 |
| **桌面与手势** | 手势提示线、侧滑返回、单手小屏、最近任务与负一屏、小窗 |
| **通知与控制中心** | 通知中心、气泡与弹幕通知、控制中心、锁屏手电筒 |
| **AI 与互联** | 小爱与传送门、蓝牙耳机、跨设备互联、CarWith 车载互联、背屏 |
| **应用与安装** | 安装限制、应用安装器、隐藏广告、应用商店、系统更新、浏览器与下载、主题壁纸、字体工坊 |
| **隐私与安全** | 反诈与数据上传、权限与手机管家、锁屏、截屏与剪贴板 |
| **系统** | 显示与声音、后台与性能、无线调试、通话与短信、双卡与 NFC、输入法、文件与备份、分享与搜索、系统设置、「我的设备」页 |

首页用图形显示模块状态，一眼就能看出是已激活、有功能被停用、已暂停还是未激活。常用的页面和设置可以固定到首页，开关在首页就能直接拨动；最近打开过的页面也会列在首页，刚开始使用时还会推荐几个常用页面。

### 界面风格

在「设置 > 界面风格」中切换，改动立即生效：

| 风格 | 说明 |
| :-- | :-- |
| **玻璃**（默认） | Miuix 的玻璃组件，光效铺满整页 |
| **原版** | Miuix 的原版组件，光效默认显示在状态卡片里，也可以铺满整页 |
| **Material 3** | 颜色跟随系统壁纸，不使用光效 |

玻璃和原版都可以在「折光」和「流光」两种光效之间选择，也可以在光效工坊里调整颜色、形状和速度，做出自己的光效并用代码分享。自定义的颜色只用于「已激活」，其他状态保留各自的提示色。系统关闭动画或开启省电模式时，光效保持静止。

12 月 24 日到 26 日，首页的箭头会变成圣诞树，页面下起雪，还有一只叫卡皮的水豚在卡片上滑雪、扫雪、堆雪人。可以点它，也可以拎起来扔。不想要的话，在「界面风格」里关掉「圣诞效果」。

### 检查更新

HyperGO 每天最多向 GitHub 查询一次新版本，有更新时显示在首页，可以忽略某个版本，也可以在设置中关闭检查。

点「更新」会从 GitHub Release 下载安装包，核对 SHA-256、包名、版本和签名后交给系统安装器，由你确认安装。下载中断后可以接着下载。除此之外，HyperGO 应用自身不访问网络。

## 工作原理

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/architecture-dark.webp">
  <img src="docs/images/architecture-light.webp" alt="工作原理：HyperGO 应用通过 libxposed service 写入远程配置；LSPosed 在每个作用域进程加载 HyperGoModuleEntry，由 HookRouter 分发给 76 条 HookStrategy，配合 DexKit 定位与 SafeModeFuse 熔断，作用于 system_server、系统界面和系统应用；Rust 与 Flutter 构建的系统桌面没有 DEX，由 libhypergo_native.so 原生 Hook，配置经 system_server 传入" width="100%">
</picture>

## 运行要求

| 项目 | 要求 |
| :-- | :-- |
| 系统 | HyperOS 4（其他版本可能部分功能无效或出现异常） |
| Android | 15 及以上（minSdk 35） |
| 架构 | 仅 arm64-v8a |
| 框架 | 支持现代 libxposed API（API 101 及以上）的 LSPosed |
| 界面语言 | 简体中文、English、日本語、한국어、Deutsch、Français、العربية（默认跟随系统，可在 HyperGO 的设置中切换） |

## 安装与使用

1. 从 [Releases](https://github.com/EggFine/HyperGO/releases) 下载 APK 并安装，在 LSPosed 管理器中启用 HyperGO。
2. 勾选需要的作用域（系统框架、系统界面等），也可以在模块内发起作用域申请。
3. 在模块中开启功能后，重启对应的系统组件或重启手机。

> [!TIP]
> 首次使用建议一次只开启少量功能，确认稳定后再逐步增加，出现问题时更容易定位。

Release 页面的每个版本都附有 APK 的 SHA-256 和签名证书指纹，可用于校验下载的文件。名称带 Canary 的版本是预览版，更新较快，稳定性不作保证。

想尝鲜最新代码，可以在 [Actions](https://github.com/EggFine/HyperGO/actions/workflows/build.yml) 里打开最近一次成功的构建，下载调试版 APK（需登录 GitHub，保留 7 天）。调试版与正式版签名不同，不能覆盖安装。

## 从源码构建

| 依赖 | 版本 |
| :-- | :-- |
| JDK | 17 或更高 |
| Android SDK Platform | 37 |
| NDK | 28.2.13676358 |
| CMake | 3.22.1 |

在项目根目录执行：

```shell
./gradlew assembleDebug      # 调试版
./gradlew assembleRelease    # 发布版
```

<details>
<summary><b>发布版签名（可选）</b></summary>

<br>

没有签名配置时，`assembleRelease` 会输出未签名的 APK。需要签名时，新建 `keystore/keystore.properties`（`keystore/` 已被 `.gitignore` 排除，不会提交）：

```properties
storeFile=keystore/your-release.jks
storePassword=你的密钥库密码
keyAlias=你的密钥别名
keyPassword=你的密钥密码
```

</details>

## 翻译

默认语言为英语，文本位于 `app/src/main/res/values/`，其他语言在对应的 `values-*/` 目录。每种语言各有两个文件：

- `strings.xml`：界面文本，以及模块写入系统和其他应用的文本。
- `strings_search.xml`：首页搜索用的关键词，以空格分隔，不会显示出来。

繁体中文目前在构建时直接复制简体中文。新增语言时，还需要更新 `res/xml/locales_config.xml`、`app/build.gradle.kts` 中的 `localeFilters` 和 `AppLanguage`。

## 持续集成与发版

| 工作流 | 触发方式 | 作用 |
| :-- | :-- | :-- |
| [Build](.github/workflows/build.yml) | 推送到 `main`、Pull Request、手动 | 编译调试版和发布版，上传调试版 APK |
| [Release](.github/workflows/release.yml) | 仅手动 | 用正式签名构建发布版，创建 GitHub Release，再同步到 LSPosed 模块仓库 |
| [Sync to LSPosed modules repo](.github/workflows/sync-modules-repo.yml) | Release 完成后自动调用，也可手动 | 把已发布版本的同一个 APK 发到 [Xposed-Modules-Repo/com.eggfine.hypergo](https://github.com/Xposed-Modules-Repo/com.eggfine.hypergo) |

发版步骤：

1. 修改 [`app/build.gradle.kts`](app/build.gradle.kts) 中的 `versionName` 并把 `versionCode` 加 1，提交并推送。
2. 在 Actions 页面运行 Release，或执行 `gh workflow run release.yml`。

标签由 `versionName` 自动生成，例如 `Canary 1.0.0` 对应 `v1.0.0-canary`。名称中带 Canary、Alpha、Beta 或 RC 的版本会标记为预发布。标签已存在时工作流会直接停止，不会覆盖旧版本。

发布成功后会自动把同一个 APK 同步到 LSPosed 模块仓库，标签按模块仓库的格式生成，例如 `2-Canary_1.0.0`，并以正式版发布。模块仓库里已有该版本时会跳过。同步失败时，可以在 Actions 页面单独运行 Sync to LSPosed modules repo，或执行 `gh workflow run sync-modules-repo.yml -f tag=v1.0.0-canary`。

<details>
<summary><b>Release 所需的仓库密钥</b></summary>

<br>

| 名称 | 内容 |
| :-- | :-- |
| `KEYSTORE_BASE64` | 签名密钥库文件的 Base64 编码 |
| `KEYSTORE_PASSWORD` | 密钥库密码 |
| `KEY_ALIAS` | 密钥别名 |
| `KEY_PASSWORD` | 密钥密码 |
| `MODULES_REPO_TOKEN` | 能在模块仓库创建 Release 的访问令牌（细粒度令牌授予该仓库的 Contents 读写权限） |

</details>

## 许可证

HyperGO 以 [GNU General Public License v3.0 或更高版本](LICENSE)（GPL-3.0-or-later）发布。

## 致谢

| 项目 | 用途 | 许可证 |
| :-- | :-- | :-- |
| [libxposed/api](https://github.com/libxposed/api)、[libxposed/service](https://github.com/libxposed/service) | LSPosed 现代模块 API | Apache-2.0 |
| [DexKit](https://github.com/LuckyPray/DexKit) | 混淆代码定位 | Apache-2.0 |
| [miuix](https://github.com/compose-miuix-ui/miuix) | HyperOS 风格 Compose 组件 | Apache-2.0 |
| [AndroidX / Jetpack Compose](https://github.com/androidx/androidx) | 界面与基础库 | Apache-2.0 |

## 免责声明

> [!WARNING]
> - HyperGO 会修改系统组件的行为，可能导致系统界面崩溃、功能异常甚至无法开机。使用前请做好备份，并确认自己有能力救砖。
> - 部分功能（例如核心破解、放宽安全限制、关闭云控反诈与遥测）会降低设备安全性，请自行评估后再开启。
> - 按照 GPL-3.0 第 15、16 条，本软件不提供任何担保，作者不对使用本软件造成的任何损失负责。
