import { useEffect, useRef, useState } from "react"
import { Link, useRouterState } from "@tanstack/react-router"
import { useStore } from "@tanstack/react-store"
import { cn } from "cn"
import {
  ArrowDownToLineIcon,
  LanguagesIcon,
  MoonIcon,
  SunIcon,
  XIcon,
} from "lucide-react"
import { LanguageMenu } from "@/components/site/language-menu"
import { FusedIcon, StockIcons } from "@/components/device/fused-icon"
import { Button, buttonVariants } from "@/components/ui/button"
import { clockTexts, useNow } from "@/hooks/use-now"
import { useLanguageLinks, useLanguageOffer } from "@/hooks/use-language-links"
import { useTheme } from "@/hooks/use-theme"
import { fill, useLanguage } from "@/i18n"
import { langOf, LOCALES } from "@/i18n/locales"
import { gsap, MOTION, useGSAP } from "@/lib/gsap"
import { NAV } from "@/lib/site"
import { activity, useSetting } from "@/lib/store"
import type { Activity } from "@/lib/store"

/**
 * The bar of the site is a status bar with HyperGO in it: a clock in two rows, the island as navigation, and the
 * fused icon, whose battery is what is left to read of the page.
 */
export function StatusBar() {
  const [scrolled, setScrolled] = useState(false)
  useEffect(() => {
    const update = () => setScrolled(scrollY > 24)
    update()
    addEventListener("scroll", update, { passive: true })
    return () => removeEventListener("scroll", update)
  }, [])

  return (
    <header id="status-bar" className="fixed inset-x-0 top-0 z-50 print:hidden">
      <div
        aria-hidden
        className={cn(
          "pointer-events-none absolute inset-x-0 top-0 h-[calc(var(--bar-space)+1.5rem)] bg-linear-to-b from-background from-45% to-transparent transition-opacity duration-300",
          scrolled ? "opacity-95" : "opacity-0"
        )}
      />
      <div className="relative mx-auto flex h-(--bar-space) max-w-[100rem] items-center justify-between pt-[env(safe-area-inset-top,0px)] pr-[max(1rem,env(safe-area-inset-right,0px))] pl-[max(1rem,env(safe-area-inset-left,0px))] sm:pr-[max(1.75rem,env(safe-area-inset-right,0px))] sm:pl-[max(1.75rem,env(safe-area-inset-left,0px))]">
        <Brand />
        <div className="flex items-center gap-1 sm:gap-2">
          <LanguageMenu className="hidden sm:inline-flex" />
          <ThemeToggle className="hidden sm:inline-flex" />
          <BatteryOfPage />
        </div>
      </div>
      <Island atTop={!scrolled} />
    </header>
  )
}

function Brand() {
  const now = useNow()
  const { locale, t } = useLanguage()
  const texts = now && clockTexts(now, locale)
  return (
    <Link
      to="/"
      className="group flex min-h-11 items-center gap-2 rounded-xl sm:gap-2.5"
    >
      <img
        src="/logo.webp"
        alt=""
        width={512}
        height={512}
        className="size-8 transition-transform duration-500 ease-glass group-hover:translate-x-0.5 sm:size-9"
      />
      <span className="sr-only">{t.nav.toHome}</span>
      <span aria-hidden className="flex flex-col leading-none">
        <span className="hidden text-[0.9375rem] font-bold tracking-tight font-stretch-110% sm:block">
          HyperGO
        </span>
        <span className="min-w-9 text-sm font-semibold sm:hidden">
          {texts?.time ?? "\u00a0"}
        </span>
        <span className="mt-1 min-h-3 text-[0.6875rem] font-medium text-muted-foreground">
          {texts && (
            <>
              <span className="hidden sm:inline">{texts.time} </span>
              {texts.weekday}
              <span className="hidden sm:inline">
                {" "}
                {(locale === "zh" && texts.lunar) || texts.date}
              </span>
            </>
          )}
        </span>
      </span>
    </Link>
  )
}

export function ThemeToggle({
  className,
  labelled,
}: {
  className?: string
  labelled?: boolean
}) {
  const { toggle } = useTheme()
  const { t } = useLanguage()
  return (
    <Button
      variant="ghost"
      size={labelled ? "lg" : "icon-lg"}
      onClick={toggle}
      className={cn("coarse:min-h-11 coarse:min-w-11", className)}
      {...(labelled ? {} : { "aria-label": t.theme.toggle })}
    >
      <SunIcon
        className="only-dark"
        data-icon={labelled ? "inline-start" : undefined}
      />
      <MoonIcon
        className="only-light"
        data-icon={labelled ? "inline-start" : undefined}
      />
      {labelled && (
        <>
          <span className="only-dark">{t.theme.light}</span>
          <span className="only-light">{t.theme.dark}</span>
        </>
      )}
    </Button>
  )
}

