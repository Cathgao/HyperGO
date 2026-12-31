# 公告

HyperGO 的公告写在仓库根目录的 [`announcements.json`](../announcements.json) 里。合并到 `main` 后，手机上最多 6 小时内就会读到，不需要发新版本。

用户看到的是：首页的一张卡片，点「知道了」后不再出现；所有公告都在「关于 > 公告」里。没有弹窗，也没有通知。

## 发一条公告

在 `announcements` 里加一条，合并到 `main`：

```json
{
  "announcements": [
    {
      "id": "2027-01-05-launcher",
      "date": "2027-01-05",
      "until": "2027-01-20",
      "important": true,
      "title": { "zh": "标题", "en": "Title" },
      "text": { "zh": "正文，可以用 \n 换行。", "en": "Text." },
      "link": "https://github.com/EggFine/HyperGO/issues/1",
      "maxVersionCode": 15
    }
  ]
}
```

| 字段 | 作用 |
| :-- | :-- |
| `id` | 必填，不能重复。手机靠它记住哪些看过，改了就会当成新公告再显示一次 |
| `date` | 必填，年-月-日。写将来的日期，到那天才会显示 |
| `title`、`text` | 必填，至少有 `zh` 和 `en`，还可以加 `ja`、`ko`、`de`、`fr`、`ar`，没有的语言显示英文。只支持纯文字，首页最多显示正文的前 4 行 |
| `until` | 首页显示到哪天为止，不写就是 30 天。之后在公告页里仍能看到 |
| `important` | 写 `true` 会带「重要」标记并优先显示，模块未激活时也显示。只用于会影响使用的问题 |
| `link` | 公告页里「查看详情」打开的网页，只能是 `https://` |
| `minVersionCode`、`maxVersionCode` | 只给这个范围内的版本看，包含两端。数字是 `app/build.gradle.kts` 里的 `versionCode` |

写错的条目会被手机跳过，不影响其他公告。提交 PR 时单元测试会检查这个文件，指出是第几条、哪里有错，所以请等检查通过再合并。

想撤回一条公告，把它从文件里删掉。

## 什么时候联网

读取公告只向 GitHub 请求这个文件，不带手机或用户的信息。「设置 > 公告」可以关掉；用户没有动过这个开关时，它跟随「检查更新」。
