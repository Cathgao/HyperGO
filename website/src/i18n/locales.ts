/** The languages of the module, see AppLanguage.kt. Chinese is at the root of the site, the others in a folder each. */
export const LOCALES = {
  zh: {
    tag: "zh-CN",
    name: "简体中文",
    dir: "ltr",
    og: "zh_CN",
    res: "values-zh-rCN",
    offer: "切换到简体中文",
  },
  en: {
    tag: "en",
    name: "English",
    dir: "ltr",
    og: "en_US",
    res: "values",
    offer: "Read this in English",
  },
  ja: {
    tag: "ja",
    name: "日本語",
    dir: "ltr",
    og: "ja_JP",
    res: "values-ja",
    offer: "日本語で読む",
  },
  ko: {
    tag: "ko",
    name: "한국어",
    dir: "ltr",
    og: "ko_KR",
    res: "values-ko",
    offer: "한국어로 보기",
  },
  de: {
    tag: "de",
    name: "Deutsch",
    dir: "ltr",
    og: "de_DE",
    res: "values-de",
    offer: "Auf Deutsch lesen",
  },
  fr: {
    tag: "fr",
    name: "Français",
    dir: "ltr",
    og: "fr_FR",
    res: "values-fr",
    offer: "Lire en français",
  },
  // Western digits, as in the version numbers around them.
  ar: {
    tag: "ar-u-nu-latn",
    name: "العربية",
    dir: "rtl",
    og: "ar_AR",
    res: "values-ar",
    offer: "القراءة بالعربية",
  },
} as const

export type Locale = keyof typeof LOCALES
export const LOCALE_IDS = Object.keys(LOCALES) as Locale[]
export const DEFAULT_LOCALE: Locale = "zh"

/** For the `lang` attribute and `hreflang`: without the wish for certain digits. */
export const langOf = (locale: Locale) => LOCALES[locale].tag.split("-u-")[0]

const isLocale = (text: string | undefined): text is Locale =>
  !!text && text !== DEFAULT_LOCALE && text in LOCALES

/** "/en/features" is English, "/features" Chinese. */
export function localeOf(path: string): Locale {
  const first = path.split(/[/?#]/)[1]
  return isLocale(first) ? first : DEFAULT_LOCALE
}

/** The path as the routes know it. */
export function withoutLocale(path: string): string {
  const locale = localeOf(path)
  return locale === DEFAULT_LOCALE ? path : path.slice(locale.length + 1) || "/"
}

export function withLocale(path: string, locale: Locale): string {
  const bare = withoutLocale(path)
  return locale === DEFAULT_LOCALE
    ? bare
    : `/${locale}${bare === "/" ? "" : bare}`
}

/** The language of the visitor that this site has, in the order of their wishes. */
export function preferredLocale(languages: readonly string[]): Locale | null {
  for (const language of languages) {
    const id = language.toLowerCase().split("-")[0]
    if (id in LOCALES) return id as Locale
  }
  return null
}
