import { createFileRoute, Link } from "@tanstack/react-router"
import { PageHead } from "@/components/site/page-head"
import {
  Accordion,
  AccordionContent,
  AccordionItem,
  AccordionTrigger,
} from "@/components/ui/accordion"
import { buttonVariants } from "@/components/ui/button"
import { languageOf, Linked, useLanguage } from "@/i18n"
import { LINKS, pageHead } from "@/lib/site"

export const Route = createFileRoute("/help")({
  head: ({ matches }) => {
    const { locale, t } = languageOf(matches)
    return pageHead(locale, t.nav.help, t.meta.help, "/help")
  },
  component: Help,
})

function Help() {
  const { t, app } = useLanguage()
  const { help } = t
  const paragraphs = (texts: string[]) =>
    texts.map((text) => <p key={text}>{text}</p>)
  const questions = [
    {
      id: "no-effect",
      question: help.effect,
      answer: paragraphs(help.effectAnswer),
    },
    { id: "crash", question: help.crash, answer: paragraphs(help.crashAnswer) },
    { id: "share", question: help.share, answer: paragraphs(help.shareAnswer) },
    {
      id: "restore",
      question: help.restore,
      answer: paragraphs(help.restoreAnswer),
    },
    {
      id: "network",
      question: help.network,
      answer: help.networkAnswer.map((text) => (
        <p key={text}>
          <Linked
            text={text}
            link={(words) => <a href={LINKS.extras}>{words}</a>}
          />
        </p>
      )),
    },
    {
      id: "uninstall",
      question: help.uninstall,
      answer: paragraphs(help.uninstallAnswer),
    },
    {
      id: "canary",
      question: help.canary,
      answer: paragraphs(help.canaryAnswer),
    },
    {
      id: "build",
      question: help.build,
      answer: (
        <>
          <p>{help.buildAnswer}</p>
          <pre
            dir="ltr"
            tabIndex={0}
            aria-label={help.buildCommand}
            className="overflow-x-auto rounded-2xl bg-muted px-4 py-3 font-mono text-sm"
          >
            ./gradlew assembleDebug
          </pre>
          <p className="mt-4">{help.buildNote}</p>
        </>
      ),
    },
  ]

  return (
    <>
      <PageHead title={help.title}>
        <p className="max-w-[38rem] text-lead text-muted-foreground">
          {help.lead}
        </p>
      </PageHead>
      <div className="relative z-10 bg-background">
        <div className="wrap grid grid-cols-[minmax(0,1fr)] gap-12 pb-28 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)] lg:gap-16">
          <section aria-labelledby="questions">
            <h2 id="questions" className="sr-only">
              {help.questions}
            </h2>
            <Accordion
              multiple
              hiddenUntilFound
              defaultValue={["no-effect"]}
              className="rounded-[1.75rem] border-0 bg-card ring-1 ring-border squircle"
            >
              {questions.map((one) => (
                <AccordionItem
                  key={one.id}
                  value={one.id}
                  id={one.id}
                  className="data-open:bg-transparent"
                >
                  <AccordionTrigger className="items-center px-5 py-5 text-base font-semibold hover:no-underline sm:px-7 sm:text-lg">
                    {one.question}
                  </AccordionTrigger>
                  <AccordionContent className="max-w-[42rem] pb-6 text-[0.9375rem] leading-7 text-muted-foreground sm:px-3">
                    {one.answer}
                  </AccordionContent>
                </AccordionItem>
              ))}
            </Accordion>
          </section>

          <aside className="flex flex-col items-start gap-4 lg:sticky lg:top-[calc(var(--bar-space)+2rem)] lg:self-start">
            <h2 className="text-heading font-bold">{help.report}</h2>
            <p className="leading-7 text-muted-foreground">{help.reportNote}</p>
            <a href={LINKS.issues} className={buttonVariants({ size: "xl" })}>
              {help.toGitHub}
            </a>
            <p className="pt-2 text-sm leading-6 text-muted-foreground">
              <Linked
                text={help.notInstalled}
                link={(words) => (
                  <Link
                    to="/download"
                    hash="steps"
                    className="underline decoration-ring/50 underline-offset-4 hover:decoration-ring"
                  >
                    {words}
                  </Link>
                )}
              />
            </p>
            <div className="mt-4 flex flex-col items-start gap-4 border-t pt-8">
              <h2 className="text-heading font-bold">{app.texts.support}</h2>
              <p className="leading-7 text-muted-foreground">
                {t.sponsor.lead}
              </p>
              <Link
                to="/sponsor"
                className={buttonVariants({ size: "xl", variant: "outline" })}
              >
                {t.sponsor.how}
              </Link>
            </div>
          </aside>
        </div>
      </div>
    </>
  )
}
