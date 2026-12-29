import { createFileRoute } from "@tanstack/react-router"
import { ArrowDownToLineIcon, CheckIcon, CopyIcon } from "lucide-react"
import { PageHead } from "@/components/site/page-head"
import { Button, buttonVariants } from "@/components/ui/button"
import { useCopy } from "@/hooks/use-copy"
import { fill, languageOf, useLanguage } from "@/i18n"
import { BINANCE_ID, PAYMENT_CODES } from "@/lib/pictures"
import { pageHead } from "@/lib/site"

export const Route = createFileRoute("/sponsor")({
  head: ({ matches }) => {
    const { locale, t, app } = languageOf(matches)
    return pageHead(locale, app.texts.support, t.meta.sponsor, "/sponsor")
  },
  component: Sponsor,
})

/** The same channels as in the app: two codes to scan and an ID for USDT. */
function Sponsor() {
  const { locale, t, app } = useLanguage()
  const codes = [
    <PaymentCode key="wechat" channel="wechat" name={app.texts.wechat} />,
    <PaymentCode key="alipay" channel="alipay" name={app.texts.alipay} />,
  ]
  return (
    <>
      <PageHead title={app.texts.support}>
        <p className="max-w-[38rem] text-lead text-muted-foreground">
          {t.sponsor.lead}
        </p>
      </PageHead>
      <div className="relative z-10 bg-background">
        <div className="wrap flex flex-col gap-8 pb-28">
          <div className="grid grid-cols-[minmax(0,1fr)] gap-5 md:grid-cols-3">
            {/* Hardly anyone outside of China can pay with the codes, so there the ID comes first. */}
            {locale === "zh"
              ? [...codes, <Binance key="usdt" />]
              : [<Binance key="usdt" />, ...codes]}
          </div>
          <p className="max-w-[42rem] leading-7 text-muted-foreground">
            {t.sponsor.phone}
          </p>
        </div>
      </div>
    </>
  )
}

const card =
  "squircle flex flex-col items-center gap-5 rounded-[1.75rem] bg-card p-6 text-center ring-1 ring-border"

function PaymentCode({
  channel,
  name,
}: {
  channel: keyof typeof PAYMENT_CODES
  name: string
}) {
  const { t } = useLanguage()
  const code = PAYMENT_CODES[channel]
  return (
    <section aria-labelledby={channel} className={card}>
      <h2 id={channel} className="text-heading font-bold">
        {name}
      </h2>
      <img
        src={code.url}
        alt={fill(t.sponsor.code, { name })}
        width={code.width}
        height={code.height}
        className="h-auto w-full max-w-[17rem] rounded-2xl ring-1 ring-border"
      />
      <a
        href={code.url}
        download={code.file}
        className={buttonVariants({
          size: "xl",
          variant: "secondary",
          className: "mt-auto",
        })}
      >
        <ArrowDownToLineIcon data-icon="inline-start" />
        {t.sponsor.save}
      </a>
    </section>
  )
}

function Binance() {
  const { app } = useLanguage()
  const { copied, copy } = useCopy(BINANCE_ID)
  return (
    <section aria-labelledby="usdt" className={card}>
      <h2 id="usdt" className="text-heading font-bold">
        USDT
      </h2>
      <div className="flex flex-1 flex-col items-center justify-center gap-3 py-4">
        <span className="text-sm text-muted-foreground">
          {app.texts.binanceId}
        </span>
        <span
          dir="ltr"
          className="font-heading text-[clamp(1.75rem,1.2rem+1.6vw,2.5rem)] leading-tight font-bold select-all"
        >
          {BINANCE_ID}
        </span>
        <p className="max-w-[18rem] text-sm leading-6 text-muted-foreground">
          {app.texts.binanceSteps}
        </p>
      </div>
      <Button
        size="xl"
        variant="secondary"
        onClick={() => void copy()}
        className="mt-auto"
      >
        {copied ? (
          <CheckIcon data-icon="inline-start" />
        ) : (
          <CopyIcon data-icon="inline-start" />
        )}
        <span aria-live="polite">
          {copied ? app.texts.binanceCopied : app.texts.copyBinance}
        </span>
      </Button>
    </section>
  )
}
