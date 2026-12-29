import { useRef, useState } from "react"
import { ChevronLeftIcon, ChevronRightIcon } from "lucide-react"
import { Button } from "@/components/ui/button"
import { fill, Lines, useLanguage } from "@/i18n"
import { screenshot } from "@/lib/pictures"

/** Real screenshots of the app, in the colours the page has. */
export function Screens() {
  const { locale, t, app } = useLanguage()
  const track = useRef<HTMLUListElement>(null)
  const [ends, setEnds] = useState({ start: true, end: false })
  // As in the README
  const shots = [
    ["home", app.texts.tabHome],
    ["features", app.texts.tabFeatures],
    ["fused", app.texts.fusedIcon],
    ["dual", app.texts.dualRow],
    ["topic", app.texts.flyme],
    ["age", t.screens.ages],
    ["try", t.screens.ages],
    ["alive", app.texts.alive],
    ["device", app.texts.myDevice],
    ["small", app.texts.smallScreen],
    ["look", app.texts.appearance],
  ] as const

  // Where text runs from right to left, the position counts down from 0.
  const update = () => {
    const element = track.current!
    const position = Math.abs(element.scrollLeft)
    setEnds({
      start: position < 8,
      end: position > element.scrollWidth - element.clientWidth - 8,
    })
  }
  const go = (direction: number) => {
    const element = track.current!
    const step = element.firstElementChild!.getBoundingClientRect().width + 24
    const forward = getComputedStyle(element).direction === "rtl" ? -1 : 1
    element.scrollBy({
      left:
        direction *
        forward *
        step *
        Math.max(1, Math.floor(element.clientWidth / step) - 1),
      behavior: "smooth",
    })
  }

  return (
    <section
      aria-labelledby="screens-title"
      className="py-[clamp(5rem,12vw,10rem)]"
    >
      <div className="wrap flex flex-wrap items-end justify-between gap-6 pb-8 sm:pb-12">
        <div className="flex flex-col gap-3 sm:gap-4">
          <h2 id="screens-title" className="display-type text-title">
            {t.screens.title}
          </h2>
          <p className="max-w-[44rem] text-lead text-muted-foreground">
            <Lines text={t.screens.lead} breakClass="max-sm:hidden" />
          </p>
        </div>
        <div className="hidden gap-2 sm:flex">
          <Button
            variant="secondary"
            size="icon-lg"
            aria-label={t.screens.previous}
            onClick={() => go(-1)}
            disabled={ends.start}
            className="size-12"
          >
            <ChevronLeftIcon className="size-5 rtl:rotate-180" />
          </Button>
          <Button
            variant="secondary"
            size="icon-lg"
            aria-label={t.screens.next}
            onClick={() => go(1)}
            disabled={ends.end}
            className="size-12"
          >
            <ChevronRightIcon className="size-5 rtl:rotate-180" />
          </Button>
        </div>
      </div>
      <ul
        ref={track}
        onScroll={update}
        tabIndex={0}
        aria-label={t.screens.label}
        className="scrollbar-none flex snap-x snap-mandatory scroll-px-(--edge) gap-5 overflow-x-auto px-(--edge) pb-4 [--edge:max(var(--gutter),calc((100vw-80rem)/2))] sm:gap-6"
      >
        {shots.map(([file, title]) => (
          <li
            key={file}
            className="flex w-[min(68vw,17.5rem)] shrink-0 snap-start flex-col gap-5"
          >
            <div className="aspect-[720/1616] overflow-hidden rounded-[2.25rem] bg-card ring-1 ring-foreground/12 squircle">
              {(["light", "dark"] as const).map((look) => (
                <img
                  key={look}
                  src={screenshot(file, look, locale)}
                  alt={fill(t.screens.alt, { page: title })}
                  width={720}
                  height={1616}
                  loading="lazy"
                  decoding="async"
                  className={`only-${look} size-full object-cover`}
                />
              ))}
            </div>
            <div className="flex flex-col gap-1 px-1">
              <h3 className="text-lg font-bold">{title}</h3>
              <p className="text-sm leading-6 text-muted-foreground">
                {t.screens[file]}
              </p>
            </div>
          </li>
        ))}
      </ul>
    </section>
  )
}
