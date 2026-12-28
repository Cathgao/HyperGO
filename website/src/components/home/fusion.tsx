import { useRef, useState } from "react"
import { cn } from "cn"
import { FusedGlyphs, FusedIcon } from "@/components/device/fused-icon"
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group"
import {
  DIM,
  FAN,
  FUSED,
  gapOf,
  HALF_DIGIT,
  MARK_STEP,
  outline,
  PRESETS,
  sides,
  textWidth,
  wifiAndLevel,
} from "@/lib/fused-icon"
import type { FusedPreset } from "@/lib/fused-icon"
import { useLanguage } from "@/i18n"
import { gsap, MOTION, ScrollTrigger, useGSAP } from "@/lib/gsap"
import { change, useSetting } from "@/lib/store"

const LEVEL = 91
/** How much larger the icon gets while the parts come together. */
const ZOOM = 1.34
/** The part of the way after which the drawing is complete. The rest is there to choose a style. */
const DRAWN_AT = 0.78
/** By then every part has reached its place, see the times in drawFusion. */
const ALL_ARRIVED = 0.9
const SAMPLES = {
  usual: { level: LEVEL, charging: false },
  charging: { level: 64, charging: true },
  low: { level: 18, charging: false },
} as const
type Sample = keyof typeof SAMPLES

/**
 * Four icons of the stock status bar fly together and become the fused one, driven by the scroll position.
 * The finished icon is the real one, so whoever scrolls past or wants no motion sees the same.
 */
