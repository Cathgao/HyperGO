import { createFileRoute, Link } from "@tanstack/react-router"
import { cn } from "cn"
import { ArrowDownToLineIcon, TriangleAlertIcon } from "lucide-react"
import { Verify } from "@/components/download/verify"
import { LightRegion } from "@/components/site/light"
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert"
import { buttonVariants } from "@/components/ui/button"
import { useReleases } from "@/hooks/use-releases"
import { Released } from "@/components/site/released"
import { languageOf, Linked, useLanguage } from "@/i18n"
import { LINKS, pageHead } from "@/lib/site"
import type { Pose } from "@/stage/regions"

export const Route = createFileRoute("/download")({
  head: ({ matches }) => {
    const { locale, t } = languageOf(matches)
    return pageHead(locale, t.download.title, t.meta.download, "/download")
  },
  component: Download,
})

function pose(width: number, height: number): Pose {
  if (width > height * 1.02) {
    return {
      mark: "go",
      x: width > 1100 ? 0.74 : 0.78,
      y: 0.5,
      unit: Math.min(height * 1.15, width * 0.8),
      roll: 90,
      show: 1,
      fade: [0.78, 1],
      quiet: [-0.42, 0.08, 0.3, 0.8],
    }
  }
  // The text begins 48svh below the bar.
  const screen = Math.min(height, innerHeight)
  return {
    mark: "go",
    x: 0.5,
    y: (58 + screen * 0.24) / height,
    unit: Math.min(width * 1.3, screen * 0.72),
    roll: 90,
    show: 1,
    fade: [(screen * 0.42) / height, (screen * 0.8) / height],
    quiet: [-3, -2, 0.16, 0.6],
  }
}

function Download() {
  const { data: releases } = useReleases()
  const latest = releases[0]
  const { t } = useLanguage()
  const needs = [
    [t.download.system, "HyperOS 4", t.download.systemNote],
    [t.download.processor, "arm64-v8a", t.download.processorNote],
    [t.download.framework, "LSPosed", t.download.frameworkNote],
  ]
  const steps = [
    [t.download.install, t.download.installNote],
    [t.download.reboot, t.download.rebootNote],
    [t.download.enable, t.download.enableNote],
  ]
  return (
    <>
      <LightRegion
        pose={pose}
        className="relative flex min-h-[max(38rem,92svh)] flex-col landscape:short:min-h-[24rem]"
      >
        <div className="wrap flex flex-1 flex-col justify-end gap-6 pt-[calc(var(--bar-space)+48svh)] pb-12 landscape:justify-center landscape:pt-(--bar-space) landscape:pb-16 landscape:short:gap-4 landscape:short:pb-4">
          <h1 className="display-type text-display landscape:short:text-[2.5rem]">
            {latest.name.replace(/ [\d.]+$/, "")}
            <br className="portrait:hidden" /> {latest.version}
          </h1>
          <p className="text-lead text-muted-foreground landscape:short:text-sm">
            <Released release={latest} />
          </p>
          <div className="flex flex-wrap gap-2.5 sm:gap-3">
            <a
              href={latest.apk?.url ?? latest.url}
              className={cn(buttonVariants({ size: "xl" }), "max-sm:px-5")}
            >
              <ArrowDownToLineIcon data-icon="inline-start" />
              {t.download.apk}
            </a>
            <Link
              to="/changelog"
              className={cn(
                buttonVariants({ size: "xl", variant: "outline" }),
                "max-sm:px-5"
              )}
            >
              {t.download.changes}
            </Link>
          </div>
          <p className="max-w-[27rem] text-sm leading-6 text-muted-foreground landscape:max-w-[min(27rem,46vw)]">
            <Linked
              text={t.download.source}
              link={(words) => (
                <a
                  href={LINKS.modules}
                  className="underline decoration-ring/50 underline-offset-4 hover:decoration-ring"
                >
                  {words}
                </a>
              )}
            />
          </p>
        </div>
      </LightRegion>

      <div className="relative z-10 rounded-t-[clamp(1.75rem,4vw,3.5rem)] bg-background shadow-[0_0_0_1px_var(--border)] squircle">
        <div className="wrap flex flex-col gap-[clamp(4rem,9vw,7.5rem)] py-[clamp(4rem,9vw,7.5rem)]">
          <section
            aria-labelledby="needs"
            className="grid grid-cols-[minmax(0,1fr)] gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,2fr)] lg:gap-16"
          >
            <h2 id="needs" className="display-type text-heading sm:text-[2rem]">
              {t.download.needs}
            </h2>
            <dl className="border-t">
              {needs.map(([name, value, note]) => (
                <div
                  key={name}
                  className="grid grid-cols-[4.5rem_1fr] items-baseline gap-x-4 gap-y-1 border-b py-5 sm:grid-cols-[7rem_13rem_1fr]"
                >
                  <dt className="text-muted-foreground">{name}</dt>
                  <dd className="font-heading text-xl font-bold">{value}</dd>
                  <dd className="text-muted-foreground max-sm:col-start-2">
                    {note}
                  </dd>
                </div>
              ))}
            </dl>
          </section>

          <section
            aria-labelledby="steps"
            className="grid grid-cols-[minmax(0,1fr)] gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,2fr)] lg:gap-16"
          >
            <h2 id="steps" className="display-type text-heading sm:text-[2rem]">
              {t.download.steps}
            </h2>
            <ol className="flex flex-col gap-9">
              {steps.map(([title, text], i) => (
                <li
                  key={title}
                  className="grid grid-cols-[2.75rem_1fr] gap-x-4 sm:grid-cols-[4.5rem_1fr]"
                >
                  <span
                    aria-hidden
                    className="font-heading text-4xl leading-none font-bold text-far sm:text-5xl"
                  >
                    {i + 1}
                  </span>
                  <div className="flex flex-col gap-1.5">
                    <h3 className="text-xl font-bold">{title}</h3>
                    <p className="max-w-[34rem] leading-7 text-muted-foreground">
                      {text}
                    </p>
                  </div>
                </li>
              ))}
            </ol>
          </section>

          <section
            aria-labelledby="verify"
            className="grid grid-cols-[minmax(0,1fr)] gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,2fr)] lg:gap-16"
          >
            <div className="flex flex-col gap-3">
              <h2
                id="verify"
                className="display-type text-heading sm:text-[2rem]"
              >
                {t.download.verify}
              </h2>
              <p className="max-w-[24rem] leading-7 text-muted-foreground">
                {t.download.verifyNote}
              </p>
            </div>
            <Verify releases={releases} />
          </section>

          <Alert className="rounded-[1.75rem] border-0 bg-muted px-5 py-5 squircle sm:px-7 sm:py-6">
            <TriangleAlertIcon className="text-[#d07c12]" />
            <AlertTitle className="text-base font-semibold">
              {t.download.warning}
            </AlertTitle>
            <AlertDescription className="text-[0.9375rem] leading-7">
              {t.download.warningNote}
            </AlertDescription>
          </Alert>
        </div>
      </div>
    </>
  )
}
