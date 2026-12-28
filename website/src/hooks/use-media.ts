import { useCallback, useSyncExternalStore } from "react"

/** False on the server and during the first render. */
export function useMedia(query: string): boolean {
  const subscribe = useCallback(
    (update: () => void) => {
      const list = matchMedia(query)
      list.addEventListener("change", update)
      return () => list.removeEventListener("change", update)
    },
    [query]
  )
  return useSyncExternalStore(
    subscribe,
    () => matchMedia(query).matches,
    () => false
  )
}

export const useStill = () => useMedia("(prefers-reduced-motion: reduce)")
