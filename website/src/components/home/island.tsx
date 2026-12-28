import { useEffect } from "react"
import { useStore } from "@tanstack/react-store"
import { PauseIcon, PlayIcon } from "lucide-react"
import { SettingCard, SettingRow } from "@/components/site/setting-row"
import { Button } from "@/components/ui/button"
import { Slider } from "@/components/ui/slider"
import { Switch } from "@/components/ui/switch"
import { Lines, useLanguage } from "@/i18n"
import { activity, change, useSetting } from "@/lib/store"

/** The island of this page is its navigation, so the settings can be tried out on it. */
export function IslandSettings() {
  const always = useSetting("island")
  const size = useSetting("islandSize")
  const active = useSetting("active")
  const now = useStore(activity)
  const { t, app } = useLanguage()
  const isDownloading = now?.kind === "download"

  useEffect(() => {
    if (!isDownloading) return
    const timer = setInterval(() => {
      activity.setState((old) => {
        if (old?.kind !== "download") return old
        return old.progress >= 100
          ? null
          : {
              ...old,
              progress: Math.min(100, old.progress + 4 + Math.random() * 9),
            }
      })
    }, 380)
    return () => clearInterval(timer)
  }, [isDownloading])
  useEffect(() => () => activity.setState(() => null), [])

  return (
    <section
      aria-labelledby="island-title"
      className="wrap grid grid-cols-[minmax(0,1fr)] gap-8 py-[clamp(5rem,12vw,10rem)] lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)] lg:items-center lg:gap-16"
    >
      <div className="flex flex-col gap-3 sm:gap-4">
        <h2 id="island-title" className="display-type text-title">
          <Lines text={t.island.title} />
        </h2>
        <p className="max-w-[30rem] text-lead text-muted-foreground">
          {active ? t.island.lead : t.island.leadPaused}
        </p>
      </div>
      <SettingCard>
        <SettingRow
          title={app.texts.alwaysIsland}
          note={app.texts.alwaysIslandNote}
        >
          <Switch
            checked={always}
            onCheckedChange={(on) => change({ island: on })}
            aria-label={app.texts.alwaysIsland}
          />
        </SettingRow>
        <SettingRow title={app.texts.islandWidth} stacked>
          <Slider
            aria-label={app.texts.islandWidth}
            min={100}
            max={150}
            step={1}
            value={[size]}
            onValueChange={(value) =>
              change({
                islandSize: Array.isArray(value) ? value[0] : (value as number),
              })
            }
            disabled={!always}
          />
          <span className="min-w-14 text-end text-sm text-muted-foreground">
            {size}%
          </span>
        </SettingRow>
        <SettingRow
          title={app.texts.islandProgress}
          note={app.texts.islandProgressNote}
        >
          <Button
            size="lg"
            variant="secondary"
            className="coarse:min-h-11"
            disabled={isDownloading}
            onClick={() =>
              activity.setState(() => ({ kind: "download", progress: 0 }))
            }
          >
            {isDownloading ? t.island.downloading : t.island.simulate}
          </Button>
        </SettingRow>
        <SettingRow
          title={app.texts.islandMedia}
          note={app.texts.islandMediaNote}
        >
          <Button
            size="icon-lg"
            variant="secondary"
            className="coarse:size-11"
            aria-label={now?.kind === "music" ? t.island.stop : t.island.play}
            onClick={() =>
              activity.setState((old) =>
                old?.kind === "music" ? null : { kind: "music" }
              )
            }
          >
            {now?.kind === "music" ? <PauseIcon /> : <PlayIcon />}
          </Button>
        </SettingRow>
      </SettingCard>
    </section>
  )
}
