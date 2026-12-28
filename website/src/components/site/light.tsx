import { useEffect, useRef, useState } from "react"
import { cn } from "cn"
import { useStill } from "@/hooks/use-media"
import { useTheme } from "@/hooks/use-theme"
import { useLanguage } from "@/i18n"
import { LOCALES } from "@/i18n/locales"
import { useSetting } from "@/lib/store"
import { regions } from "@/stage/regions"
import type { Region } from "@/stage/regions"
import type { LightStage } from "@/stage/stage"

/** On its way as soon as this file runs in a browser, well before the page has come to life. */
const stageModule = import.meta.env.SSR ? null : import("@/stage/stage")

/** One canvas for the whole site. It stays when the page changes, so the arrows can turn from one into the next. */
export function LightCanvas() {
  const canvas = useRef<HTMLCanvasElement>(null)
  const stage = useRef<LightStage>(null)
  const { theme } = useTheme()
  const active = useSetting("active")
  const still = useStill()
  const [ready, setReady] = useState(false)
  const rtl = LOCALES[useLanguage().locale].dir === "rtl"
  const input = { dark: theme === "dark", active, still, rtl }
  const latest = useRef(input)
  latest.current = input

  useEffect(() => {
    let gone = false
    void stageModule?.then(({ LightStage: Stage }) => {
      if (gone || !canvas.current) return
      try {
        stage.current = new Stage(canvas.current, latest.current, () =>
          setReady(true)
        )
      } catch {
        // No WebGL: the still light below stays.
      }
    })
    return () => {
      gone = true
      stage.current?.dispose()
      stage.current = null
    }
  }, [])

  useEffect(() => {
    stage.current?.set(latest.current)
  }, [theme, active, still, rtl])

  return (
    <div
      id="light"
      aria-hidden
      className="still-light pointer-events-none fixed inset-x-0 top-0 h-lvh print:hidden"
    >
      <canvas
        ref={canvas}
        className={cn(
          "size-full transition-opacity duration-700",
          ready ? "opacity-100" : "opacity-0"
        )}
      />
    </div>
  )
}

type LightRegionProps = React.ComponentProps<"section"> &
  Pick<Region, "pose" | "fixed">

/** A part of the page without a background of its own, through which the light can be seen. */
export function LightRegion({ pose, fixed, ...props }: LightRegionProps) {
  const element = useRef<HTMLElement>(null)
  const latest = useRef(pose)
  latest.current = pose

  useEffect(() => {
    if (!element.current) return
    const region: Region = {
      element: element.current,
      pose: (w, h) => latest.current(w, h),
      fixed,
    }
    regions.add(region)
    return () => {
      regions.delete(region)
    }
  }, [fixed])

  return <section ref={element} data-light {...props} />
}
