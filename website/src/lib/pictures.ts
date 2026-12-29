import type { Locale } from "@/i18n/locales"
import alipay from "../../../app/src/main/res/drawable-nodpi/qr_sponsor_alipay.jpg?url"
import wechat from "../../../app/src/main/res/drawable-nodpi/qr_sponsor_wechat.webp?url"

// Taken from where the README and the app have them, so the site always shows the same.
const screens = import.meta.glob<string>(
  "../../../docs/design/screens/*.webp",
  { eager: true, query: "?url", import: "default" }
)

/** A screenshot of the app. There are Chinese and English ones, and a few pictures without words or themes. */
export function screenshot(
  name: string,
  look: "light" | "dark",
  locale: Locale
) {
  const file = (end: string) =>
    screens[`../../../docs/design/screens/${name}${end}.webp`] as
      string | undefined
  const found = file(`${locale === "zh" ? "" : "-en"}-${look}`) ?? file("")
  if (!found) throw Error(`No screenshot ${name} for ${locale}, ${look}`)
  return found
}

/** The payment codes of the app's sponsor sheet. */
export const PAYMENT_CODES = {
  wechat: {
    url: wechat,
    file: "HyperGO-WeChat-Pay.webp",
    width: 752,
    height: 1024,
  },
  alipay: { url: alipay, file: "HyperGO-Alipay.jpg", width: 682, height: 1024 },
} as const

/** BINANCE_ID in ui/screens/AboutScreen.kt */
export const BINANCE_ID = "541486885"
