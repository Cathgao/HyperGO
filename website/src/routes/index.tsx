import { createFileRoute } from "@tanstack/react-router"
import { Closing } from "@/components/home/closing"
import { DualRow } from "@/components/home/dual-row"
import { Fusion } from "@/components/home/fusion"
import { Guard } from "@/components/home/guard"
import { Hero } from "@/components/home/hero"
import { IslandSettings } from "@/components/home/island"
import { More } from "@/components/home/more"
import { OneHanded } from "@/components/home/one-handed"
import { Screens } from "@/components/home/screens"
import { languageOf } from "@/i18n"
import { pageHead } from "@/lib/site"

export const Route = createFileRoute("/")({
  head: ({ matches }) => {
    const { locale, t } = languageOf(matches)
    return pageHead(locale, t.meta.home, t.meta.homeDescription, "/")
  },
  component: Home,
})

function Home() {
  return (
    <>
      <Hero />
      <div className="relative z-10 rounded-[clamp(1.75rem,4vw,3.5rem)] bg-background shadow-[0_0_0_1px_var(--border)] squircle">
        <Fusion />
        <DualRow />
        <IslandSettings />
        <OneHanded />
        <Screens />
        <More />
        <Guard />
      </div>
      <Closing />
    </>
  )
}
