import { useCallback, useEffect, useMemo, useRef, useState } from "react"
import { createFileRoute, Link } from "@tanstack/react-router"
import { cn } from "cn"
import { ArrowDownToLineIcon, ChevronDownIcon } from "lucide-react"
import { LightRegion } from "@/components/site/light"
import { buttonVariants } from "@/components/ui/button"
import { useReleases } from "@/hooks/use-releases"
import { notesToHtml } from "@/lib/markdown"
import type { Release } from "@/lib/releases"
import { formatDate, languageOf, useLanguage } from "@/i18n"
import { LINKS, pageHead } from "@/lib/site"
import type { Pose } from "@/stage/regions"

export const Route = createFileRoute("/changelog")({
  head: ({ matches }) => {
    const { locale, t } = languageOf(matches)
    return pageHead(locale, t.changelog.title, t.meta.changelog, "/changelog")
  },
  component: Changelog,
})

/** The version number in glass turns into the one that is being read. */
function Changelog() {
  const { data: releases } = useReleases()
  const { t } = useLanguage()
  const [current, setCurrent] = useState(releases[0].version)
  const list = useRef<HTMLOListElement>(null)

  useEffect(() => {
    const items = [...list.current!.children] as HTMLElement[]
    const read = () => {
      const line = innerHeight * 0.42
      const item =
        items.findLast((one) => one.getBoundingClientRect().top < line) ??
        items[0]
      setCurrent(item.dataset.version!)
    }
    read()
    addEventListener("scroll", read, { passive: true })
    return () => removeEventListener("scroll", read)
  }, [releases])

  const pose = useCallback(
    (width: number, height: number): Pose => ({
      mark: "go",
      x: 0.5,
      y: width > height * 1.2 ? 0.56 : 0.5,
      unit: Math.min(width * 0.86, height * 1.25),
      roll: 0,
      show: 0,
      fade: [0.72, 1],
      quiet: [-3, -2, 0.3, 0.8],
      version: current,
    }),
    [current]
  )

  return (
    <div className="lg:grid lg:grid-cols-[minmax(0,5fr)_minmax(0,6fr)]">
      <h1 className="sr-only">{t.changelog.title}</h1>
      <LightRegion
        pose={pose}
        aria-hidden
        className="h-[46svh] min-h-64 lg:sticky lg:top-0 lg:h-svh"
      />
      <div className="relative z-10 min-h-svh rounded-t-[2rem] bg-background shadow-[0_0_0_1px_var(--border)] squircle lg:rounded-s-[3rem] lg:rounded-t-none">
        <ol
          ref={list}
          className="mx-auto flex max-w-[46rem] flex-col px-(--gutter) pt-10 pb-24 lg:pt-[calc(var(--bar-space)+3rem)]"
        >
          {releases.map((release, i) => (
            <ReleaseItem
              key={release.tag}
              release={release}
              isLatest={i === 0}
            />
          ))}
        </ol>
      </div>
    </div>
  )
}

function ReleaseItem({
  release,
  isLatest,
}: {
  release: Release
  isLatest: boolean
}) {
  const { locale, t, app } = useLanguage()
  // The notes are written in Chinese. Other languages have the summary the app shows, and the notes below it.
  const summary = locale === "zh" ? undefined : app.releases[release.version]
  const [intro, more] = useMemo(() => {
    const [first, ...rest] = release.notes.split(/\n{2,}/)
    return summary
      ? ["", notesToHtml(release.notes)]
      : [notesToHtml(first), notesToHtml(rest.join("\n\n"))]
  }, [release.notes, summary])
  const chinese = locale === "zh" ? {} : { lang: "zh-CN", dir: "ltr" }
  return (
    <li
      data-version={release.version}
      className="flex flex-col gap-4 border-b py-12 first:pt-0 last:border-b-0"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1">
        <h2 className="text-[clamp(1.625rem,1.3rem+1.4vw,2.25rem)] leading-tight font-bold">
          {release.name}
        </h2>
        <time dateTime={release.date} className="text-sm text-muted-foreground">
          {formatDate(release.date, locale)}
        </time>
      </div>
      {summary ? (
        <p className="leading-7">{summary}</p>
      ) : (
        <div
          {...chinese}
          className="prose-notes text-base!"
          dangerouslySetInnerHTML={{ __html: intro }}
        />
      )}
      {more && (
        <details
          open={isLatest && locale === "zh"}
          className="group/notes notes"
        >
          <summary className="inline-flex min-h-11 cursor-pointer list-none items-center gap-1.5 rounded-full text-sm font-semibold text-primary [&::-webkit-details-marker]:hidden">
            <span className="group-open/notes:hidden">{t.changelog.more}</span>
            <span className="hidden group-open/notes:inline">
              {t.changelog.less}
            </span>
            <ChevronDownIcon className="size-4 transition-transform group-open/notes:rotate-180" />
          </summary>
          {t.changelog.onlyChinese && (
            <p className="pt-1 pb-3 text-sm text-muted-foreground">
              {t.changelog.onlyChinese}
            </p>
          )}
          <div
            {...chinese}
            className="prose-notes pt-2"
            dangerouslySetInnerHTML={{ __html: more }}
          />
        </details>
      )}
      <div className="flex flex-wrap gap-2.5">
        {isLatest ? (
          <Link
            to="/download"
            className={cn(buttonVariants({ size: "lg" }), "coarse:min-h-11")}
          >
            <ArrowDownToLineIcon data-icon="inline-start" />
            {t.changelog.download}
          </Link>
        ) : (
          release.apk && (
            <a
              href={release.apk.url}
              className={cn(
                buttonVariants({ size: "lg", variant: "outline" }),
                "coarse:min-h-11"
              )}
            >
              <ArrowDownToLineIcon data-icon="inline-start" />
              {t.changelog.downloadThis}
            </a>
          )
        )}
        <a
          href={release.url || LINKS.releases}
          className={cn(
            buttonVariants({ size: "lg", variant: "ghost" }),
            "coarse:min-h-11"
          )}
        >
          {t.changelog.github}
        </a>
      </div>
    </li>
  )
}
