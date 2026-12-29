import { Link } from "@tanstack/react-router"
import { cn } from "cn"
import { useLanguageLinks } from "@/hooks/use-language-links"
import { useLanguage } from "@/i18n"
import { LINKS, NAV } from "@/lib/site"

const item =
  "inline-flex min-h-8 items-center text-muted-foreground transition-colors hover:text-foreground coarse:min-h-11 coarse:min-w-11"

export function Footer() {
  const { locale, t } = useLanguage()
  const languages = useLanguageLinks()
  return (
    <footer className="relative z-10 border-t bg-background pb-[env(safe-area-inset-bottom,0px)]">
      <div className="wrap grid grid-cols-2 gap-x-6 gap-y-9 py-12 sm:grid-cols-[1.6fr_1fr_1fr] sm:py-16">
        <div className="col-span-2 flex flex-col gap-4 sm:col-span-1">
          <span className="flex items-center gap-3">
            <img
              src="/logo.webp"
              alt=""
              width={512}
              height={512}
              loading="lazy"
              className="size-10"
            />
            <span className="text-lg font-bold font-stretch-110%">HyperGO</span>
          </span>
          <p className="max-w-[26rem] text-sm leading-6 text-muted-foreground">
            {t.footer.note}
          </p>
        </div>
        <nav aria-label={t.footer.pages}>
          <ul className="flex flex-col text-sm sm:gap-1">
            {[
              ...NAV,
              { to: "/download", name: "download" } as const,
              { to: "/sponsor", name: "sponsor" } as const,
            ].map((one) => (
              <li key={one.to}>
                <Link to={one.to} className={item}>
                  {t.nav[one.name]}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
        <nav aria-label={t.footer.links}>
          <ul className="flex flex-col text-sm sm:gap-1">
            {(["repo", "modules", "issues", "license"] as const).map((one) => (
              <li key={one}>
                <a href={LINKS[one]} className={item}>
                  {t.footer[one]}
                </a>
              </li>
            ))}
          </ul>
        </nav>
        <nav
          aria-label={t.language.choose}
          className="col-span-2 border-t pt-6 sm:col-span-3"
        >
          <ul className="flex flex-wrap gap-x-6 text-sm">
            {languages.map((one) => (
              <li key={one.locale}>
                <a
                  {...one.props}
                  aria-current={one.locale === locale ? "true" : undefined}
                  className={cn(
                    item,
                    one.locale === locale && "font-semibold text-foreground"
                  )}
                >
                  {one.name}
                </a>
              </li>
            ))}
          </ul>
        </nav>
      </div>
    </footer>
  )
}
