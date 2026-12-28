import { useQuery } from "@tanstack/react-query"
import { releasesQuery } from "@/lib/releases"

export const useReleases = () => useQuery(releasesQuery)

export function useLatestRelease() {
  const { data } = useReleases()
  return data[0]
}
