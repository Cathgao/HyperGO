import { useDeferredValue, useEffect, useRef, useState } from "react"
import { createFileRoute, Link, useHydrated } from "@tanstack/react-router"
import { cn } from "cn"
import { SearchIcon, XIcon } from "lucide-react"
import { PageHead } from "@/components/site/page-head"
import {
  Accordion,
  AccordionContent,
  AccordionItem,
  AccordionTrigger,
} from "@/components/ui/accordion"
import { buttonVariants } from "@/components/ui/button"
import {
  Empty,
  EmptyContent,
  EmptyDescription,
  EmptyHeader,
  EmptyTitle,
} from "@/components/ui/empty"
import {
  InputGroup,
  InputGroupAddon,
  InputGroupButton,
  InputGroupInput,
} from "@/components/ui/input-group"
import { loadFeatures, releaseName, searchFeatures } from "@/lib/features"
import type { Category, FeaturePage } from "@/lib/features"
import { fill, languageOf, useLanguage } from "@/i18n"
import { LINKS, pageHead } from "@/lib/site"

type FeatureSearch = { q?: string; c?: string }

export const Route = createFileRoute("/features")({
  // What is searched for is in the address, so a result can be sent to someone.
  validateSearch: (search: Record<string, unknown>): FeatureSearch => ({
    ...(typeof search.q === "string" && search.q.trim()
      ? { q: search.q.slice(0, 60) }
      : {}),
    ...(typeof search.c === "string" && /^[a-z-]{2,40}$/.test(search.c)
      ? { c: search.c }
      : {}),
  }),
  loader: async ({ context }) => loadFeatures(context.locale),
  staleTime: Infinity,
  head: ({ matches }) => {
    const { locale, t, app } = languageOf(matches)
    const description = fill(t.meta.features, {
      categories: app.categories.length,
      settings: app.settings,
    })
    return pageHead(locale, t.features.title, description, "/features")
  },
  component: Features,
})

function Features() {
  const search = Route.useSearch()
  const { t, app } = useLanguage()
  const all = withNotes(Route.useLoaderData(), t.features.notes)
  // The page arrives as a file that knows nothing of the address, so the search begins once it has come to life.
  const hydrated = useHydrated()
  const { q = "", c } = hydrated ? search : {}
  const navigate = Route.useNavigate()
  const [text, setText] = useState(q)
  const input = useRef<HTMLInputElement>(null)
  const typed = useRef(q)

  // Back and forward change the address without the field.
  useEffect(() => {
    if (q !== typed.current) setText(q)
    typed.current = q
  }, [q])
  useEffect(() => {
    if (text.trim() === typed.current) return
    const timer = setTimeout(() => {
      typed.current = text.trim()
      void navigate({
        search: (old) => ({ ...old, q: text.trim() || undefined }),
        replace: true,
        resetScroll: false,
      })
    }, 250)
    return () => clearTimeout(timer)
  }, [text, navigate])

  const query = useDeferredValue(text.trim())
  const found = searchFeatures(all, query, c)
  const count = found
    .flatMap((one) => one.pages)
    .reduce((sum, page) => sum + page.settings.length, 0)
  const clear = () => {
    setText("")
    input.current?.focus()
  }

  return (
    <>
      <PageHead title={t.features.title}>
        <InputGroup className="h-14 max-w-[36rem] rounded-2xl border-input bg-card/80 text-base backdrop-blur-md squircle">
          <InputGroupAddon>
            <SearchIcon />
          </InputGroupAddon>
          <InputGroupInput
            ref={input}
            type="search"
            enterKeyHint="search"
            aria-label={t.features.search}
            placeholder={t.features.placeholder}
            value={text}
            onChange={(event) => setText(event.target.value)}
            className="h-full text-base [&::-webkit-search-cancel-button]:hidden"
          />
          {text && (
            <InputGroupAddon align="inline-end">
              <InputGroupButton
                size="icon-sm"
                className="coarse:size-11"
                aria-label={t.features.clear}
                onClick={clear}
              >
                <XIcon />
              </InputGroupButton>
            </InputGroupAddon>
          )}
        </InputGroup>
        <p aria-live="polite" className="text-sm text-muted-foreground">
          {query
            ? fill(t.features.found, { count })
            : fill(t.features.total, {
                count: app.settings,
                release: releaseName(app.ref),
              })}
        </p>
      </PageHead>

      <div className="relative z-10 bg-background">
        <div className="wrap grid grid-cols-[minmax(0,1fr)] pb-28 lg:grid-cols-[15rem_minmax(0,1fr)] lg:gap-14">
          <Categories key={`${hydrated}`} current={c} />
          <div className="flex min-w-0 flex-col gap-12 pt-6 lg:pt-2">
            {found.map((category) => (
              <CategoryList
                key={category.id}
                category={category}
                query={query}
              />
            ))}
            {found.length === 0 && (
              <Empty className="py-20">
                <EmptyHeader>
                  <EmptyTitle className="text-heading font-bold">
                    {fill(t.features.nothing, { query })}
                  </EmptyTitle>
                  <EmptyDescription className="text-base">
                    {t.features.nothingNote}
                  </EmptyDescription>
                </EmptyHeader>
                <EmptyContent>
                  <div className="flex flex-wrap justify-center gap-3">
                    {c && (
                      <Link
                        to="/features"
                        search={{ q: query }}
                        className={buttonVariants({
                          size: "xl",
                          variant: "outline",
                        })}
                      >
                        {t.features.everywhere}
                      </Link>
                    )}
                    <a
                      href={LINKS.issues}
                      className={buttonVariants({ size: "xl" })}
                    >
                      {t.features.suggest}
                    </a>
                  </div>
                </EmptyContent>
              </Empty>
            )}
          </div>
        </div>
      </div>
    </>
  )
}

