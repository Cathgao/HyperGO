import { useLayoutEffect, useRef, useState } from "react"
import { flushSync } from "react-dom"
import { cn } from "cn"
import { Flip } from "gsap/Flip"
import { AlarmClockIcon, BluetoothIcon } from "lucide-react"
import { FusedIcon } from "@/components/device/fused-icon"
import { Button } from "@/components/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import { clockTexts, useNow } from "@/hooks/use-now"
import { gsap, MOTION } from "@/lib/gsap"
import { fill, useLanguage } from "@/i18n"
import type { App } from "@/i18n"
import { useSetting } from "@/lib/store"

gsap.registerPlugin(Flip)

type Zone = "topStart" | "topEnd" | "bottomStart" | "bottomEnd"
type Item =
  | "clock"
  | "date"
  | "lunar"
  | "notifications"
  | "speed"
  | "bluetooth"
  | "alarm"
  | "hardware"
type Layout = Record<Zone, Item[]>

const ZONE_NAMES = ["topStart", "topEnd", "bottomStart", "bottomEnd"] as const
const itemName = (item: Item, texts: App["texts"]) =>
  item === "hardware" ? "25.0℃ 4.5W" : texts[item]
// The presets of the app
const LAYOUTS: Record<
  "timeAboveNotifications" | "dateBelowTime" | "iconsInTwoRows",
  Layout
> = {
  timeAboveNotifications: {
    topStart: ["clock"],
    topEnd: ["speed", "bluetooth", "alarm"],
    bottomStart: ["notifications"],
    bottomEnd: ["hardware"],
  },
  dateBelowTime: {
    topStart: ["clock", "notifications"],
    topEnd: ["bluetooth", "alarm"],
    bottomStart: ["date", "lunar"],
    bottomEnd: ["speed"],
  },
  iconsInTwoRows: {
    topStart: ["clock", "notifications"],
    topEnd: ["speed"],
    bottomStart: ["lunar"],
    bottomEnd: ["hardware", "alarm", "bluetooth"],
  },
}
const isStart = (zone: Zone) => zone.endsWith("Start")

export function DualRow() {
  const [layout, setLayout] = useState<Layout>(LAYOUTS.timeAboveNotifications)
  const [over, setOver] = useState<Zone | null>(null)
  const [message, setMessage] = useState("")
  const board = useRef<HTMLDivElement>(null)
  const { t, app } = useLanguage()

  /** Changes the layout and lets everything glide to its new place. */
  const arrange = (next: Layout) => {
    const moves = matchMedia(MOTION).matches
    const parts = () => board.current!.querySelectorAll("[data-flip-id]")
    const state = moves ? Flip.getState(parts()) : null
    // From here on it is where the layout puts it, not where it was dropped.
    gsap.set(parts(), { clearProps: "transform" })
    flushSync(() => setLayout(next))
    if (state)
      Flip.from(state, {
        targets: parts(),
        duration: 0.5,
        ease: "power3.out",
        scale: false,
        clearProps: "transform",
      })
  }

  const move = (item: Item, zone: Zone, index = 99) => {
    if (item === "notifications" && !isStart(zone)) {
      setMessage(app.texts.notificationsHint)
      return arrange(layout)
    }
    const next = Object.fromEntries(
      ZONE_NAMES.map((one) => [
        one,
        layout[one].filter((other) => other !== item),
      ])
    ) as Layout
    next[zone].splice(index, 0, item)
    setMessage(
      fill(t.dual.moved, {
        item: itemName(item, app.texts),
        zone: app.texts[zone],
      })
    )
    arrange(next)
  }

  return (
    <section
      aria-labelledby="dual-title"
      className="wrap py-[clamp(5rem,12vw,10rem)]"
    >
      <div ref={board} className="flex flex-col gap-8 sm:gap-12">
        <div className="flex flex-col gap-3 sm:gap-4">
          <h2 id="dual-title" className="display-type text-title">
            {t.dual.title}
          </h2>
          <p className="max-w-[36rem] text-lead text-muted-foreground">
            {t.dual.lead}
          </p>
        </div>

        <PhoneTop layout={layout} />

        {/* Left is left on every phone, whatever the direction of the text. */}
        <div dir="ltr" className="grid grid-cols-2 gap-2.5 sm:gap-4">
          {ZONE_NAMES.map((zone) => (
            <div
              key={zone}
              data-zone={zone}
              className={cn(
                "flex min-h-34 flex-col gap-3 rounded-3xl bg-card p-3.5 ring-1 ring-border transition-shadow duration-200 squircle sm:min-h-40 sm:p-5",
                over === zone && "ring-2 ring-system"
              )}
            >
              <span className="text-sm text-muted-foreground">
                {app.texts[zone]}
              </span>
              <ul
                aria-label={app.texts[zone]}
                className="flex flex-wrap content-start gap-2"
              >
                {layout[zone].map((item) => (
                  <Chip
                    key={item}
                    item={item}
                    zone={zone}
                    onHover={setOver}
                    onMove={move}
                  />
                ))}
              </ul>
            </div>
          ))}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {(Object.keys(LAYOUTS) as (keyof typeof LAYOUTS)[]).map((name) => (
            <Button
              key={name}
              variant="outline"
              size="lg"
              className="coarse:min-h-11"
              onClick={() => {
                setMessage(fill(t.dual.changed, { name: app.texts[name] }))
                arrange(LAYOUTS[name])
              }}
            >
              {app.texts[name]}
            </Button>
          ))}
          <p
            aria-live="polite"
            className="min-h-6 basis-full text-sm text-muted-foreground sm:ms-auto sm:basis-auto"
          >
            {message}
          </p>
        </div>
      </div>
    </section>
  )
}

