import { change, THEME_KEY, useSetting } from "@/lib/store"
import { useMedia } from "@/hooks/use-media"

export const BAR_COLORS = { light: "#eff5f7", dark: "#03090c" }

/** Runs before the first paint, see __root.tsx. */
export const themeScript = `try{var t=localStorage.getItem("${THEME_KEY}");if(t==="light"||t==="dark")document.documentElement.classList.add(t)}catch(e){}`

export function useTheme() {
  const chosen = useSetting("theme")
  const system = useMedia("(prefers-color-scheme: dark)") ? "dark" : "light"
  const theme = chosen ?? system

  const toggle = () => {
    const next = theme === "dark" ? "light" : "dark"
    // Back to what the system wants is no choice of its own: the site follows the system again.
    const stored = next === system ? null : next
    const root = document.documentElement
    root.classList.remove("light", "dark")
    if (stored) root.classList.add(stored)
    try {
      if (stored) localStorage.setItem(THEME_KEY, stored)
      else localStorage.removeItem(THEME_KEY)
    } catch {
      // The choice lasts as long as the page.
    }
    change({ theme: stored })
  }
  return { theme, toggle } as const
}