/** Full at the top and empty at the end of the page. A tap goes back up and charges it. */
function BatteryOfPage() {
  const preset = useSetting("fused")
  const active = useSetting("active")
  const [level, setLevel] = useState(100)
  const [charging, setCharging] = useState(false)
  const { t } = useLanguage()
  const path = useRouterState({ select: (state) => state.location.pathname })

  useEffect(() => {
    let frame = 0
    const read = () => {
      frame = 0
      const all = document.documentElement.scrollHeight - innerHeight
      setLevel(
        all > 40 ? Math.max(1, Math.round(100 - (scrollY / all) * 99)) : 100
      )
      if (scrollY < 4) setCharging(false)
    }
    const queue = () => {
      frame ||= requestAnimationFrame(read)
    }
    queue()
    addEventListener("scroll", queue, { passive: true })
    addEventListener("resize", queue)
    // Whoever takes over the scrolling pulls the plug.
    const unplug = () => setCharging(false)
    addEventListener("wheel", unplug, { passive: true })
    addEventListener("touchmove", unplug, { passive: true })
    return () => {
      cancelAnimationFrame(frame)
      removeEventListener("scroll", queue)
      removeEventListener("resize", queue)
      removeEventListener("wheel", unplug)
      removeEventListener("touchmove", unplug)
    }
  }, [path])

  return (
    <button
      type="button"
      aria-label={fill(t.battery, { level })}
      onClick={() => {
        if (scrollY < 4) return
        setCharging(true)
        scrollTo({
          top: 0,
          behavior: matchMedia(MOTION).matches ? "smooth" : "instant",
        })
      }}
      className="flex min-h-11 min-w-11 items-center justify-end rounded-xl px-1"
    >
      {active ? (
        <FusedIcon
          preset={preset}
          level={level}
          charging={charging}
          className="h-7"
        />
      ) : (
        <StockIcons level={level} className="h-4" />
      )}
    </button>
  )
}

