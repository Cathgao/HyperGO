import { fill, formatDate, formatSize, useLanguage } from "@/i18n"
import type { Release } from "@/lib/releases"

/** When a version came out and how large it is. */
export function Released({ release }: { release: Release }) {
  const { locale, t } = useLanguage()
  const date = formatDate(release.date, locale)
  return release.apk
    ? fill(t.released, { date, size: formatSize(release.apk.size, locale) })
    : fill(t.releasedOnly, { date })
}