/** What the app says about its pages, and for some of them a word more. */
const withNotes = (all: Category[], notes: Record<string, string>) =>
  all.map((one) => ({
    ...one,
    pages: one.pages.map((page) =>
      page.id in notes ? { ...page, note: notes[page.id] } : page
    ),
  }))

/** A row that scrolls sideways under the bar on a phone, a column beside the list on a wide screen. */
function Categories({ current }: { current?: string }) {
  const { t, app } = useLanguage()
  const row = useRef<HTMLUListElement>(null)
  useEffect(() => {
    const element = row.current
    const active = element?.querySelector<HTMLElement>("[data-current=true]")
    if (!element || !active) return
    const around = element.getBoundingClientRect()
    const middle = active.getBoundingClientRect()
    element.scrollBy({
      left: middle.left + middle.width / 2 - around.left - around.width / 2,
    })
  }, [current])

  const item = (id: string | undefined, title: string) => (
    <li
      key={id ?? "all"}
      data-current={current === id}
      className="shrink-0 snap-start"
    >
      <Link
        to="/features"
        search={(old) => ({ ...old, c: id })}
        resetScroll={false}
        // Otherwise "all" counts as current beside every category.
        activeOptions={{ exact: true, explicitUndefined: true }}
        aria-current={current === id ? "true" : undefined}
        className={cn(
          "flex min-h-11 items-center rounded-full px-4 text-[0.9375rem] whitespace-nowrap transition-colors lg:rounded-2xl lg:py-2 lg:whitespace-normal",
          current === id
            ? "bg-foreground font-semibold text-background"
            : "text-muted-foreground ring-1 ring-border hover:bg-muted hover:text-foreground max-lg:bg-background lg:ring-0"
        )}
      >
        {title}
      </Link>
    </li>
  )
  return (
    <nav
      aria-label={t.features.categories}
      className="sticky top-(--bar-space) z-20 -mx-(--gutter) bg-linear-to-b from-background from-80% to-transparent pt-1 pb-4 lg:top-[calc(var(--bar-space)+1.5rem)] lg:mx-0 lg:self-start lg:bg-none lg:py-0"
    >
      <ul
        ref={row}
        className="relative scrollbar-none flex gap-2 overflow-x-auto px-(--gutter) py-1 lg:flex-col lg:gap-0.5 lg:overflow-visible lg:px-0"
      >
        {item(undefined, t.features.all)}
        {app.categories.map((one) => item(one.id, one.title))}
      </ul>
    </nav>
  )
}

