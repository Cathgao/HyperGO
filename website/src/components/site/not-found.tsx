import { Link } from "@tanstack/react-router"
import { LightRegion } from "@/components/site/light"
import { buttonVariants } from "@/components/ui/button"
import { useLanguage } from "@/i18n"
import type { Pose } from "@/stage/regions"

const pose = (width: number, height: number): Pose => ({
  mark: "off",
  x: 0.5,
  y: 0.36,
  unit: Math.min(height * 0.8, width * 1.3),
  roll: 0,
  show: 1,
  fade: [0.7, 1],
  quiet: [-3, -2, 0.2, 0.6],
})

export function NotFound() {
  const { t } = useLanguage()
  return (
    <LightRegion
      pose={pose}
      fixed
      className="flex min-h-svh flex-col items-center justify-end gap-5 px-(--gutter) pb-[14svh] text-center"
    >
      <h1 className="display-type text-title">{t.notFound.title}</h1>
      <p className="text-lead text-muted-foreground">{t.notFound.lead}</p>
      <Link to="/" className={buttonVariants({ size: "xl" })}>
        {t.notFound.home}
      </Link>
    </LightRegion>
  )
}
