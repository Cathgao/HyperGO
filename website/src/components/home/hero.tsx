import { useRef } from "react"
import { Link } from "@tanstack/react-router"
import { cn } from "cn"
import { ArrowDownToLineIcon } from "lucide-react"
import { LightRegion } from "@/components/site/light"
import { buttonVariants } from "@/components/ui/button"
import { Switch } from "@/components/ui/switch"
import { useLatestRelease } from "@/hooks/use-releases"
import { gsap, MOTION, SplitText, useGSAP } from "@/lib/gsap"
import { fill, Lines, useLanguage } from "@/i18n"
import { change, useSetting } from "@/lib/store"
import type { Pose } from "@/stage/regions"

/** Beside the text where there is room, above it on a phone held upright. */
export function heroPose(width: number, height: number): Pose {
  if (width > height * 1.02) {
    return {
      mark: "go",
      x: width > 1100 ? 0.735 : 0.76,
      y: 0.47,
      unit: Math.min(height * 1.2, width * 0.82),
      roll: 0,
      show: 1,
      fade: [0.74, 1],
      quiet: [-0.42, 0.08, 0.3, 0.8],
    }
  }
  // The text begins 36svh below the bar, however long it is.
  const screen = Math.min(height, innerHeight)
  return {
    mark: "go",
    x: 0.55,
    y: (62 + screen * 0.185) / height,
    unit: Math.min(width * 1.36, screen * 0.64),
    roll: 0,
    show: 1,
    fade: [(screen * 0.36) / height, (screen * 0.74) / height],
    quiet: [-0.34, 0.06, 0.2, 0.62],
  }
}

export function Hero() {
  const scope = useRef<HTMLDivElement>(null)
  const latest = useLatestRelease()
  const active = useSetting("active")
  const { locale, t, app } = useLanguage()

  useGSAP(
    () => {
      const media = gsap.matchMedia()
      media.add(MOTION, () => {
        // Arabic moves line by line: its letters are joined, and "HyperOS 4" must stay in the order it is read.
        const byLine = locale === "ar"
        const title = SplitText.create("h1", {
          type: byLine
            ? "lines"
            : locale === "zh" || locale === "ja"
              ? "chars"
              : "words,chars",
          charsClass: "will-change-transform",
          aria: "auto",
        })
        gsap
          .timeline({ defaults: { ease: "expo.out" } })
          .from(
            byLine ? title.lines : title.chars,
            {
              yPercent: 60,
              autoAlpha: 0,
              rotate: 4,
              transformOrigin: "0 100%",
              stagger: 0.035,
              duration: 1.1,
            },
            0.1
          )
          .from(
            "[data-rise]",
            { y: 22, autoAlpha: 0, stagger: 0.08, duration: 0.9 },
            0.4
          )
      })
    },
    { scope }
  )

  return (
    <LightRegion
      pose={heroPose}
      className="relative flex min-h-svh flex-col"
      aria-labelledby="hero-title"
    >
      <div
        ref={scope}
        className="wrap flex flex-1 flex-col justify-end gap-5 pt-[calc(var(--bar-space)+36svh)] pb-[max(1.75rem,env(safe-area-inset-bottom,0px))] sm:gap-8 sm:pb-12 landscape:justify-center landscape:pt-(--bar-space) landscape:short:gap-3.5"
      >
        <h1
          id="hero-title"
          className="display-type text-display landscape:short:text-[2.5rem]"
        >
          <Lines text={t.hero.title} />
        </h1>
        <p
          data-rise
          className="max-w-[31rem] text-lead text-muted-foreground landscape:max-w-[min(31rem,48vw)] landscape:short:text-sm landscape:short:leading-relaxed"
        >
          {t.hero.lead}
        </p>
        <div data-rise className="flex flex-wrap gap-2.5 sm:gap-3">
          <Link
            to="/download"
            className={cn(
              buttonVariants({ size: "xl" }),
              "max-sm:px-5 max-[22rem]:w-full"
            )}
          >
            <ArrowDownToLineIcon data-icon="inline-start" />
            {/* On a phone both buttons share a line; the version is on the next page. */}
            <span className={locale === "zh" ? undefined : "max-sm:hidden"}>
              {fill(t.hero.download, { name: latest.name })}
            </span>
            {locale !== "zh" && (
              <span className="sm:hidden">{t.nav.download}</span>
            )}
          </Link>
          <Link
            to="/features"
            className={cn(
              buttonVariants({ size: "xl", variant: "outline" }),
              "max-sm:px-5 max-[22rem]:w-full"
            )}
          >
            {t.hero.features}
          </Link>
        </div>
        <label
          data-rise
          className="flex w-full max-w-[31rem] cursor-pointer items-center justify-between gap-5 border-t pt-4 sm:mt-2 sm:pt-5 landscape:max-w-[min(31rem,48vw)] landscape:short:pt-3"
        >
          <span className="flex flex-col gap-0.5">
            <span className="font-heading text-lg font-bold">
              {active ? app.texts.active : app.texts.paused}
            </span>
            <span className="text-sm text-muted-foreground">
              {active ? t.hero.onNote : t.hero.offNote}
            </span>
          </span>
          <Switch
            size="lg"
            checked={active}
            onCheckedChange={(on) => change({ active: on })}
            aria-label="HyperGO"
          />
        </label>
      </div>
    </LightRegion>
  )
}
