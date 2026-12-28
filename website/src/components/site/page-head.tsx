import { cn } from "cn"
import { LightRegion } from "@/components/site/light"
import type { Pose } from "@/stage/regions"

/** Only the light, as on the pages of the app whose content starts at the top. */
const plain = (width: number): Pose => ({
  mark: "go",
  x: 0.86,
  y: 0.3,
  unit: Math.max(420, Math.min(width * 0.7, 1000)),
  roll: 0,
  show: 0,
  fade: [0.35, 1],
  quiet: width > 800 ? [-0.5, 0, 0.3, 0.8] : [-0.9, 0.1, 0.1, 0.5],
})

export function PageHead({
  title,
  children,
  className,
}: {
  title: string
  children?: React.ReactNode
  className?: string
}) {
  return (
    <LightRegion
      pose={plain}
      className={cn(
        "relative pt-[calc(var(--bar-space)+clamp(2.5rem,8vw,6rem))] pb-8 sm:pb-12",
        className
      )}
    >
      <div className="wrap flex flex-col gap-4 sm:gap-6">
        <h1 className="display-type text-title">{title}</h1>
        {children}
      </div>
    </LightRegion>
  )
}