export function Fusion() {
  const scope = useRef<HTMLElement>(null)
  const preset = useSetting("fused")
  const { t, app } = useLanguage()
  const samples = {
    usual: t.fusion.usual,
    charging: app.texts.charging,
    low: app.texts.low,
  }
  const [sample, setSample] = useState<Sample>("usual")
  const [done, setDone] = useState(true)

  useGSAP(
    () => {
      const media = gsap.matchMedia()
      media.add(MOTION, () => {
        const parts = collect(scope.current!)
        const track = { t: 0 }
        const choice = gsap.fromTo(
          "[data-choice]",
          { autoAlpha: 0, y: 28 },
          { autoAlpha: 1, y: 0, duration: 0.5, paused: true }
        )
        let wasDone: boolean | null = null
        const draw = () => {
          drawFusion(parts, track.t / DRAWN_AT)
          // One condition for both: whenever a style can be chosen, the icon is one that can change.
          const isDone = track.t >= DRAWN_AT * ALL_ARRIVED
          if (isDone === wasDone) return
          wasDone = isDone
          setDone(isDone)
          if (isDone) choice.play()
          else choice.reverse()
        }
        gsap.to(track, {
          t: 1,
          ease: "none",
          onUpdate: draw,
          scrollTrigger: {
            trigger: "[data-track]",
            start: "top top",
            end: "bottom bottom",
            scrub: 0.5,
            onRefresh: draw,
          },
        })
        draw()
        return () => setDone(true)
      })
      ScrollTrigger.refresh()
    },
    { scope }
  )

  return (
    <section ref={scope} aria-labelledby="fusion-title" className="relative">
      <div data-track className="motion-safe:h-[230svh]">
        <div className="top-0 flex flex-col justify-between gap-6 overflow-clip pt-[calc(var(--bar-space)+1.5rem)] pb-6 motion-safe:sticky motion-safe:h-svh motion-safe:min-h-[min(30rem,100svh)] motion-reduce:py-24 sm:pb-10 short:gap-2 short:pt-(--bar-space) short:pb-4">
          <div className="wrap flex flex-col gap-3 text-center sm:gap-4">
            <h2
              id="fusion-title"
              className="display-type text-title short:text-2xl"
            >
              {t.fusion.title}
            </h2>
            <p className="mx-auto max-w-[40rem] text-lead text-balance text-muted-foreground short:hidden">
              {t.fusion.lead}
            </p>
          </div>

          <div className="relative flex min-h-0 flex-1 items-center justify-center px-(--gutter)">
            <svg
              viewBox="-200 -110 400 220"
              aria-hidden
              className={cn(
                "h-full max-h-[26rem] w-full max-w-[60rem] overflow-visible",
                done && "invisible"
              )}
              fill="currentColor"
            >
              <g data-part="all">
                <path
                  data-part="rest-a"
                  fill="none"
                  stroke="currentColor"
                  strokeLinecap="round"
                  opacity={DIM}
                />
                <path
                  data-part="edge-a"
                  fill="none"
                  stroke="currentColor"
                  strokeLinecap="round"
                />
                <path
                  data-part="edge-b"
                  fill="none"
                  stroke="currentColor"
                  strokeLinecap="round"
                />
                <rect data-part="fill" />
                <text
                  data-part="level"
                  textAnchor="middle"
                  fontWeight={700}
                  className="font-sans font-stretch-90%"
                >
                  {LEVEL}
                </text>
                <g data-part="wifi">
                  {FAN.arcs.map((d) => (
                    <path
                      key={d}
                      d={d}
                      fill="none"
                      stroke="currentColor"
                      strokeWidth={0.2}
                      strokeLinecap="round"
                    />
                  ))}
                  <path d={FAN.wedge} />
                </g>
                {Array.from({ length: 8 }, (_, i) => (
                  <rect key={i} data-part="mark" opacity={i === 7 ? DIM : 1} />
                ))}
              </g>
            </svg>
            {/* In the same frame as the drawing it takes the place of. */}
            <svg
              viewBox="-200 -110 400 220"
              role="img"
              aria-label={`${app.texts.fusedIcon}: ${app.texts[preset]}`}
              className={cn(
                "absolute inset-x-(--gutter) m-auto h-full max-h-[26rem] w-[calc(100%-2*var(--gutter))] max-w-[60rem] overflow-visible",
                !done && "invisible"
              )}
            >
              <g key={preset} className="fused-in" fill="currentColor">
                <g transform={`scale(${ZOOM})`}>
                  <FusedGlyphs
                    preset={preset}
                    level={SAMPLES[sample].level}
                    charging={SAMPLES[sample].charging}
                  />
                </g>
              </g>
            </svg>
          </div>

          <div data-choice className="wrap flex flex-col items-center gap-4">
            <ToggleGroup
              value={[preset]}
              onValueChange={(value) =>
                value.length > 0 && change({ fused: value[0] as FusedPreset })
              }
              aria-label={t.fusion.styles}
              className="grid w-full max-w-[46rem] grid-cols-3 gap-2 sm:grid-cols-6"
            >
              {PRESETS.map((one) => (
                <ToggleGroupItem
                  key={one}
                  value={one}
                  className="flex h-auto min-h-18 flex-col gap-2.5 rounded-2xl bg-card py-3 text-xs text-muted-foreground ring-1 ring-border squircle hover:bg-card aria-pressed:bg-card aria-pressed:text-foreground aria-pressed:ring-2 aria-pressed:ring-system short:min-h-12 short:py-2"
                >
                  <FusedIcon
                    preset={one}
                    className="h-8 text-foreground short:h-5"
                  />
                  <span className="short:sr-only">{app.texts[one]}</span>
                </ToggleGroupItem>
              ))}
            </ToggleGroup>
            <div className="flex flex-wrap items-center justify-center gap-x-5 gap-y-1 text-sm text-muted-foreground short:hidden">
              <span>{t.fusion.pick}</span>
              <ToggleGroup
                value={[sample]}
                onValueChange={(value) =>
                  value.length > 0 && setSample(value[0] as Sample)
                }
                aria-label={app.texts.previewState}
                spacing={0}
              >
                {(Object.keys(SAMPLES) as Sample[]).map((one) => (
                  <ToggleGroupItem
                    key={one}
                    value={one}
                    size="sm"
                    className="rounded-full! coarse:min-h-11"
                  >
                    {samples[one]}
                  </ToggleGroupItem>
                ))}
              </ToggleGroup>
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}

type Parts = Record<
  "all" | "rest-a" | "edge-a" | "edge-b" | "fill" | "level" | "wifi",
  SVGElement
> & { marks: SVGElement[] }

function collect(root: HTMLElement): Parts {
  const all = [...root.querySelectorAll<SVGElement>("[data-part]")]
  const named = Object.fromEntries(all.map((one) => [one.dataset.part, one]))
  return {
    ...named,
    marks: all.filter((one) => one.dataset.part === "mark"),
  } as Parts
}

const set = (element: SVGElement, values: Record<string, string | number>) => {
  for (const [name, value] of Object.entries(values))
    element.setAttribute(name, String(value))
}

const { stroke: STROKE, length: LENGTH } = FUSED.pill
const MIDDLE = wifiAndLevel(LEVEL, 100, LENGTH - STROKE * 2 - 14)
const GAP = gapOf("sim1", LEVEL, STROKE)

function drawFusion(parts: Parts, progress: number) {
  const part = (from: number, to: number) =>
    gsap.parseEase("power2.inOut")(
      gsap.utils.clamp(0, 1, (progress - from) / (to - from))
    )
  const mix = gsap.utils.interpolate
  // A moment to look at the four icons, then they set off one after the other.
  const ring = part(0.12, 0.72)
  const open = part(0.5, 0.86)
  const wifi = part(0.2, 0.74)

  const stroke = mix(5, STROKE, ring)
  const width = mix(66, LENGTH, ring)
  const height = mix(36, 100, ring)
  const x = mix(143, 0, ring)
  const { d, length } = outline(
    width - stroke,
    height - stroke,
    mix(11, 50 - STROKE / 2, ring)
  )
  const gap = GAP * open
  const [left, right] = sides(
    length,
    Math.max(gap, 0.001),
    Math.max(gap, 0.001),
    open * stroke
  )
  const total = left[1] - left[0] + right[1] - right[0]
  const reached = mix(1, LEVEL / 100, open) * total - (left[1] - left[0])
  const line = (element: SVGElement, from: number, size: number) =>
    set(element, {
      d,
      "stroke-width": stroke,
      "stroke-dasharray": `${Math.max(0, size)} ${length * 4}`,
      "stroke-dashoffset": -from,
      transform: `translate(${x} 0)`,
    })
  line(parts["edge-a"], left[0], left[1] - left[0])
  line(parts["edge-b"], right[0], reached)
  line(parts["rest-a"], right[0] + reached, right[1] - right[0] - reached)
  parts["rest-a"].style.visibility = open > 0.02 ? "" : "hidden"

  const fade = 1 - part(0.12, 0.34)
  set(parts.fill, {
    x: x - 25,
    y: -10,
    width: 50 * (LEVEL / 100),
    height: 20,
    rx: 5,
    opacity: fade * 0.22,
  })

  const size = mix(20, MIDDLE.size, ring)
  set(parts.level, {
    x: mix(143, MIDDLE.textX, ring),
    y: size * HALF_DIGIT,
    "font-size": size,
    textLength: textWidth(LEVEL, size),
    lengthAdjust: "spacingAndGlyphs",
  })
  const radius = mix(25, MIDDLE.radius, wifi)
  set(parts.wifi, {
    transform: `translate(${mix(62, MIDDLE.fanX, wifi)} ${(radius * FAN.height) / 2 - 26 * Math.sin(Math.PI * wifi)}) scale(${radius})`,
  })

  parts.marks.forEach((mark, i) => {
    const row = i < 4 ? 0 : 1
    const step = i % 4
    // The bar in front leaves first, so that they never bunch up.
    const wait = row * 0.05 + (3 - step) * 0.03
    const t = part(0.24 + wait, 0.74 + wait)
    const bar = 13 + step * 8
    const dot = STROKE * 1.04
    const w = mix(9, dot, t)
    const h = mix(bar, dot, t)
    const cx = mix(
      (row ? -78 : -162) + step * 13,
      (step - 1.5) * STROKE * MARK_STEP,
      t
    )
    const cy =
      mix(18.5 - bar / 2, (row ? 1 : -1) * (50 - STROKE / 2), t) +
      (row ? 1 : -1) * 22 * Math.sin(Math.PI * t)
    set(mark, {
      x: cx - w / 2,
      y: cy - h / 2,
      width: w,
      height: h,
      rx: mix(3, dot / 2, t),
    })
  })
  set(parts.all, { transform: `scale(${mix(1, ZOOM, part(0.3, 0.9))})` })
}
