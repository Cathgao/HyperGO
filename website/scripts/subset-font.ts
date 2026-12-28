// Cuts the display font down to the characters of the Chinese texts that can be headings. Body text and the other
// languages use the fonts of the system.
// Usage: bun run fonts [path of NotoSansSC-VF.ttf]      Noto Sans SC is licensed under the SIL Open Font License 1.1.
import subsetFont from "subset-font"
import app from "../src/data/app/zh.json"
import features from "../src/data/features/zh.json"
import { zh } from "../src/i18n/messages/zh"

const source = process.argv[2] ?? "C:/Windows/Fonts/NotoSansSC-VF.ttf"
const titles = features.flatMap((one) => [
  one.title,
  ...one.pages.map((page) => page.title),
])
const words = JSON.stringify([zh, app.texts, titles])
const wanted = [...new Set(words)]
  .filter((one) => one.codePointAt(0)! > 0x2e7f || "“”‘’—…《》".includes(one))
  .join("")
const font = await subsetFont(
  Buffer.from(await Bun.file(source).arrayBuffer()),
  wanted,
  {
    targetFormat: "woff2",
    variationAxes: { wght: { min: 500, max: 900 } },
  }
)
await Bun.write("src/fonts/hypergo-display.woff2", font)
console.log(
  `${[...wanted].length} characters, ${(font.length / 1024).toFixed(0)} KB`
)
