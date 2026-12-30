// Takes the setting catalogue and the texts of the app in all of its languages, so the site lists what a release really
// has and calls everything by the same name. Writes src/data/app/*.json and src/data/features/*.json.
// Usage: bun run sync:features [git ref]      Default: the newest tag
import { LOCALE_IDS, LOCALES } from "../src/i18n/locales"

const git = (...args: string[]) => {
  const { exitCode, stdout, stderr } = Bun.spawnSync([
    "git",
    "-C",
    "..",
    ...args,
  ])
  if (exitCode) throw Error(stderr.toString())
  return stdout.toString()
}
const ref = process.argv[2] ?? git("describe", "--tags", "--abbrev=0").trim()
const KOTLIN = "app/src/main/java/com/eggfine/hypergo"
const show = (path: string) => git("show", `${ref}:${path}`)
const has = (path: string) => git("ls-tree", "--name-only", ref, path) !== ""

/** Texts of the app that the site shows as they are. */
const SHARED = {
  active: "status_active",
  paused: "status_paused",
  fusedIcon: "fused_icon",
  pill: "fused_pill",
  ring: "fused_ring",
  double: "fused_double",
  square: "fused_square",
  color: "fused_color_ring",
  minimal: "fused_minimal",
  charging: "fused_sample_charging",
  low: "fused_sample_low",
  previewState: "fused_sample",
  topStart: "zone_top_left",
  topEnd: "zone_top_right",
  bottomStart: "zone_bottom_left",
  bottomEnd: "zone_bottom_right",
  clock: "clock",
  date: "token_date",
  lunar: "token_lunar",
  notifications: "row_item_notifications",
  speed: "network_speed",
  bluetooth: "bluetooth",
  alarm: "alarm",
  timeAboveNotifications: "dual_row_preset_notifications",
  dateBelowTime: "dual_row_preset_date",
  iconsInTwoRows: "dual_row_preset_icons",
  notificationsHint: "dual_row_notifications_hint",
  alwaysIsland: "keep_hyperisland_always",
  alwaysIslandNote: "keep_hyperisland_always_summary",
  islandWidth: "always_on_width",
  islandProgress: "show_third_party_progress_and_live",
  islandProgressNote: "show_third_party_progress_and_live_summary",
  islandMedia: "unlock_floating_windows_media_island",
  islandMediaNote: "unlock_floating_windows_media_island_summary",
  tabHome: "tab_home",
  tabFeatures: "tab_features",
  dualRow: "page_dual_row",
  myDevice: "page_my_device",
  smallScreen: "small_screen",
  appearance: "appearance",
  flyme: "fly_title",
  alive: "alive_title",
  support: "support_hypergo",
  wechat: "wechat_pay",
  alipay: "alipay",
  binanceId: "binance_id",
  binanceSteps: "binance_steps",
  copyBinance: "copy_binance_id",
  binanceCopied: "binance_id_copied",
} as const