function Island({ atTop }: { atTop: boolean }) {
  const box = useRef<HTMLDivElement>(null)
  const [open, setOpen] = useState(false)
  const now = useStore(activity)
  const active = useSetting("active")
  const always = useSetting("island")
  const size = useSetting("islandSize")
  const path = useRouterState({ select: (state) => state.location.pathname })
  const { locale, t } = useLanguage()
  const { offer, dismiss } = useLanguageOffer(locale)
  const languages = useLanguageLinks()
  const named =
    NAV.find((one) => one.to === path)?.name ??
    (path === "/download" ? "download" : path === "/sponsor" ? "sponsor" : null)
  const page = named ? t.nav[named] : "HyperGO"
  // Without HyperGO there is no island that could offer anything. Further down it would cover what is being read.
  const offered =
    active && atTop && !open && offer
      ? languages.find((one) => one.locale === offer)
      : undefined
  const isBlack = active && (always || now !== null || open)

  // The offer comes out of the island and hangs below it.
  const drop = useRef<HTMLDivElement>(null)
  useGSAP(
    () => {
      if (!drop.current || !matchMedia(MOTION).matches) return
      gsap.from(drop.current, {
        y: -46,
        scaleX: 0.55,
        scaleY: 0.7,
        autoAlpha: 0,
        duration: 0.7,
        ease: "back.out(1.5)",
      })
    },
    { dependencies: [offered?.locale] }
  )

  // The box takes the size of its content; the way there is animated from the size it had before.
  const before = useRef<{ width: number; height: number } | null>(null)
  const layout = `${open}-${now?.kind ?? ""}-${active}-${always}-${path}`
  useGSAP(
    () => {
      const element = box.current
      if (!element) return
      gsap.killTweensOf(element)
      gsap.set(element, { clearProps: "width,height" })
      const { offsetWidth: width, offsetHeight: height } = element
      const old = before.current
      before.current = { width, height }
      if (
        !old ||
        !matchMedia(MOTION).matches ||
        (old.width === width && old.height === height)
      )
        return
      gsap.fromTo(element, old, {
        width,
        height,
        duration: open ? 0.6 : 0.5,
        ease: open ? "back.out(1.25)" : "power3.out",
        clearProps: "width,height",
      })
      if (open)
        gsap.from(element.querySelectorAll("[data-menu] > *"), {
          y: -14,
          autoAlpha: 0,
          stagger: 0.045,
          duration: 0.45,
          delay: 0.06,
        })
    },
    { dependencies: [layout] }
  )

  useEffect(() => setOpen(false), [path])
  useEffect(() => {
    if (!open) return
    const onKey = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return
      setOpen(false)
      box.current?.querySelector("button")?.focus()
    }
    const onPress = (event: PointerEvent) => {
      if (!box.current?.contains(event.target as Node)) setOpen(false)
    }
    const wide = matchMedia("(min-width: 56rem)")
    const onWide = () => setOpen(false)
    addEventListener("keydown", onKey)
    addEventListener("pointerdown", onPress)
    wide.addEventListener("change", onWide)
    return () => {
      removeEventListener("keydown", onKey)
      removeEventListener("pointerdown", onPress)
      wide.removeEventListener("change", onWide)
    }
  }, [open])

  return (
    <div className="pointer-events-none absolute inset-x-0 top-[env(safe-area-inset-top,0px)] flex flex-col items-center gap-2 pt-2">
      <div
        ref={box}
        style={{ "--size": size / 100 } as React.CSSProperties}
        className={cn(
          "pointer-events-auto overflow-hidden transition-[background-color,box-shadow,color] duration-500 squircle",
          isBlack
            ? "dark on-island shadow-[0_0_0_1px_rgb(191_246_255/0.1),0_10px_30px_-12px_rgb(3_9_12/0.6)]"
            : "text-foreground",
          open
            ? "w-[min(calc(100vw-1.5rem),25rem)] rounded-[2rem]"
            : "w-max rounded-[1.375rem]"
        )}
      >
        <div className="flex h-11 items-center justify-center">
          <Leading now={now} />
          <nav
            aria-label={t.nav.label}
            className="hidden px-[calc(0.375rem+(var(--size)-1)*3rem)] min-[56rem]:block"
          >
            <ul className="flex items-center">
              {NAV.map((one) => (
                <li key={one.to}>
                  <Link
                    to={one.to}
                    activeOptions={{ exact: one.to === "/" }}
                    className={cn(
                      "relative flex h-9 items-center rounded-full px-4 text-sm font-medium transition-colors after:absolute after:inset-x-0 after:-inset-y-1",
                      isBlack
                        ? "text-white/65 hover:text-white data-[status=active]:bg-white/14 data-[status=active]:text-white"
                        : "text-muted-foreground hover:text-foreground data-[status=active]:bg-foreground/8 data-[status=active]:text-foreground"
                    )}
                  >
                    {t.nav[one.name]}
                  </Link>
                </li>
              ))}
              <li>
                <Link
                  to="/download"
                  className={cn(
                    "relative ms-1.5 flex h-9 items-center gap-1.5 rounded-full px-4 text-sm font-semibold transition-colors after:absolute after:inset-x-0 after:-inset-y-1",
                    isBlack
                      ? "bg-white text-[#06222b] hover:bg-[#c9f5fb]"
                      : "bg-foreground text-background hover:bg-foreground/85"
                  )}
                >
                  {t.nav.download}
                </Link>
              </li>
            </ul>
          </nav>
          <button
            type="button"
            aria-expanded={open}
            aria-controls="site-menu"
            onClick={() => setOpen(!open)}
            className={cn(
              "flex h-11 items-center justify-center gap-2 px-4 text-sm font-semibold outline-offset-[-4px] min-[56rem]:hidden",
              open ? "flex-1" : "min-w-[calc(6.25rem*var(--size))]"
            )}
          >
            <span>{page}</span>
            <MenuSign open={open} />
            <span className="sr-only">{open ? t.nav.close : t.nav.open}</span>
          </button>
          <Trailing now={now} />
        </div>
        {open && (
          <nav
            id="site-menu"
            aria-label={t.nav.label}
            data-menu
            className="flex flex-col px-3 pb-3 min-[56rem]:hidden"
          >
            {NAV.map((one) => (
              <Link
                key={one.to}
                to={one.to}
                activeOptions={{ exact: one.to === "/" }}
                onClick={() => setOpen(false)}
                className="flex min-h-13 items-center justify-between rounded-2xl px-4 text-xl font-semibold text-white/70 active:bg-white/10 data-[status=active]:text-white"
              >
                {t.nav[one.name]}
              </Link>
            ))}
            <div className="mt-2 flex gap-2">
              <Link
                to="/download"
                onClick={() => setOpen(false)}
                className={cn(
                  buttonVariants({ size: "lg" }),
                  "h-12 flex-1 text-base"
                )}
              >
                <ArrowDownToLineIcon data-icon="inline-start" />
                {t.nav.download}
              </Link>
              <ThemeToggle labelled className="h-12 bg-white/10 px-5" />
            </div>
            <ul
              aria-label={t.language.choose}
              className="mt-2 grid grid-cols-3 gap-1 border-t border-white/12 pt-2"
            >
              {languages.map((one) => (
                <li key={one.locale}>
                  <a
                    {...one.props}
                    aria-current={one.locale === locale ? "true" : undefined}
                    className={cn(
                      "flex min-h-11 items-center justify-center rounded-xl text-sm",
                      one.locale === locale
                        ? "bg-white/14 font-semibold text-white"
                        : "text-white/70 active:bg-white/10"
                    )}
                  >
                    {one.name}
                  </a>
                </li>
              ))}
            </ul>
          </nav>
        )}
      </div>
      {offered && offer && (
        <div
          ref={drop}
          lang={langOf(offer)}
          dir={LOCALES[offer].dir}
          className="dark pointer-events-auto flex items-center gap-1 rounded-full on-island p-1 shadow-[0_0_0_1px_rgb(191_246_255/0.1),0_10px_30px_-12px_rgb(3_9_12/0.6)]"
        >
          <a
            {...offered.props}
            className="flex min-h-9 items-center gap-2 rounded-full px-4 text-sm font-semibold whitespace-nowrap hover:bg-white/14 coarse:min-h-11"
          >
            <LanguagesIcon className="size-4" />
            {LOCALES[offer].offer}
          </a>
          <button
            type="button"
            lang={langOf(locale)}
            aria-label={t.language.dismiss}
            onClick={dismiss}
            className="flex size-9 shrink-0 items-center justify-center rounded-full text-white/70 hover:bg-white/14 hover:text-white coarse:size-11"
          >
            <XIcon className="size-4" />
          </button>
        </div>
      )}
    </div>
  )
}

