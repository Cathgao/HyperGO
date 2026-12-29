// Stores the published releases in src/data/releases.json. The site shows them at once and asks GitHub for newer ones later.
// Usage: bun run sync:releases
import type { Release } from "../src/lib/releases"
import { RELEASES_URL, toRelease } from "../src/lib/releases"

const response = await fetch(RELEASES_URL, {
  headers: { accept: "application/vnd.github+json" },
})
if (!response.ok) throw Error(`GitHub answered ${response.status}`)
const releases: Release[] = (
  (await response.json()) as Parameters<typeof toRelease>[0][]
).map(toRelease)
await Bun.write(
  "src/data/releases.json",
  JSON.stringify(releases, null, 1) + "\n"
)
console.log(releases.map((one) => one.name).join(", "))
Bun.spawnSync(["bunx", "prettier", "--write", "src/data/releases.json"])
