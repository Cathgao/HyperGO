import { Link } from "@tanstack/react-router"
import { cn } from "cn"
import { ArrowDownToLineIcon } from "lucide-react"
import { LightRegion } from "@/components/site/light"
import { Released } from "@/components/site/released"
import { buttonVariants } from "@/components/ui/button"
import { useLatestRelease } from "@/hooks/use-releases"
import { fill, useLanguage } from "@/i18n"
import type { Pose } from "@/stage/regions"

const pose = (width: number, height: number): Pose => ({
  mark: "go",
  x: 0.5,
  y: 0.3,
  unit: Math.min(height * 0.72, width * 1.3),
  roll: 90,
  show: 1,
  fade: [0.7, 1],
  quiet: [-3, -2, 0.16, 0.6],
})

/** The arrows again, pointing down. */
export function Closing() {
  const latest = useLatestRelease()
  const { t, app } = useLanguage()
  return (
    <LightRegion
      pose={pose}
      aria-labelledby="closing-title"
      className="relative flex min-h-[max(44rem,100svh)] flex-col justify-end"
    >
      <div className="wrap flex flex-col items-center gap-5 pb-[clamp(4rem,10vh,8rem)] text-center">
        <h2
          id="closing-title"
          className="max-w-[60rem] display-type text-title"
        >
          {t.closing.title}
        </h2>
        <p className="max-w-[34rem] text-lead text-muted-foreground">
          {t.closing.lead}
        </p>
        <Link
          to="/download"
          className={cn(buttonVariants({ size: "xl" }), "mt-2")}
        >
          <ArrowDownToLineIcon data-icon="inline-start" />
          {fill(t.hero.download, { name: latest.name })}
        </Link>
        <p className="text-sm text-muted-foreground">
          <Released release={latest} />
        </p>
        <Link
          to="/sponsor"
          className="inline-flex min-h-11 items-center text-sm text-muted-foreground underline decoration-ring/50 underline-offset-4 hover:text-foreground hover:decoration-ring"
        >
          {app.texts.support}
        </Link>
      </div>
    </LightRegion>
  )
}
