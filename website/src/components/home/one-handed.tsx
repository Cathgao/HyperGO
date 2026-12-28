import { ArrowDownLeftIcon, ArrowDownRightIcon } from "lucide-react"
import { useStore } from "@tanstack/react-store"
import { Button } from "@/components/ui/button"
import { Lines, useLanguage } from "@/i18n"
import { smallScreen } from "@/lib/store"

/** Does to this page what the module does to the screen of the phone; see small-screen.tsx. */
export function OneHanded() {
  const side = useStore(smallScreen)
  const { t } = useLanguage()
  return (
    <section
      aria-labelledby="small-title"
      className="wrap py-[clamp(5rem,12vw,10rem)]"
    >
      <div className="flex flex-col items-center gap-6 text-center sm:gap-8">
        <h2 id="small-title" className="display-type text-title">
          <Lines text={t.small.title} />
        </h2>
        <p className="max-w-[35rem] text-lead text-muted-foreground">
          {t.small.lead}
        </p>
        {/* The buttons point where they send the page. */}
        <div dir="ltr" className="flex flex-wrap justify-center gap-3">
          <Button
            size="xl"
            onClick={() => smallScreen.setState(() => "left")}
            disabled={side !== null}
          >
            <ArrowDownLeftIcon data-icon="inline-start" />
            {t.small.left}
          </Button>
          <Button
            size="xl"
            onClick={() => smallScreen.setState(() => "right")}
            disabled={side !== null}
          >
            {t.small.right}
            <ArrowDownRightIcon data-icon="inline-end" />
          </Button>
        </div>
      </div>
    </section>
  )
}
