import { useEffect, useRef } from "react"
import type { MouseEvent } from "react"
import { useNavigate } from "@tanstack/react-router"
import { cn } from "cn"
import { useStill } from "@/hooks/use-media"
import { formatDate, formatDay, useLanguage } from "@/i18n"
import { gsap } from "@/lib/gsap"
import type { Release } from "@/lib/releases"

/** Every version on a line, to jump to. It lies under the bar on a phone and stands beside the notes on a wide screen. */
export function Timeline({
  releases,
  current,
  onJump,
}: {
  releases: Release[]
  current: string
  onJump: (version: string) => void
}) {
  const { locale, t } = useLanguage()
  const still = useStill()
  const navigate = useNavigate()
  const view = useRef<HTMLDivElement>(null)
  const list = useRef<HTMLOListElement>(null)
  const bead = useRef<HTMLSpanElement>(null)

  // Not a Link: that marks every address on this page as the current one.
  const jump = (event: MouseEvent, version: string) => {
    if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
    event.preventDefault()
    onJump(version)
    // The router does not scroll again when the address stays the same, so the scrolling is done here.
    void navigate({
      to: ".",
      hash: version,
      hashScrollIntoView: false,
      resetScroll: false,
    })
    const heading = document.getElementById(version)!
    heading.focus({ preventScroll: true })
    heading.scrollIntoView({ behavior: still ? "auto" : "smooth" })
  }

  // The bead slides to the current version, and the line follows when it is longer than the screen.
  useEffect(() => {
    const row = view.current!
    const place = () => {
      const dot = list.current!.querySelector<HTMLElement>(
        "[aria-current] [data-dot]"
      )!
      const item = dot.offsetParent as HTMLElement
      const x = item.offsetLeft + dot.offsetLeft + dot.offsetWidth / 2
      const y = item.offsetTop + dot.offsetTop + dot.offsetHeight / 2
      bead.current!.style.transform = `translate(${x}px, ${y}px) translate(-50%, -50%)`
      return dot
    }
    const around = row.getBoundingClientRect()
    const middle = place().getBoundingClientRect()
    // By hand, because a browser ends the smooth scrolling of one element when the page begins its own.
    const scroll = gsap.to(row, {
      scrollLeft: `+=${middle.left + middle.width / 2 - around.left - around.width / 2}`,
      scrollTop: `+=${middle.top + middle.height / 2 - around.top - around.height / 2}`,
      duration: still ? 0 : 0.5,
      ease: "power2.out",
    })
    // Whoever moves the line has it.
    const stop = () => void scroll.kill()
    row.addEventListener("pointerdown", stop)
    row.addEventListener("wheel", stop, { passive: true })
    const frame = requestAnimationFrame(() => {
      bead.current!.dataset.ready = "true"
    })
    const observer = new ResizeObserver(place)
    observer.observe(list.current!)
    return () => {
      stop()
      row.removeEventListener("pointerdown", stop)
      row.removeEventListener("wheel", stop)
      cancelAnimationFrame(frame)
      observer.disconnect()
    }
  }, [current, releases, still])

  return (
    <nav
      aria-label={t.changelog.timeline}
      className="sticky top-(--bar-space) z-20 rounded-t-[inherit] bg-linear-to-b from-background from-80% to-transparent pt-2 pb-2 lg:top-(--bar-space) lg:self-start lg:bg-none lg:py-0"
    >
      <div
        ref={view}
        className="mx-auto scrollbar-none max-w-[46rem] overflow-x-auto mask-x-from-[calc(100%-var(--gutter))] px-(--gutter) py-1 lg:-mx-1 lg:max-h-[calc(100svh-var(--bar-space))] lg:overflow-x-visible lg:overflow-y-auto lg:mask-y-from-[calc(100%-2rem)] lg:mask-x-from-100% lg:px-1 lg:py-12"
      >
        <div className="relative w-max">
          <ol ref={list} className="flex lg:flex-col">
            {releases.map((release, i) => {
              const day = formatDay(release.date, locale)
              const isNewDay =
                i === 0 || day !== formatDay(releases[i - 1].date, locale)
              const isCurrent = release.version === current
              return (
                <li
                  key={release.tag}
                  className={cn(
                    "relative w-17 shrink-0 before:absolute before:bg-border last:before:hidden lg:w-auto",
                    // From this dot to the next one.
                    "before:start-1/2 before:top-[2.125rem] before:h-px before:w-full",
                    "lg:before:start-2 lg:before:top-4.5 lg:before:h-full lg:before:w-px"
                  )}
                >
                  <a
                    href={`#${release.version}`}
                    onClick={(event) => jump(event, release.version)}
                    aria-current={isCurrent ? "true" : undefined}
                    className={cn(
                      "group/dot grid min-h-15 grid-rows-[1.25rem_1.25rem_1rem] justify-items-center rounded-xl py-0.5 tabular-nums transition-colors outline-none focus-visible:ring-3 focus-visible:ring-ring/50",
                      "lg:min-h-8 lg:grid-cols-[1rem_auto] lg:grid-rows-[auto_auto] lg:content-start lg:justify-items-start lg:gap-x-3 lg:py-2 lg:pe-3 lg:coarse:min-h-11",
                      isCurrent
                        ? "font-semibold text-foreground"
                        : "text-muted-foreground hover:text-foreground"
                    )}
                  >
                    <span className="text-[0.9375rem] leading-5 lg:col-start-2 lg:row-start-1">
                      {release.version}
                    </span>
                    <span
                      data-dot
                      className="size-2 self-center justify-self-center rounded-full bg-muted-foreground transition-transform group-hover/dot:scale-140 lg:col-start-1 lg:row-start-1"
                    />
                    <time
                      dateTime={release.date}
                      className={cn(
                        "text-xs leading-4 font-normal whitespace-nowrap text-muted-foreground lg:col-start-2 lg:row-start-2",
                        !isNewDay && "sr-only"
                      )}
                    >
                      <span aria-hidden>{day}</span>
                      <span className="sr-only">
                        {formatDate(release.date, locale)}
                      </span>
                    </time>
                  </a>
                </li>
              )
            })}
          </ol>
          <span
            ref={bead}
            aria-hidden
            className="pointer-events-none absolute top-0 left-0 size-3.5 rounded-full bg-primary opacity-0 ring-4 ring-primary/20 data-ready:opacity-100 motion-safe:data-ready:transition-transform motion-safe:data-ready:duration-500 motion-safe:data-ready:ease-out"
          />
        </div>
      </div>
    </nav>
  )
}
