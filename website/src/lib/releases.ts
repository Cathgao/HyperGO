import { queryOptions } from "@tanstack/react-query"
import snapshot from "@/data/releases.json"

export const REPO = "EggFine/HyperGO"
export const REPO_URL = `https://github.com/${REPO}`
export const RELEASES_URL = `https://api.github.com/repos/${REPO}/releases?per_page=30`

export type Release = {
  tag: string
  name: string
  /** "1.6.0" */
  version: string
  date: string
  preview: boolean
  notes: string
  url: string
  apk: { name: string; size: number; url: string; sha256: string } | null
}

type GitHubRelease = {
  tag_name: string
  name: string | null
  published_at: string
  prerelease: boolean
  body: string | null
  html_url: string
  assets: {
    name: string
    size: number
    browser_download_url: string
    digest?: string | null
  }[]
}

export function toRelease(raw: GitHubRelease): Release {
  const apk = raw.assets.find((one) => one.name.endsWith(".apk"))
  const body = (raw.body ?? "").replaceAll("\r\n", "\n")
  return {
    tag: raw.tag_name,
    name: raw.name || raw.tag_name,
    version: raw.tag_name.match(/\d+\.\d+\.\d+/)?.[0] ?? raw.tag_name,
    date: raw.published_at,
    preview: raw.prerelease,
    // Downloads and checksums have their own place on the site.
    notes: body
      .split(/^## (?:下载与校验|下载|What's Changed|New Contributors)\s*$/m)[0]
      .replace(/^\*\*Full Changelog\*\*.*$/m, "")
      .trim(),
    url: raw.html_url,
    apk: apk
      ? {
          name: apk.name,
          size: apk.size,
          url: apk.browser_download_url,
          sha256:
            apk.digest?.replace("sha256:", "") ??
            body.match(/\b[0-9a-f]{64}\b/)?.[0] ??
            "",
        }
      : null,
  }
}

/** GitHub may be slow or out of reach, so the stored releases are there from the start. */
export const releasesQuery = queryOptions({
  queryKey: ["releases"],
  queryFn: async ({ signal }): Promise<Release[]> => {
    const response = await fetch(RELEASES_URL, {
      signal,
      headers: { accept: "application/vnd.github+json" },
    })
    if (!response.ok) throw new Error(`GitHub ${response.status}`)
    const releases = ((await response.json()) as GitHubRelease[]).map(toRelease)
    return releases.length ? releases : snapshot
  },
  initialData: snapshot,
  // Old enough to be fetched again right after the page has loaded.
  initialDataUpdatedAt: 0,
  staleTime: 10 * 60_000,
  retry: 1,
})
