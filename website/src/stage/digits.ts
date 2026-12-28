import {
  DataTexture,
  DataUtils,
  HalfFloatType,
  LinearFilter,
  RedFormat,
} from "three"

/**
 * The digits the app draws its version number with, as distances to the middle of their strokes. The app works them out
 * for every pixel; on the web that takes some graphics drivers seconds to compile, so they are measured once in here.
 */
export const CELL = { width: 56, height: 72, x: 0.7, y: 0.9 }

type Point = readonly [number, number]
const { abs, atan2, cos, hypot, min, sin, PI } = Math

function seg(x: number, y: number, [ax, ay]: Point, [bx, by]: Point) {
  const vx = bx - ax
  const vy = by - ay
  const t = Math.max(
    0,
    Math.min(1, ((x - ax) * vx + (y - ay) * vy) / (vx * vx + vy * vy))
  )
  return hypot(x - ax - vx * t, y - ay - vy * t)
}
function arc(x: number, y: number, r: number, middle: number, reach: number) {
  const a =
    ((((atan2(y, x) - middle + PI) % (2 * PI)) + 2 * PI) % (2 * PI)) - PI
  if (abs(a) < reach) return abs(hypot(x, y) - r)
  const end = (at: number) => hypot(x - r * cos(at), y - r * sin(at))
  return min(end(middle + reach), end(middle - reach))
}
const ring = (x: number, y: number, r: number) => abs(hypot(x, y) - r)
const six = (x: number, y: number) =>
  min(ring(x, y - 0.24, 0.26), seg(x, y, [0.12, -0.5], [-0.226, 0.112]))

// A digit is one unit tall, with y pointing down.
const DIGITS: ((x: number, y: number) => number)[] = [
  (x, y) => abs(seg(x, y, [0, -0.24], [0, 0.24]) - 0.26),
  (x, y) =>
    min(
      seg(x, y, [0.075, -0.5], [0.075, 0.5]),
      seg(x, y, [0.075, -0.5], [-0.135, -0.325])
    ),
  (x, y) =>
    min(
      arc(x, y + 0.24, 0.26, -1.2217, 1.9199),
      seg(x, y, [0.199, -0.073], [-0.255, 0.5]),
      seg(x, y, [-0.255, 0.5], [0.265, 0.5])
    ),
  (x, y) =>
    min(
      arc(x, y + 0.26, 0.24, -0.62, 2.19),
      arc(x, y - 0.24, 0.26, 0.62, 2.19)
    ),
  (x, y) =>
    min(
      seg(x, y, [0.095, -0.5], [-0.275, 0.2]),
      seg(x, y, [-0.275, 0.2], [0.275, 0.2]),
      seg(x, y, [0.095, -0.5], [0.095, 0.5])
    ),
  (x, y) =>
    min(
      seg(x, y, [0.215, -0.5], [-0.165, -0.5]),
      seg(x, y, [-0.165, -0.5], [-0.2, 0]),
      arc(x + 0.01, y - 0.215, 0.285, 0.1525, 2.4475)
    ),
  six,
  (x, y) =>
    min(
      seg(x, y, [-0.255, -0.5], [0.255, -0.5]),
      seg(x, y, [0.255, -0.5], [-0.06, 0.5])
    ),
  (x, y) => min(ring(x, y + 0.265, 0.235), ring(x, y - 0.235, 0.265)),
  (x, y) => six(-x, -y),
]

/** All ten digits next to each other. */
export function digitAtlas(): DataTexture {
  const { width, height } = CELL
  const data = new Uint16Array(width * height * DIGITS.length)
  DIGITS.forEach((distance, digit) => {
    for (let row = 0; row < height; row++) {
      for (let column = 0; column < width; column++) {
        const x = ((column + 0.5) / width) * 2 * CELL.x - CELL.x
        const y = ((row + 0.5) / height) * 2 * CELL.y - CELL.y
        data[(row * DIGITS.length + digit) * width + column] =
          DataUtils.toHalfFloat(distance(x, y))
      }
    }
  })
  const texture = new DataTexture(
    data,
    width * DIGITS.length,
    height,
    RedFormat,
    HalfFloatType
  )
  texture.minFilter = texture.magFilter = LinearFilter
  texture.needsUpdate = true
  return texture
}
