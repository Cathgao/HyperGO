/**
 * The icon that joins battery, Wi-Fi and both SIMs, as the module draws it: hook/core/FusedIcon.kt.
 * Everything is measured with an icon that is 100 high and has its middle at 0, 0.
 */
export type FusedPreset =
  "pill" | "ring" | "double" | "square" | "color" | "minimal"
type Slot = "sim1" | "sim2" | "both" | "level" | "none"

export type FusedStyle = {
  shape: "pill" | "ring" | "square" | "double"
  stroke: number
  length: number
  marks: "dot" | "dash"
  hasInner: boolean
  top: Slot
  middle: "wifi" | "wifi-level" | "level"
  bottom: Slot
  color?: string
}

const usual: FusedStyle = {
  shape: "pill",
  stroke: 10,
  length: 185,
  marks: "dot",
  hasInner: false,
  top: "sim1",
  middle: "wifi-level",
  bottom: "sim2",
}
export const FUSED: Record<FusedPreset, FusedStyle> = {
  pill: { ...usual },
  ring: {
    ...usual,
    shape: "ring",
    stroke: 9,
    top: "level",
    middle: "wifi",
    bottom: "both",
  },
  double: {
    ...usual,
    shape: "double",
    stroke: 8,
    hasInner: true,
    top: "none",
    middle: "level",
    bottom: "none",
  },
  square: {
    ...usual,
    shape: "square",
    stroke: 9,
    marks: "dash",
    middle: "level",
  },
  color: {
    ...usual,
    shape: "ring",
    stroke: 12,
    color: "#ff7a45",
    top: "none",
    middle: "wifi",
    bottom: "sim1",
  },
  minimal: {
    ...usual,
    stroke: 8,
    length: 170,
    top: "none",
    middle: "level",
    bottom: "none",
  },
}
export const PRESETS = Object.keys(FUSED) as FusedPreset[]

export const LOW = "#ff453a"
export const CHARGING = "#30d158"
export const DIM = 0.3

export type FusedState = {
  level: number
  charging?: boolean
  sim1: number
  sim2: number
  wifi: boolean
}

/** Browsers and Bun differ in the last digit of a sine. */
const round = (n: number) => Math.round(n * 1000) / 1000

export type Outline = { d: string; length: number }
/** A rounded box, twice around from the middle of its top, so that a part of it may cross the start. */
export function outline(
  width: number,
  height: number,
  corner: number
): Outline {
  const x = width / 2
  const y = height / 2
  const r = Math.max(0.01, Math.min(corner, x, y))
  const once =
    `L${x - r} ${-y}A${r} ${r} 0 0 1 ${x} ${-y + r}L${x} ${y - r}A${r} ${r} 0 0 1 ${x - r} ${y}` +
    `L${-x + r} ${y}A${r} ${r} 0 0 1 ${-x} ${y - r}L${-x} ${-y + r}A${r} ${r} 0 0 1 ${-x + r} ${-y}L0 ${-y}`
  return {
    d: `M0 ${-y}${once}${once}`,
    length: round(4 * (x - r) + 4 * (y - r) + 2 * Math.PI * r),
  }
}

/** How much of a line is drawn, for `stroke-dasharray` and `stroke-dashoffset`. */
export const dash = (from: number, size: number, length: number) => ({
  strokeDasharray: `${size} ${length * 4}`,
  strokeDashoffset: -from,
})

/** The two sides of the edge between the gaps, from the gap below over the left side to the other end of it. */
export function sides(
  length: number,
  topGap: number,
  bottomGap: number,
  stroke: number
) {
  const cap = stroke / 2
  const half = length / 2
  const from = half + bottomGap / 2 + (bottomGap > 0 ? cap : 0)
  const to = half - bottomGap / 2 - (bottomGap > 0 ? cap : 0)
  return topGap > 0
    ? [
        [from, length - topGap / 2 - cap],
        [topGap / 2 + cap, to],
      ]
    : [[from, length + to]]
}

export const DIGIT_WIDTH = 0.575
export const textWidth = (text: string | number, size: number) =>
  String(text).length * DIGIT_WIDTH * size
/** From the middle of a digit down to the line it stands on. */
export const HALF_DIGIT = 0.36
const SLOT_TEXT = 25
export const MARK_STEP = 1.55

export const gapOf = (slot: Slot, level: number, stroke: number) =>
  slot === "none"
    ? 0
    : slot === "level"
      ? textWidth(level, SLOT_TEXT) + stroke * 1.2
      : stroke * (MARK_STEP * 3 + 2.1)

export type Glyph =
  | {
      kind: "line"
      key: string
      d: string
      from: number
      size: number
      length: number
      width: number
      dim: boolean
      edge: boolean
    }
  | { kind: "arc"; key: string; d: string; width: number; dim: boolean }
  | {
      kind: "mark"
      key: string
      x: number
      y: number
      width: number
      height: number
      dim: boolean
    }
  | {
      kind: "text"
      key: string
      x: number
      y: number
      size: number
      text: string
    }
  | { kind: "fan"; key: string; x: number; y: number; radius: number }

const FAN_WIDTH = 1.54

/** For a height of 100. */
export const widthOf = (style: FusedStyle) =>
  style.shape === "pill" ? style.length : 100

