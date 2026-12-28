import type { Locale } from "@/i18n/locales"

export type Setting = { title: string; note?: string; group?: string }
export type FeaturePage = {
  id: string
  title: string
  note?: string
  scopes: string[]
  settings: Setting[]
}
export type Category = {
  id: string
  title: string
  summary: string
  pages: FeaturePage[]
}

const files = import.meta.glob<{ default: Category[] }>(
  "../data/features/*.json"
)
export const loadFeatures = async (locale: Locale) =>
  (await files[`../data/features/${locale}.json`]()).default

/** "v1.6.0-canary" is called "Canary 1.6.0". */
export const releaseName = (ref: string) =>
  ref.replace(
    /^v([\d.]+)-(\w)(\w*)$/,
    (_, version: string, first: string, rest: string) =>
      `${first.toUpperCase()}${rest} ${version}`
  )

/** Without accents and Arabic hamzas, which are often left out when typing, as in the search of the app. */
export const fold = (text: string) =>
  text
    .normalize("NFKD")
    .replace(/\p{Mn}+/gu, "")
    .normalize("NFC")
    .toLowerCase()

/** Settings that contain every word, wherever it is: in the title, the note or the name of the page. */
export function searchFeatures(
  all: Category[],
  query: string,
  category?: string
): Category[] {
  const words = fold(query).split(/\s+/).filter(Boolean)
  return all
    .filter((one) => !category || one.id === category)
    .map((one) => ({
      ...one,
      pages: one.pages
        .map((page) => {
          if (!words.length) return page
          const place = fold(`${page.title} ${page.note ?? ""}`)
          const settings = page.settings.filter((setting) => {
            const text = fold(
              `${setting.title} ${setting.note ?? ""} ${setting.group ?? ""}`
            )
            return (
              words.every(
                (word) => text.includes(word) || place.includes(word)
              ) && words.some((word) => text.includes(word))
            )
          })
          if (settings.length) return { ...page, settings }
          return words.every((word) => place.includes(word)) ? page : null
        })
        .filter((page) => page !== null),
    }))
    .filter((one) => one.pages.length > 0)
}
