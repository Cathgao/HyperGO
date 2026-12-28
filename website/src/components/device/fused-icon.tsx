import { cn } from "cn"
import {
  CHARGING,
  dash,
  DIM,
  drawFused,
  FAN,
  FUSED,
  HALF_DIGIT,
  LOW,
  textWidth,
  widthOf,
} from "@/lib/fused-icon"
import type { FusedPreset, FusedState } from "@/lib/fused-icon"

type FusedIconProps = Omit<React.ComponentProps<"svg">, "children"> &
  Partial<FusedState> & { preset: FusedPreset; label?: string }

/** Draws in the colour of the text. Give it a height, the width follows. */
export function FusedIcon({
  preset,
  level,
  charging,
  sim1,
  sim2,
  wifi,
  label,
  className,
  ...props
}: FusedIconProps) {
  const width = widthOf(FUSED[preset])
  return (
    <svg
      viewBox={`${-width / 2} -50 ${width} 100`}
      // "size-auto" keeps the parts of shadcn/ui from giving it the size of their own icons.
      className={cn("size-auto h-6 w-auto overflow-visible", className)}
      fill="currentColor"
      {...(label
        ? { role: "img", "aria-label": label }
        : { "aria-hidden": true })}
      {...props}
    >
      <FusedGlyphs
        preset={preset}
        level={level}
        charging={charging}
        sim1={sim1}
        sim2={sim2}
        wifi={wifi}
      />
    </svg>
  )
}

/** The icon around 0, 0 and 100 high, for a drawing that already exists. */
export function FusedGlyphs({
  preset,
  level = 91,
  charging = false,
  sim1 = 4,
  sim2 = 3,
  wifi = true,
}: Partial<FusedState> & { preset: FusedPreset }) {
  const style = FUSED[preset]
  const { glyphs } = drawFused(style, { level, charging, sim1, sim2, wifi })
  const edge = charging
    ? CHARGING
    : level <= 20
      ? LOW
      : (style.color ?? "currentColor")
  return (
    <>
      {glyphs.map((one) => {
        const opacity = "dim" in one && one.dim ? DIM : undefined
        switch (one.kind) {
          case "line":
            return (
              <path
                key={one.key}
                d={one.d}
                fill="none"
                stroke={edge}
                strokeWidth={one.width}
                strokeLinecap="round"
                opacity={opacity}
                className={charging && !one.dim ? "charging-flow" : undefined}
                {...dash(one.from, one.size, one.length)}
              />
            )
          case "arc":
            return (
              <path
                key={one.key}
                d={one.d}
                fill="none"
                stroke="currentColor"
                strokeWidth={one.width}
                strokeLinecap="round"
                opacity={opacity}
              />
            )
          case "mark":
            return (
              <rect
                key={one.key}
                x={one.x - one.width / 2}
                y={one.y - one.height / 2}
                width={one.width}
                height={one.height}
                rx={one.height / 2}
                opacity={opacity}
              />
            )
          case "text":
            return (
              <text
                key={one.key}
                x={one.x}
                y={one.y + one.size * HALF_DIGIT}
                textAnchor="middle"
                fontSize={one.size}
                fontWeight={700}
                className="font-sans font-stretch-90%"
                textLength={textWidth(one.text, one.size)}
                lengthAdjust="spacingAndGlyphs"
              >
                {one.text}
              </text>
            )
          case "fan":
            return (
              <WifiSign key={one.key} x={one.x} y={one.y} radius={one.radius} />
            )
        }
      })}
    </>
  )
}

export function WifiSign({
  x = 0,
  y = 0,
  radius,
}: {
  x?: number
  y?: number
  radius: number
}) {
  return (
    <g
      transform={`translate(${x} ${y + (radius * FAN.height) / 2}) scale(${radius})`}
    >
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
  )
}

/** Signal, Wi-Fi and battery the way the phone shows them without the module. */
export function StockIcons({
  level = 91,
  className,
}: {
  level?: number
  className?: string
}) {
  const bars = (x: number, reached: number) =>
    [8, 13, 18, 23].map((height, i) => (
      <rect
        key={`${x}-${i}`}
        x={x + i * 6.4}
        y={27 - height}
        width={4.4}
        height={height}
        rx={1.6}
        opacity={i < reached ? 1 : DIM}
      />
    ))
  return (
    <svg
      viewBox="0 0 122 32"
      aria-hidden
      className={cn("size-auto h-4 w-auto", className)}
      fill="currentColor"
    >
      {bars(0, 4)}
      {bars(30, 3)}
      <WifiSign x={72} y={15} radius={15} />
      <rect x={90} y={7} width={29} height={18} rx={6} opacity={DIM} />
      <path
        d={`M96 7h${Math.max(0, (17 * level) / 100)}v18h${-Math.max(0, (17 * level) / 100)}a6 6 0 0 1 -6 -6v-6a6 6 0 0 1 6 -6z`}
      />
      <rect x={120} y={12.5} width={2} height={7} rx={1} />
    </svg>
  )
}
