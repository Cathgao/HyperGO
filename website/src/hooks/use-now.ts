import { useEffect, useState } from "react"
import { LOCALES } from "@/i18n/locales"
import type { Locale } from "@/i18n/locales"

/** The time, once a minute. `null` until the page runs in the browser: the static HTML cannot know it. */
export function useNow(): Date | null {
  const [now, setNow] = useState<Date | null>(null)
  useEffect(() => {
    let timer: ReturnType<typeof setTimeout>
    const tick = () => {
      setNow(new Date())
      timer = setTimeout(tick, 60_000 - (Date.now() % 60_000) + 20)
    }
    tick()
    return () => clearTimeout(timer)
  }, [])
  return now
}

const DAYS = "一二三四五六七八九十"
function lunarDay(day: number) {
  if (day === 10) return "初十"
  if (day === 20) return "二十"
  if (day === 30) return "三十"
  return ["初", "十", "廿"][Math.floor(day / 10)] + DAYS[(day % 10) - 1]
}

/** Month and day of the Chinese calendar, written the Chinese way or as two numbers. */
function lunarDate(now: Date, locale: Locale) {
  try {
    const parts = new Intl.DateTimeFormat("zh-CN-u-ca-chinese", {
      month: "long",
      day: "numeric",
    }).formatToParts(now)
    const month = parts.find((one) => one.type === "month")?.value
    const day = parseInt(
      parts.find((one) => one.type === "day")?.value ?? "",
      10
    )
    if (!month || !day) return ""
    if (locale === "zh")
      return (
        month.replace("十一月", "冬月").replace("十二月", "腊月") +
        lunarDay(day)
      )
    const numeric = new Intl.DateTimeFormat("en-u-ca-chinese", {
      month: "numeric",
    })
      .format(now)
      .match(/\d+/)?.[0]
    return numeric ? `☾ ${numeric}/${day}` : ""
  } catch {
    // A browser without the Chinese calendar shows the rest.
    return ""
  }
}

export function clockTexts(now: Date, locale: Locale) {
  const { tag } = LOCALES[locale]
  const format = (options: Intl.DateTimeFormatOptions) =>
    new Intl.DateTimeFormat(tag, options).format(now)
  return {
    time: new Intl.DateTimeFormat("en-GB", {
      hour: "2-digit",
      minute: "2-digit",
      hourCycle: "h23",
    }).format(now),
    weekday: format({ weekday: "short" }),
    date:
      locale === "zh"
        ? `${now.getMonth() + 1}月${now.getDate()}日`
        : format({ month: "short", day: "numeric" }),
    lunar: lunarDate(now, locale),
  }
}
