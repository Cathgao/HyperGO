import { useEffect } from "react"
import { DirectionProvider } from "@base-ui/react/direction-provider"
import { QueryClientProvider } from "@tanstack/react-query"
import type { QueryClient } from "@tanstack/react-query"
import {
  createRootRouteWithContext,
  HeadContent,
  Outlet,
  Scripts,
  useRouterState,
} from "@tanstack/react-router"
import monaSans from "@fontsource-variable/mona-sans/files/mona-sans-latin-wdth-normal.woff2?url"
import display from "@/fonts/hypergo-display.woff2?url"
import { Footer } from "@/components/site/footer"
import { LightCanvas } from "@/components/site/light"
import { SmallScreen } from "@/components/site/small-screen"
import { StatusBar } from "@/components/site/status-bar"
import { BAR_COLORS, themeScript } from "@/hooks/use-theme"
import { LanguageProvider, loadLanguage } from "@/i18n"
import { langOf, localeOf, LOCALES } from "@/i18n/locales"
import type { Locale } from "@/i18n/locales"
import { SITE_URL } from "@/lib/address"
import { restoreSettings } from "@/lib/store"
import appCss from "../styles.css?url"

const font = (href: string) => ({
  rel: "preload",
  as: "font",
  type: "font/woff2",
  href,
  crossOrigin: "anonymous" as const,
})

export const Route = createRootRouteWithContext<{ queryClient: QueryClient }>()(
  {
    beforeLoad: ({ location }): { locale: Locale } => ({
      locale: localeOf(location.publicHref),
    }),
    loader: ({ context }) => loadLanguage(context.locale),
    staleTime: Infinity,
    head: ({ loaderData }) => ({
      meta: [
        { charSet: "utf-8" },
        {
          name: "viewport",
          content: "width=device-width, initial-scale=1, viewport-fit=cover",
        },
        { property: "og:type", content: "website" },
        { property: "og:site_name", content: "HyperGO" },
        { property: "og:image", content: `${SITE_URL}/og.jpg` },
        { property: "og:image:width", content: "1200" },
        { property: "og:image:height", content: "630" },
        { name: "twitter:card", content: "summary_large_image" },
      ],
      links: [
        font(monaSans),
        // Only Chinese headings are set in it.
        ...(loaderData?.locale === "zh" ? [font(display)] : []),
        { rel: "stylesheet", href: appCss },
        { rel: "icon", href: "/logo.webp", type: "image/webp" },
        { rel: "apple-touch-icon", href: "/logo.webp" },
        { rel: "manifest", href: "/manifest.json" },
      ],
    }),
    shellComponent: Document,
    component: Site,
  }
)

function Document({ children }: { children: React.ReactNode }) {
  const locale = useRouterState({
    select: (state) => localeOf(state.location.publicHref),
  })
  return (
    // The script adds a class before React takes over.
    <html
      lang={langOf(locale)}
      dir={LOCALES[locale].dir}
      suppressHydrationWarning
    >
      <head>
        <HeadContent />
        <meta
          name="theme-color"
          content={BAR_COLORS.light}
          media="(prefers-color-scheme: light)"
        />
        <meta
          name="theme-color"
          content={BAR_COLORS.dark}
          media="(prefers-color-scheme: dark)"
        />
        <script dangerouslySetInnerHTML={{ __html: themeScript }} />
      </head>
      <body>
        {children}
        <Scripts />
      </body>
    </html>
  )
}

function Site() {
  const { queryClient } = Route.useRouteContext()
  const language = Route.useLoaderData()
  useEffect(restoreSettings, [])
  return (
    <QueryClientProvider client={queryClient}>
      <LanguageProvider value={language}>
        <DirectionProvider direction={LOCALES[language.locale].dir}>
          <a
            href="#content"
            className="fixed top-2 left-2 z-[70] -translate-y-20 rounded-full bg-foreground px-5 py-3 text-sm font-semibold text-background focus:translate-y-0"
          >
            {language.t.skip}
          </a>
          <LightCanvas />
          <StatusBar />
          <div id="page" className="relative">
            <main id="content" tabIndex={-1} className="outline-none">
              <Outlet />
            </main>
            <Footer />
          </div>
          <SmallScreen />
        </DirectionProvider>
      </LanguageProvider>
    </QueryClientProvider>
  )
}
