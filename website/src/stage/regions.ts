import type { Mark } from "./marks"

/** Where the light and its graphic are inside a region of the page. Lengths are parts of the region unless noted. */
export type Pose = {
  mark: Mark
  /** The middle of the graphic. */
  x: number
  y: number
  /** What the shaders measure in, in CSS pixels: the width of a phone screen in the app. */
  unit: number
  /** Clockwise, in degrees. At 90 the arrows point down. */
  roll: number
  /** 0 hides the graphic and leaves the light. */
  show: number
  /** Where the light begins to blend into the page, and where it is gone. */
  fade: [number, number]
  /** In dark mode the light stays right of the first two and above the last two, in units from the graphic. */
  quiet: [number, number, number, number]
  /** Shows a version number in place of the arrows. */
  version?: string
}

export type Region = {
  element: HTMLElement
  pose: (width: number, height: number) => Pose
  /** Keeps its mark whatever the switch of the site says. */
  fixed?: boolean
}

/** Every part of the page that is transparent and lets the light through. */
export const regions = new Set<Region>()

export type StageInput = {
  dark: boolean
  active: boolean
  still: boolean
  /** Text runs from right to left. As in the app, the light is mirrored then, but not a version number. */
  rtl: boolean
}