/** Two short lines that become a cross. */
function MenuSign({ open }: { open: boolean }) {
  const line =
    "absolute left-0 h-0.5 w-full rounded-full bg-current transition-transform duration-300 ease-glass"
  return (
    <span aria-hidden className="relative h-2.5 w-3.5">
      <span
        className={cn(line, "top-0.5", open && "translate-y-[3px] rotate-45")}
      />
      <span
        className={cn(
          line,
          "bottom-0.5",
          open && "-translate-y-[3px] -rotate-45"
        )}
      />
    </span>
  )
}

function Leading({ now }: { now: Activity }) {
  if (!now) return null
  return (
    <span className="ms-2 flex size-7 shrink-0 items-center justify-center overflow-hidden rounded-[0.6rem]">
      {now.kind === "download" ? (
        <img src="/logo.webp" alt="" className="size-8 max-w-none" />
      ) : (
        <span className="size-full bg-[linear-gradient(135deg,#2c7fa0,#6fe0c8)]" />
      )}
    </span>
  )
}

function Trailing({ now }: { now: Activity }) {
  if (!now) return null
  if (now.kind === "music") {
    return (
      <span
        aria-hidden
        className="me-3.5 flex h-4 shrink-0 items-center gap-0.5 text-[#6fe0c8]"
      >
        {[6, 11, 8, 12, 5].map((height, i) => (
          <span
            key={i}
            className="music-bar w-[3px] rounded-full bg-current"
            style={{ height: height * 1.3, animationDelay: `${i * -0.17}s` }}
          />
        ))}
      </span>
    )
  }
  const { t } = useLanguage()
  const done = now.progress >= 100
  return (
    <span className="me-3 flex shrink-0 items-center gap-1.5 text-xs font-semibold text-[#7fe6c9]">
      <svg viewBox="0 0 20 20" className="size-5 -rotate-90" aria-hidden>
        <circle
          cx={10}
          cy={10}
          r={8}
          fill="none"
          stroke="currentColor"
          strokeWidth={2.6}
          opacity={0.25}
        />
        <circle
          cx={10}
          cy={10}
          r={8}
          fill="none"
          stroke="currentColor"
          strokeWidth={2.6}
          strokeLinecap="round"
          pathLength={100}
          strokeDasharray={`${now.progress} 200`}
        />
      </svg>
      <span className="min-w-8">
        {done ? t.progressDone : `${Math.round(now.progress)}%`}
      </span>
    </span>
  )
}
