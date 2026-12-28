import { useRef } from "react"
import { gsap, MOTION, useGSAP } from "@/lib/gsap"
import { LINKS } from "@/lib/site"
import { Linked, useLanguage } from "@/i18n"

/** What happens when something goes wrong: three strikes, then that feature is out. */
export function Guard() {
  const scope = useRef<HTMLElement>(null)
  const { t } = useLanguage()
  const steps = [
    { title: t.guard.first, note: t.guard.firstNote },
    { title: t.guard.second, note: t.guard.secondNote },
    { title: t.guard.third, note: t.guard.thirdNote },
  ]
  useGSAP(
    () => {
      const media = gsap.matchMedia()
      media.add(MOTION, () => {
        const timeline = gsap.timeline({
          scrollTrigger: { trigger: "[data-steps]", start: "top 72%" },
          defaults: { ease: "power3.out" },
        })
        gsap.utils.toArray<HTMLElement>("[data-step]").forEach((step, i) => {
          const isLast = i === steps.length - 1
          timeline
            .from(
              step.querySelector("[data-dot]"),
              { scale: 0, duration: 0.5, ease: "back.out(2.2)" },
              i * 0.55
            )
            .from(
              step.querySelector("[data-words]"),
              {
                autoAlpha: 0,
                x: getComputedStyle(step).direction === "rtl" ? 14 : -14,
                duration: 0.5,
              },
              "<0.05"
            )
          if (!isLast)
            timeline.from(
              step.querySelector("[data-line]"),
              {
                scaleY: 0,
                scaleX: 0,
                transformOrigin:
                  getComputedStyle(step).direction === "rtl" ? "100% 0" : "0 0",
                duration: 0.45,
                ease: "none",
              },
              "<0.2"
            )
        })
      })
    },
    { scope }
  )

  return (
    <section
      ref={scope}
      aria-labelledby="guard-title"
      className="wrap py-[clamp(5rem,12vw,10rem)]"
    >
      <div className="flex flex-col gap-3 sm:gap-4">
        <h2 id="guard-title" className="display-type text-title">
          {t.guard.title}
        </h2>
        <p className="max-w-[36rem] text-lead text-muted-foreground">
          {t.guard.lead}
        </p>
      </div>

      <ol data-steps className="mt-10 flex flex-col sm:mt-16 md:flex-row">
        {steps.map((step, i) => {
          const isLast = i === steps.length - 1
          return (
            <li
              key={step.title}
              data-step
              className="relative flex gap-5 pb-9 last:pb-0 md:flex-1 md:flex-col md:pe-8 md:pb-0"
            >
              {!isLast && (
                <span
                  data-line
                  aria-hidden
                  className="absolute start-[0.8125rem] top-7 bottom-0 w-0.5 bg-border md:start-7 md:end-0 md:top-[0.8125rem] md:bottom-auto md:h-0.5 md:w-auto"
                />
              )}
              <span
                data-dot
                aria-hidden
                className={
                  isLast
                    ? "relative flex size-7 shrink-0 items-center justify-center gap-1 rounded-full bg-[#e08a1f] before:h-3 before:w-1 before:rounded-full before:bg-white after:h-3 after:w-1 after:rounded-full after:bg-white"
                    : "relative m-1.5 size-4 shrink-0 rounded-full bg-[#e08a1f] md:mx-1.5"
                }
              />
              <div data-words className="flex flex-col gap-1">
                <h3 className="text-heading font-bold">{step.title}</h3>
                <p className="max-w-[18rem] leading-7 text-muted-foreground">
                  {step.note}
                </p>
              </div>
            </li>
          )
        })}
      </ol>

      <dl className="mt-14 grid gap-x-12 gap-y-8 border-t pt-10 sm:mt-20 md:grid-cols-3">
        <Fact title={t.guard.pause}>{t.guard.pauseNote}</Fact>
        <Fact title={t.guard.record}>{t.guard.recordNote}</Fact>
        <Fact title={t.guard.open}>
          <Linked
            text={t.guard.openNote}
            link={(words) => (
              <a
                href={LINKS.repo}
                className="underline decoration-ring/50 underline-offset-4 hover:decoration-ring"
              >
                {words}
              </a>
            )}
          />
        </Fact>
      </dl>
    </section>
  )
}

function Fact({
  title,
  children,
}: {
  title: string
  children: React.ReactNode
}) {
  return (
    <div className="flex flex-col gap-2">
      <dt className="font-heading text-lg font-bold">{title}</dt>
      <dd className="leading-7 text-muted-foreground">{children}</dd>
    </div>
  )
}
