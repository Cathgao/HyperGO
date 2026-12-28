import { useEffect, useState } from "react"
import { useRouterState } from "@tanstack/react-router"
import {
  LOCALE_IDS,
  LOCALES,
  langOf,
  preferredLocale,
  withLocale,
} from "@/i18n/locales"
import type { Locale } from "@/i18n/locales"

const KEY = "hypergo-language"

/** Remembers that the visitor has decided, so that nothing is offered again. */
export function chooseLanguage(locale: Locale) {
  try {
    localStorage.setItem(KEY, locale)
  } catch {
    // Then it is offered again next time.
  }
}

/** This page in every language. A link loads the page anew, which brings the texts and the direction with it. */
export function useLanguageLinks() {
  const place = useRouterState({
    select: (state) => state.location.pathname + state.location.searchStr,
  })
  return LOCALE_IDS.map((locale) => ({
    locale,
    name: LOCALES[locale].name,
    props: {
      href: withLocale(place, locale),
      hrefLang: langOf(locale),
      lang: langOf(locale),
      dir: LOCALES[locale].dir,
      onClick: () => chooseLanguage(locale),
    },
  }))
}

/**
 * The visitor's own language when this page is in another one. It is offered and not forced: whoever follows a link to
 * a page in some language gets that page, and so do search engines.
 */
export function useLanguageOffer(current: Locale) {
  const [offer, setOffer] = useState<Locale | null>(null)
  useEffect(() => {
    let decided: string | null = null
    try {
      decided = localStorage.getItem(KEY)
    } catch {
      // As above.
    }
    // English for everyone else, as in the app.
    const wanted = preferredLocale(navigator.languages) ?? "en"
    if (decided || wanted === current) return
    const timer = setTimeout(() => setOffer(wanted), 1600)
    return () => clearTimeout(timer)
  }, [current])
  const dismiss = () => {
    chooseLanguage(current)
    setOffer(null)
  }
  return { offer, dismiss }
}