export function drawFused(
  style: FusedStyle,
  state: FusedState
): { glyphs: Glyph[] } {
  const { stroke } = style
  const width = widthOf(style)
  const glyphs: Glyph[] = []
  const { d, length } = outline(
    width - stroke,
    100 - stroke,
    (style.shape === "square" ? 30 : 50) - stroke / 2
  )

  const parts = sides(
    length,
    gapOf(style.top, state.level, stroke),
    gapOf(style.bottom, state.level, stroke),
    stroke
  )
  let left = (parts.reduce((sum, [a, b]) => sum + b - a, 0) * state.level) / 100
  parts.forEach(([from, to], i) => {
    const size = to - from
    const reached = Math.min(Math.max(left, 0), size)
    if (reached < size) {
      glyphs.push({
        kind: "line",
        key: `rest${i}`,
        d,
        from: from + reached,
        size: size - reached,
        length,
        width: stroke,
        dim: true,
        edge: true,
      })
    }
    if (reached > 0)
      glyphs.push({
        kind: "line",
        key: `edge${i}`,
        d,
        from,
        size: reached,
        length,
        width: stroke,
        dim: false,
        edge: true,
      })
    left -= size
  })

  const marks = (name: string, level: number, y: number) => {
    for (let i = 0; i < 4; i++) {
      const isDot = style.marks === "dot"
      glyphs.push({
        kind: "mark",
        key: `${name}${i}`,
        x: (i - 1.5) * stroke * MARK_STEP,
        y,
        width: stroke * (isDot ? 1.04 : 1.2),
        height: stroke * (isDot ? 1.04 : 0.6),
        dim: i >= level,
      })
    }
  }
  for (const isTop of [true, false]) {
    const slot = isTop ? style.top : style.bottom
    const y = (50 - stroke / 2) * (isTop ? -1 : 1)
    if (slot === "level")
      glyphs.push({
        kind: "text",
        key: "slot",
        x: 0,
        y,
        size: SLOT_TEXT,
        text: String(state.level),
      })
    else if (slot === "both") {
      marks("first", state.sim1, isTop ? y : y - stroke * 1.5)
      marks("second", state.sim2, isTop ? y + stroke * 1.5 : y)
    } else if (slot !== "none")
      marks(slot, slot === "sim1" ? state.sim1 : state.sim2, y)
  }

  let room = 50 - stroke
  if (style.shape === "double" && style.hasInner) {
    const radius = 50 - stroke * 2.1
    for (let i = 0; i < 4; i++) {
      const point = (degrees: number) => {
        const a = (degrees * Math.PI) / 180
        return `${round(radius * Math.cos(a))} ${round(radius * Math.sin(a))}`
      }
      glyphs.push({
        kind: "arc",
        key: `inner${i}`,
        d: `M${point(i * 90 - 76)}A${radius} ${radius} 0 0 1 ${point(i * 90 - 14)}`,
        width: stroke * 0.8,
        dim: i >= state.sim1,
      })
    }
    room = radius - stroke
  }
  const k = room / 0.4
  const y =
    (style.top === "both" ? stroke * 0.55 : 0) -
    (style.bottom === "both" ? stroke * 0.55 : 0)
  const widest = width - stroke * 2 - (50 - room - stroke) * 2 - 14
  if (style.middle === "wifi")
    glyphs.push({ kind: "fan", key: "wifi", x: 0, y, radius: 0.33 * k })
  else if (style.middle === "level") {
    const size = 0.5 * k * (style.shape === "pill" ? 1.12 : 1)
    const fit = Math.min(1, widest / textWidth(state.level, size))
    glyphs.push({
      kind: "text",
      key: "level",
      x: 0,
      y,
      size: size * fit,
      text: String(state.level),
    })
  } else {
    const middle = wifiAndLevel(state.level, k, widest)
    glyphs.push({
      kind: "fan",
      key: "wifi",
      x: middle.fanX,
      y,
      radius: middle.radius,
    })
    glyphs.push({
      kind: "text",
      key: "level",
      x: middle.textX,
      y,
      size: middle.size,
      text: String(state.level),
    })
  }
  return { glyphs }
}

export function wifiAndLevel(level: number, k: number, widest: number) {
  const number = textWidth(level, 0.46 * k)
  const radius = 0.31 * k
  const sign = radius * FAN_WIDTH
  const space = 0.09 * k
  const fit = Math.min(1, widest / (number + sign + space))
  const start = (-(number + sign + space) * fit) / 2
  return {
    size: 0.46 * k * fit,
    radius: radius * fit,
    fanX: start + (sign * fit) / 2,
    textX: start + (sign + space + number / 2) * fit,
  }
}

/** Two arcs and a wedge around 0, 0 for a radius of 1. The sign is moved up by half its height. */
export const FAN = {
  height: 1.05,
  arcs: [0.95, 0.58].map(
    (r) =>
      `M${-r * Math.SQRT1_2} ${-r * Math.SQRT1_2}A${r} ${r} 0 0 1 ${r * Math.SQRT1_2} ${-r * Math.SQRT1_2}`
  ),
  wedge: `M0 0L${-0.3 * Math.SQRT1_2} ${-0.3 * Math.SQRT1_2}A0.3 0.3 0 0 1 ${0.3 * Math.SQRT1_2} ${-0.3 * Math.SQRT1_2}Z`,
}
