/** The marks the app shows for its status, all made of the same four arms: two hinges with two arms each. */
export type Mark = "go" | "paused" | "off" | "warn"

export type Arm = {
  /** The hinge. y points down, as in the shaders. */
  x: number
  y: number
  /** In degrees, 0 to the right, clockwise. */
  angle: number
  length: number
}

const pair = (
  x: number,
  y: number,
  upper: number,
  lower: number,
  length: number
): Arm[] => [
  { x, y, angle: upper, length },
  { x, y, angle: lower, length },
]
const ARROW = 0.17 * Math.SQRT2
const CROSS = 0.16 * Math.SQRT2

export const MARKS: Record<Mark, Arm[]> = {
  go: [
    ...pair(-0.055, 0, -135, 135, ARROW),
    ...pair(0.175, 0, -135, 135, ARROW),
  ],
  paused: [
    ...pair(-0.105, 0, -90, 90, 0.175),
    ...pair(0.105, 0, -90, 90, 0.175),
  ],
  off: [...pair(0, 0, -135, 135, CROSS), ...pair(0, 0, -45, 45, CROSS)],
  warn: [...pair(0, -0.0875, -90, 90, 0.1075), ...pair(0, 0.195, -90, 90, 0)],
}

/** Half the width of an arm. */
export const THICKNESS = 0.066
