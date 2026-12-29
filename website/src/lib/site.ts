import { langOf, LOCALE_IDS, LOCALES, withLocale } from "@/i18n/locales"
import type { Locale } from "@/i18n/locales"
import type { Messages } from "@/i18n/messages/zh"
import { SITE_URL } from "@/lib/address"
import { REPO_URL } from "@/lib/releases"

export const NAV = [
  { to: "/", name: "home" },
  { to: "/features", name: "features" },
  { to: "/changelog", name: "changelog" },
  { to: "/help", name: "help" },
] as const satisfies readonly { to: string; name: keyof Messages["nav"] }[]

export const LINKS = {
  repo: REPO_URL,
  releases: `${REPO_URL}/releases`,
  issues: `${REPO_URL}/issues/new/choose`,
  license: `${REPO_URL}/blob/main/LICENSE`,
  /** Pictures and sounds that the app downloads when they are wanted. */
  extras: "https://github.com/EggFine/HyperGO-Extras",
  modules: "https://modules.lsposed.org/module/com.eggfine.hypergo/",
} as const

/** Title, description and the addresses of the same page in the other languages. */
export function pageHead(
  locale: Locale,
  title: string,
  description: string,
  path: string
) {
  const full = path === "/" ? title : `${title} - HyperGO`
  const address = (one: Locale) => SITE_URL + withLocale(path, one)
  return {
    meta: [
      { title: full },
      { name: "description", content: description },
      { property: "og:title", content: full },
      { property: "og:description", content: description },
      { property: "og:url", content: address(locale) },
      { property: "og:locale", content: LOCALES[locale].og },
    ],
    links: [
      { rel: "canonical", href: address(locale) },
      ...LOCALE_IDS.map((one) => ({
        rel: "alternate",
        hrefLang: langOf(one),
        href: address(one),
      })),
      // For everyone whose language is not here
      { rel: "alternate", hrefLang: "x-default", href: address("en") },
    ],
  }
}
