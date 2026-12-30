# flyme-ui

Flyme 风格的 Compose 组件，供 HyperGO 的 Flyme 专题页使用。尺寸、颜色和动画参数取自 Flyme 12.7 的系统设置，用 Kotlin 重新实现。

## 边界

- 不引用 HyperGO 的任何代码，只依赖 Compose 和 AndroidX。
- 不含 Flyme 固件里的图片、文字和声音。图标用 `FlymeIcons` 传入，文字用 `FlymeTexts` 传入，拨轮的声音用文件传入。
- 应用列表、置顶、分享、重启这类 HyperGO 自己的功能写在 `app` 的 `ui/designsystem/HyperGoFlyme.kt`，不写进这里。

## 用法

所有组件都要放在 `FlymeTheme` 里。

```kotlin
FlymeTheme(isDark = isSystemInDarkTheme(), icons = icons, texts = texts) {
    FlymeScaffold("外观", back = onBack) { padding, modifier ->
        Column(modifier.padding(padding)) {
            FlymeGroup {
                FlymeToggle("触感反馈", null, checked) { checked = it }
            }
        }
    }
}
```

## 组件

| 文件 | 内容 |
| --- | --- |
| `FlymeTheme.kt`、`FlymeTones.kt` | 主题、颜色、文字、图标和按下时的反馈 |
| `FlymeControls.kt` | 页面、卡片、分组标题、开关、单选和跳转行 |
| `FlymeParts.kt` | 标签页、底部按钮、加载提示、命令行、排序面板 |
| `FlymePanel.kt` | 面板、窗口、输入框、按钮、滑块、单选和操作列表 |
| `FlymePicker.kt` | 带搜索和字母索引的选择窗口 |
| `FlymeColor.kt` | 色块行、色轮窗口 |
| `FlymeTime.kt` | 24 小时制的时间拨轮 |
| `FlymeMenu.kt`、`FlymeToast.kt` | 标题栏菜单、提示条 |