const readTexts = (xml: string) =>
  new Map(
    [...xml.matchAll(/<string name="(\w+)"[^>]*>([\s\S]*?)<\/string>/g)].map(
      ([, name, value]) => [
        name,
        value
          .replace(/^"([\s\S]*)"$/, "$1")
          .replace(/\\u([0-9a-fA-F]{4})/g, (_, code: string) =>
            String.fromCharCode(parseInt(code, 16))
          )
          .replace(/\\n/g, " ")
          .replace(/\\(['"@?])/g, "$1")
          .replace(/&lt;/g, "<")
          .replace(/&gt;/g, ">")
          .replace(/&amp;/g, "&"),
      ]
    )
  )

const catalog = show(`${KOTLIN}/ui/catalog/SettingCatalog.kt`)
const categories = show(`${KOTLIN}/ui/HomeCategory.kt`)
// The pages have a file of their own since 1.6.2.
const pageList = [
  `${KOTLIN}/ui/HyperGoSubPage.kt`,
  `${KOTLIN}/ui/HyperGoViewModel.kt`,
].find(has)
if (!pageList) throw Error(`${ref} has no list of pages`)
const model = show(pageList)
const scopes = show(`${KOTLIN}/data/RestartScope.kt`)
const texts = Object.fromEntries(
  LOCALE_IDS.map((locale) => [
    locale,
    readTexts(show(`app/src/main/res/${LOCALES[locale].res}/strings.xml`)),
  ])
)
const usual = texts.zh

// What there is, by the names of the texts. Which rows count is decided once, so that every language has the same.
const pageTitles = new Map(
  [
    ...model
      .slice(model.indexOf("enum class HyperGoSubPage"))
      .matchAll(/^ {4}([A-Z_0-9]+)\(R\.string\.(\w+)/gm),
  ].map(([, id, res]) => [id, res])
)
const scopeLabels = new Map(
  [
    ...scopes.matchAll(/^ {4}([A-Z_]+)\(\s*(?:labelRes = )?R\.string\.(\w+)/gm),
  ].map(([, id, res]) => [id, res])
)

type Row = { title: string; note?: string; group?: string }
type Page = { id: string; scopes: string[]; rows: Row[] }
const pages = new Map<string, Page>()

// Rows for a gesture or a key press are named by the trigger. Versions before 1.6.1 have none.
const triggers = new Map(
  catalog.includes("KeyTrigger.")
    ? [
        ...show(`${KOTLIN}/hook/core/KeyAction.kt`).matchAll(
          /^ {4}([A-Z_]+)\("nav_key_\w+", R\.string\.(\w+)\)/gm
        ),
      ].map(([, id, res]) => [id, res])
    : []
)
const TRIGGER_NOTES: Record<string, string> = {
  BAR_DOUBLE_TAP: "key_double_tap_summary",
  AI_DOUBLE_PRESS: "key_double_press_summary",
}

const entries = catalog.slice(
  catalog.indexOf("MutableList<SettingEntry>.statusBarEntries")
)
const blocks = [
  ...entries.matchAll(
    /^ {4}(statusBar|system|connectAudio)\(HyperGoSubPage\.([A-Z_0-9]+)([^\n]*)\{$/gm
  ),
]
blocks.forEach((block, i) => {
  const [head, kind, id, rest] = block
  const body = entries.slice(block.index + head.length, blocks[i + 1]?.index)
  const page = pages.get(id) ?? { id, scopes: [], rows: [] }
  pages.set(id, page)
  const scope = scopeLabels.get(
    rest.match(/RestartScope\.([A-Z_]+)/)?.[1] ?? ""
  )
  if (kind !== "statusBar" && scope && !page.scopes.includes(scope))
    page.scopes.push(scope)
  const group = rest.match(/R\.string\.(\w+)/)?.[1]
  for (const [, title] of body.matchAll(
    /\b(?:switch|entry|choice|text|weight)\(\s*R\.string\.(\w+)/g
  )) {
    const words = usual.get(title)
    if (!words || words.includes("%")) continue
    if (
      page.rows.some(
        (one) => usual.get(one.title) === words && one.group === group
      )
    )
      continue
    const note = [`${title}_summary`, `${title}_hint`].find(
      (one) => usual.has(one) && !usual.get(one)!.includes("%")
    )
    page.rows.push({ title, note, group })
  }
  for (const [, trigger] of body.matchAll(/\bKeyTrigger\.([A-Z_]+)/g)) {
    const title = triggers.get(trigger)
    if (!title) throw Error(`no name for ${trigger}`)
    page.rows.push({
      title,
      note: TRIGGER_NOTES[trigger],
      group: trigger.startsWith("AI_") ? undefined : "key_section",
    })
  }
})

/** Pages that are opened from another one, and so are in no category of the app. They follow the one they are in. */
const INSIDE: Record<string, string[]> = { NOTIF_CONTROL_CENTER: ["CC_LAYOUT"] }
/** Pages about HyperGO itself. The site does not list them. */
const OWN = ["SCOPE_HOT_RELOAD", "ADVANCED_TOOLS"]

const structure = [
  ...categories.matchAll(
    /^ {4}([A-Z_]+)\(\s*HyperGoSubPage\.([A-Z_]+),\s*R\.string\.(\w+)([\s\S]*?)(?=^ {4}[A-Z_]+\(|^ {4}\);|;\n)/gm
  ),
].map(([, id, page, summary, rest]) => {
  const inner = [...rest.matchAll(/HyperGoSubPage\.([A-Z_0-9]+)/g)].map(
    ([, one]) => one
  )
  return {
    id: id.toLowerCase().replaceAll("_", "-"),
    page,
    summary,
    pages: (inner.length ? inner : [page]).flatMap((one) => [
      one,
      ...(INSIDE[one] ?? []).filter((id) => pages.has(id)),
    ]),
  }
})
const listed = new Set([...structure.flatMap((one) => one.pages), ...OWN])
const lost = [...pages.keys()].filter((id) => !listed.has(id))
if (lost.length)
  throw Error(`in no category, add them to INSIDE or OWN: ${lost.join(", ")}`)
const releases = [...usual.keys()].filter((name) =>
  /^release_\d+_\d+_\d+$/.test(name)
)

for (const locale of LOCALE_IDS) {
  const text = (name: string) => {
    const found = texts[locale].get(name)
    if (found === undefined) throw Error(`${locale} has no text for ${name}`)
    return found
  }
  const optional = (key: string, name?: string) =>
    name ? { [key]: text(name).trim() } : {}
  const full = structure.map((one) => ({
    id: one.id,
    title: text(pageTitles.get(one.page)!),
    summary: text(one.summary),
    pages: one.pages.map((id) => {
      const page = pages.get(id) ?? { id, scopes: [], rows: [] }
      return {
        id,
        title: text(pageTitles.get(id)!),
        scopes: page.scopes.map(text),
        settings: page.rows.map((row) => ({
          title: text(row.title).trim(),
          ...optional("note", row.note),
          ...optional("group", row.group),
        })),
      }
    }),
  }))
  const app = {
    ref,
    settings: full
      .flatMap((one) => one.pages)
      .reduce((sum, page) => sum + page.settings.length, 0),
    pages: full.flatMap((one) => one.pages).length,
    separator: text("list_separator"),
    categories: full.map(({ id, title, summary }) => ({ id, title, summary })),
    texts: Object.fromEntries(
      Object.entries(SHARED).map(([key, name]) => [key, text(name).trim()])
    ),
    releases: Object.fromEntries(
      releases.map((name) => [
        name.slice(8).replaceAll("_", "."),
        text(name).trim(),
      ])
    ),
  }
  await Bun.write(
    `src/data/app/${locale}.json`,
    JSON.stringify(app, null, 1) + "\n"
  )
  await Bun.write(
    `src/data/features/${locale}.json`,
    JSON.stringify(full, null, 1) + "\n"
  )
  if (locale === "zh")
    console.log(
      `${ref}: ${full.length} categories, ${app.pages} pages, ${app.settings} settings`
    )
}
console.log(LOCALE_IDS.join(", "))

// In the style of the rest, so that only real changes show up in the next commit.
Bun.spawnSync([
  "bunx",
  "prettier",
  "--write",
  "src/data/app",
  "src/data/features",
])