function CategoryList({
  category,
  query,
}: {
  category: Category
  query: string
}) {
  const ids = category.pages.map((page) => page.id)
  return (
    <section
      aria-labelledby={`c-${category.id}`}
      className="flex flex-col gap-4"
    >
      <h2 id={`c-${category.id}`} className="text-heading font-bold">
        {category.title}
      </h2>
      <Accordion
        // Results are open from the start. A new key resets what was opened by hand.
        key={query ? "found" : "all"}
        multiple
        hiddenUntilFound
        {...(query
          ? { value: ids }
          : { defaultValue: category.pages.length === 1 ? ids : [] })}
        className="not-dark:border-0 rounded-[1.75rem] bg-card ring-1 ring-border squircle dark:border-0"
      >
        {category.pages.map((page) => (
          <PageItem key={page.id} page={page} query={query} />
        ))}
      </Accordion>
    </section>
  )
}

function PageItem({ page, query }: { page: FeaturePage; query: string }) {
  const { t, app } = useLanguage()
  const hint =
    page.note ??
    page.settings
      .slice(0, 3)
      .map((one) => one.title)
      .join(app.separator)
  return (
    <AccordionItem value={page.id} className="data-open:bg-transparent">
      <AccordionTrigger className="items-center gap-4 px-5 py-4 hover:no-underline sm:px-6 sm:py-5">
        <span className="flex min-w-0 flex-1 flex-col gap-1">
          <span className="text-base font-semibold [overflow-wrap:anywhere] sm:text-lg">
            <Marked text={page.title} query={query} />
          </span>
          <span className="line-clamp-2 text-sm leading-6 font-normal text-muted-foreground group-aria-expanded/accordion-trigger:line-clamp-none">
            <Marked text={hint} query={query} />
          </span>
        </span>
        {page.settings.length > 0 && (
          <span className="shrink-0 text-sm font-normal text-muted-foreground">
            {fill(t.features.items, { count: page.settings.length })}
          </span>
        )}
      </AccordionTrigger>
      <AccordionContent className="pb-6 text-[0.9375rem] sm:px-2">
        {page.settings.length > 0 && (
          <ul className="grid gap-x-10 gap-y-4 border-t pt-5 sm:grid-cols-2">
            {page.settings.map((setting) => (
              <li
                key={`${setting.group}-${setting.title}`}
                className="flex flex-col gap-0.5"
              >
                <span className="leading-6 font-medium">
                  <Marked
                    text={
                      setting.group
                        ? fill(t.features.group, {
                            group: setting.group,
                            title: setting.title,
                          })
                        : setting.title
                    }
                    query={query}
                  />
                </span>
                {setting.note && (
                  <span className="text-sm leading-6 text-muted-foreground">
                    <Marked text={setting.note} query={query} />
                  </span>
                )}
              </li>
            ))}
          </ul>
        )}
        {page.scopes.length > 0 && (
          <p className="mt-5 text-sm text-muted-foreground">
            {fill(t.features.restart, {
              apps: page.scopes.join(app.separator),
            })}
          </p>
        )}
      </AccordionContent>
    </AccordionItem>
  )
}

function Marked({ text, query }: { text: string; query: string }) {
  const words = query.split(/\s+/).filter(Boolean)
  if (!words.length) return text
  const pattern = new RegExp(
    `(${words.map((one) => one.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")).join("|")})`,
    "gi"
  )
  return text.split(pattern).map((part, i) =>
    i % 2 ? (
      <mark key={i} className="rounded-sm bg-far/30 text-inherit">
        {part}
      </mark>
    ) : (
      part
    )
  )
}
