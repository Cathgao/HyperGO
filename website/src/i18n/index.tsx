import { createContext, Fragment, use } from "react"
import { LOCALES } from "./locales"
import type { Locale } from "./locales"
import type { Messages } from "./messages/zh"
import type appTexts from "@/data/app/zh.json"

export type App = Omit<typeof appTexts, "releases"> & {
  releases: Partial<Record<string, string>>
}
/** What a page needs to speak a language: the texts of the site, and those it shares with the app. */
export type Language = { locale: Locale; t: Messages; app: App }

const messages = import.meta.glob<Record<string, Messages>>("./messages/*.ts")
const apps = import.meta.glob<{ default: App }>("../data/app/*.json")

/** Loaded with the page and written into its HTML, so nobody downloads a language that is not theirs. */
export async function loadLanguage(locale: Locale): Promise<Language> {
  const [site, app] = await Promise.all([
    messages[`./messages/${locale}.ts`](),
    apps[`../data/app/${locale}.json`](),
  ])
  return { locale, t: site[locale], app: app.default }
}

const LanguageContext = createContext<Language | null>(null)
export const LanguageProvider = LanguageContext.Provider

export function useLanguage(): Language {
  const language = use(LanguageContext)
  if (!language) throw Error("Outside of the LanguageProvider")
  return language
}

/** For the `head` of a route, which gets the matches of its parents. The root has loaded the language. */
export const languageOf = (matches: readonly { loaderData?: unknown }[]) =>
  matches[0].loaderData as Language

/** Puts values where the text says {name}. */
export const fill = (text: string, values: Record<string, string | number>) =>
  text.replace(/\{(\w+)\}/g, (whole, name: string) =>
    name in values ? String(values[name]) : whole
  )

/** A text with line breaks. */
export function Lines({
  text,
  breakClass,
}: {
  text: string
  breakClass?: string
}) {
  return text.split("\n").map((line, i) => (
    <Fragment key={i}>
      {i > 0 && (
        <>
          {/* A space for when the break is not shown. */}
          {breakClass && " "}
          <br className={breakClass} />
        </>
      )}
      {line}
    </Fragment>
  ))
}

/** A text with one link in it, written as <a>words</a>. */
export function Linked({
  text,
  link,
}: {
  text: string
  link: (words: string) => React.ReactNode
}) {
  const [before, words = "", after = ""] = text.split(/<\/?a>/)
  return (
    <>
      {before}
      {words && link(words)}
      {after}
    </>
  )
}

export const formatDate = (date: string, locale: Locale) =>
  new Intl.DateTimeFormat(LOCALES[locale].tag, {
    year: "numeric",
    month: "long",
    day: "numeric",
    timeZone: "Asia/Shanghai",
  }).format(new Date(date))

/** Without the year, for where there is little room. */
export const formatDay = (date: string, locale: Locale) =>
  new Intl.DateTimeFormat(LOCALES[locale].tag, {
    month: "short",
    day: "numeric",
    timeZone: "Asia/Shanghai",
  }).format(new Date(date))

export function formatSize(bytes: number, locale: Locale) {
  const size = new Intl.NumberFormat(LOCALES[locale].tag, {
    minimumFractionDigits: 1,
    maximumFractionDigits: 1,
  }).format(bytes / 1024 / 1024)
  return `${size}\u00a0MB`
}
