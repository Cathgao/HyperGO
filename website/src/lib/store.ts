import { Store, useStore } from "@tanstack/react-store"
import type { FusedPreset } from "@/lib/fused-icon"

/** What the visitor changed on this site. It works like the module: everything can be switched on its own. */
export type SiteSettings = {
  /** HyperGO itself. Off, the bar at the top looks like it does without the module. */
  active: boolean
  fused: FusedPreset
  /** Keep the island in view. */
  island: boolean
  /** In percent. */
  islandSize: number
  theme: "light" | "dark" | null
}

export type Activity =
  { kind: "download"; progress: number } | { kind: "music" } | null

const KEY = "hypergo-site"
export const THEME_KEY = "hypergo-theme"

export const settings = new Store<SiteSettings>({
  active: true,
  fused: "pill",
  island: true,
  islandSize: 100,
  theme: null,
})
/** What the island shows at the moment. */
export const activity = new Store<Activity>(null)
/** The one-handed mode of the whole page. */
export const smallScreen = new Store<"left" | "right" | null>(null)

export const change = (part: Partial<SiteSettings>) =>
  settings.setState((old) => ({ ...old, ...part }))
export const useSetting = <T extends keyof SiteSettings>(
  key: T
): SiteSettings[T] => useStore(settings, (all) => all[key])

/** After the first render, because the page arrives as static HTML with the usual settings. */
export function restoreSettings() {
  try {
    const { fused, island, islandSize } = JSON.parse(
      localStorage.getItem(KEY) ?? "{}"
    ) as Partial<SiteSettings>
    const theme = localStorage.getItem(THEME_KEY)
    change({
      ...(fused ? { fused } : {}),
      ...(typeof island === "boolean" ? { island } : {}),
      ...(typeof islandSize === "number" ? { islandSize } : {}),
      theme: theme === "light" || theme === "dark" ? theme : null,
    })
  } catch {
    // Without storage the settings last as long as the page.
  }
  const subscription = settings.subscribe(() => {
    const { fused, island, islandSize } = settings.state
    try {
      localStorage.setItem(KEY, JSON.stringify({ fused, island, islandSize }))
    } catch {
      // As above.
    }
  })
  return () => subscription.unsubscribe()
}