type ChipProps = {
  item: Item
  zone: Zone
  onHover: (zone: Zone | null) => void
  onMove: (item: Item, zone: Zone, index?: number) => void
}

/** Dragged with the mouse or a finger; a tap or the keyboard opens a menu with the same choices. */
function Chip({ item, zone, onHover, onMove }: ChipProps) {
  const [open, setOpen] = useState(false)
  const drag = useRef<{ x: number; y: number; moved: boolean } | null>(null)
  const skipClick = useRef(false)
  const { t, app } = useLanguage()
  const name = itemName(item, app.texts)

  /** Below the chip that is being dragged, which still belongs to the zone it came from. */
  const zoneAt = (event: React.PointerEvent<HTMLElement>) =>
    document
      .elementsFromPoint(event.clientX, event.clientY)
      .filter((one) => !event.currentTarget.contains(one))
      .map((one) => one.closest<HTMLElement>("[data-zone]"))
      .find(Boolean) ?? null

  const end = (event: React.PointerEvent<HTMLElement>, isDrop: boolean) => {
    const start = drag.current
    drag.current = null
    onHover(null)
    if (!start?.moved) return
    skipClick.current = true
    setTimeout(() => (skipClick.current = false), 0)
    const element = event.currentTarget
    const target = isDrop ? zoneAt(event) : null
    if (!target) {
      gsap.to(element, {
        x: 0,
        y: 0,
        scale: 1,
        duration: 0.4,
        clearProps: "transform,zIndex",
      })
      return
    }
    const index = [...target.querySelectorAll<HTMLElement>("[data-chip]")]
      .filter((one) => one !== element)
      .filter((one) => {
        const box = one.getBoundingClientRect()
        return (
          event.clientY > box.bottom ||
          (event.clientY > box.top && event.clientX > box.left + box.width / 2)
        )
      }).length
    onMove(item, target.dataset.zone as Zone, index)
    gsap.set(element, { clearProps: "zIndex,scale" })
  }

  return (
    <li>
      <DropdownMenu
        open={open}
        onOpenChange={(next) =>
          !(next && (skipClick.current || drag.current?.moved)) && setOpen(next)
        }
      >
        <DropdownMenuTrigger
          data-chip
          data-flip-id={`chip-${item}`}
          aria-label={fill(t.dual.chip, { item: name, zone: app.texts[zone] })}
          className="relative flex min-h-10 cursor-grab touch-none items-center rounded-xl bg-muted px-3 text-sm font-medium ring-1 ring-border select-none hover:bg-accent active:cursor-grabbing coarse:min-h-11"
          onPointerDown={(event) => {
            if (event.button !== 0) return
            drag.current = { x: event.clientX, y: event.clientY, moved: false }
            event.currentTarget.setPointerCapture(event.pointerId)
          }}
          onPointerMove={(event) => {
            const start = drag.current
            if (!start) return
            const x = event.clientX - start.x
            const y = event.clientY - start.y
            if (!start.moved && Math.hypot(x, y) < 6) return
            if (!start.moved) {
              start.moved = true
              setOpen(false)
            }
            gsap.set(event.currentTarget, { x, y, scale: 1.08, zIndex: 30 })
            onHover((zoneAt(event)?.dataset.zone as Zone | undefined) ?? null)
          }}
          onPointerUp={(event) => end(event, true)}
          onPointerCancel={(event) => end(event, false)}
          onClickCapture={(event) => {
            if (!skipClick.current) return
            event.preventDefault()
            event.stopPropagation()
          }}
        >
          {name}
        </DropdownMenuTrigger>
        <DropdownMenuContent className="w-44">
          <DropdownMenuGroup>
            <DropdownMenuLabel>
              {fill(t.dual.moveTo, { item: name })}
            </DropdownMenuLabel>
            {ZONE_NAMES.map((one) => (
              <DropdownMenuItem
                key={one}
                disabled={
                  one === zone || (item === "notifications" && !isStart(one))
                }
                onClick={() => onMove(item, one)}
              >
                {app.texts[one]}
              </DropdownMenuItem>
            ))}
          </DropdownMenuGroup>
        </DropdownMenuContent>
      </DropdownMenu>
    </li>
  )
}

