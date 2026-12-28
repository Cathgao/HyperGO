import { Link } from "@tanstack/react-router"
import { ChevronRightIcon } from "lucide-react"
import { fill, useLanguage } from "@/i18n"

/** The way into the list of features, as large as the categories deserve. */
export function More() {
  const { t, app } = useLanguage()
  return (
    <section
      aria-labelledby="more-title"
      className="wrap py-[clamp(5rem,12vw,10rem)]"
    >
      <div className="grid grid-cols-[minmax(0,1fr)] gap-10 lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)] lg:gap-16">
        <div className="flex flex-col items-start gap-4 lg:sticky lg:top-[calc(var(--bar-space)+3rem)] lg:self-start">
          <h2 id="more-title" className="display-type text-title">
            {fill(t.more.title, {
              count: Math.floor(app.settings / 100) * 100,
            })}
          </h2>
          <p className="max-w-[28rem] text-lead text-muted-foreground">
            {fill(t.more.lead, {
              categories: app.categories.length,
              pages: app.pages,
            })}
          </p>
        </div>
        <ul className="border-t">
          {app.categories.map((category) => (
            <li key={category.id} className="border-b">
              <Link
                to="/features"
                search={{ c: category.id }}
                className="group flex min-h-20 items-center gap-4 rounded-lg py-4 outline-offset-4 transition-[padding] duration-300 ease-glass hover:ps-3"
              >
                <span className="flex min-w-0 flex-1 flex-col gap-1">
                  <span className="font-heading text-heading font-bold">
                    {category.title}
                  </span>
                  <span className="text-sm text-muted-foreground sm:text-base">
                    {category.summary}
                  </span>
                </span>
                <ChevronRightIcon className="size-6 shrink-0 text-muted-foreground transition-transform duration-300 ease-glass group-hover:translate-x-1.5 group-hover:text-foreground rtl:rotate-180 rtl:group-hover:-translate-x-1.5" />
              </Link>
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}
