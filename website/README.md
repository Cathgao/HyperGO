# HyperGO 官网

静态网站，用 [Bun](https://bun.sh)、React、TanStack Start / Router / Query / Store、Tailwind CSS v4、shadcn/ui、GSAP 和 Three.js 制作。

```shell
bun install
bun run dev        # http://localhost:3000
bun run build      # 静态文件输出到 dist/client
bun run typecheck
bun run lint
```

## 语言

支持的语言与模块相同，列在 `src/i18n/locales.ts`。中文在根目录，其他语言各有一个目录，例如 `/en/features`。模块新增语言时：

1. 在 `src/i18n/locales.ts` 里加一行。
2. 在 `src/i18n/messages/` 里照 `zh.ts` 加一个文件，缺了哪条，类型检查会指出来。
3. 运行 `bun run sync:features`，功能列表、开关名称和每版摘要直接取自模块自己的翻译。

网站自己的文案改动后，7 种语言要一起改。更新说明的正文只有中文，其他语言显示模块里的那句摘要。

## 部署

网站由 Cloudflare Workers 托管，地址是 `https://hypergo.eggfine.com`。`main` 上的官网改动会自动构建并上线，配置在 `wrangler.jsonc`，缓存规则在 `public/_headers`。

Cloudflare 后台的构建设置：

| 设置              | 值                                                      |
| :---------------- | :------------------------------------------------------ |
| 名称              | `hypergo-website`，与 `wrangler.jsonc` 里的 `name` 一致 |
| Git branch        | `main`                                                  |
| Root directory    | `website`                                               |
| Build command     | `bun run build`                                         |
| Deploy command    | `npx wrangler deploy`                                   |
| Build watch paths | 只包含 `website/*, docs/design/screens/*`               |

换域名时，`src/lib/address.ts`、`public/robots.txt` 和 `wrangler.jsonc` 三处一起改。

换到别的主机也可以：`dist/client` 是全部的静态文件，要放在域名根目录。主机需要做到两点：`/features` 返回 `features.html`，没有对应页面的地址返回最近一层的 `404.html`（每种语言各有一个）和 404 状态码。

## 发布新版本之后

| 命令                    | 作用                                                                                           |
| :---------------------- | :--------------------------------------------------------------------------------------------- |
| `bun run sync:releases` | 从 GitHub 取回发布记录，存进 `src/data/releases.json`                                          |
| `bun run sync:features` | 从最新标签的 `SettingCatalog.kt` 和 7 种语言的文案生成 `src/data/app/` 和 `src/data/features/` |
| `bun run fonts`         | 按页面用到的字重新裁剪标题字体，改过标题文案后运行                                             |

网页打开后也会自己向 GitHub 查询新版本。连不上时显示上面存下来的内容。

## 代码在哪里

- `src/stage/`：Three.js 场景。光照公式移植自应用的 `ui/light/LightShaders.kt`，箭头由四根可以转动的玻璃臂组成，所以能变成暂停、叉和朝下的箭头。
- `src/lib/fused-icon.ts`：融合图标的几何，与应用的 `hook/core/FusedIcon.kt` 一致。
- `src/components/site/`：状态栏、超级岛导航、单手小屏等整站共用的部分。
- `src/components/home/`：首页的各个区块。
- `src/lib/pictures.ts`：界面截图和收款码直接引用 `docs/design/screens/` 和模块里的原图，那边换了图，官网重新构建后就会更新。

标题字体是裁剪过的 Noto Sans SC，西文字体是 Mona Sans，均以 SIL Open Font License 1.1 发布。