/** The upper edge of a phone. Sizes are parts of its width, so it is the same bar on every screen. */
function PhoneTop({ layout }: { layout: Layout }) {
  const preset = useSetting("fused")
  const now = useNow()
  const { locale, t } = useLanguage()
  const bar = useRef<HTMLDivElement>(null)
  const [fit, setFit] = useState(1)

  // Shrinks until both ends keep clear of the camera, as the app does. Everything is relative, so it holds for any width.
  useLayoutEffect(() => {
    const element = bar.current!
    const measure = () => {
      element.style.setProperty("--fit", "1")
      const room = element.clientWidth * 0.455
      const widest = Math.max(
        ...[...element.children].map((one) => one.getBoundingClientRect().width)
      )
      setFit(Math.min(1, room / widest))
      element.style.removeProperty("--fit")
    }
    measure()
    void document.fonts.ready.then(() => element.isConnected && measure())
  }, [layout, preset, now])
  const texts = clockTexts(now ?? new Date(2026, 11, 24, 10, 24), locale)

  const show = (item: Item) => {
    switch (item) {
      case "clock":
        return <span className="text-[1.34em] font-bold">{texts.time}</span>
      case "date":
        return `${texts.date} ${texts.weekday}`
      case "lunar":
        return texts.lunar || texts.weekday
      case "notifications":
        return (
          <span className="flex gap-[0.25em]">
            {["#34c759", "#3482ff", "#ff9500"].map((color) => (
              <span
                key={color}
                className="size-[1.15em] rounded-[0.32em]"
                style={{ background: color }}
              />
            ))}
          </span>
        )
      case "speed":
        return "1.2 MB/s"
      case "bluetooth":
        return <BluetoothIcon className="size-[1.1em]" strokeWidth={2.6} />
      case "alarm":
        return <AlarmClockIcon className="size-[1.1em]" strokeWidth={2.6} />
      case "hardware":
        return "25.0℃ 4.5W"
    }
  }
  const row = (zone: Zone) => (
    <div
      className={cn(
        "flex h-[1.5em] items-center gap-[0.55em]",
        !isStart(zone) && "justify-end"
      )}
    >
      {layout[zone].map((item) => (
        <span
          key={item}
          data-flip-id={`bar-${item}`}
          className="whitespace-nowrap"
        >
          {show(item)}
        </span>
      ))}
    </div>
  )

  return (
    <div className="@container">
      <div
        role="img"
        aria-label={t.dual.preview}
        dir="ltr"
        className="relative h-[27cqw] max-h-64 overflow-hidden rounded-t-[11cqw] border-x-[0.5cqw] border-t-[0.5cqw] border-foreground/20 bg-[linear-gradient(120deg,color-mix(in_oklab,var(--near)_26%,var(--background)),color-mix(in_oklab,var(--far)_30%,var(--background)))] mask-[linear-gradient(#000_62%,transparent)] leading-none font-semibold"
        style={{ "--fit": fit } as React.CSSProperties}
      >
        <span className="absolute top-[2.7cqw] left-1/2 size-[6.4cqw] -translate-x-1/2 rounded-full bg-black" />
        <div
          ref={bar}
          className="absolute inset-x-[6.4cqw] top-[2.4cqw] flex justify-between text-[calc(3.05cqw*var(--fit))] @3xl:text-[calc(2.6cqw*var(--fit))]"
        >
          <div className="flex h-[3.25em] flex-col gap-[0.25em]">
            {row("topStart")}
            {row("bottomStart")}
          </div>
          <div className="flex items-center gap-[0.8em]">
            <div className="flex flex-col gap-[0.25em]">
              {row("topEnd")}
              {row("bottomEnd")}
            </div>
            <FusedIcon preset={preset} level={86} className="h-[3.1em]" />
          </div>
        </div>
      </div>
    </div>
  )
}
