import { QueryClient } from "@tanstack/react-query"
import { createRouter } from "@tanstack/react-router"
import {
  DEFAULT_LOCALE,
  localeOf,
  withLocale,
  withoutLocale,
} from "@/i18n/locales"
import { routeTree } from "./routeTree.gen"

export function getRouter() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { refetchOnWindowFocus: false } },
  })
  // A page keeps its language: changing it loads the page anew. So what the first address says holds for every link.
  let locale = DEFAULT_LOCALE
  return createRouter({
    routeTree,
    context: { queryClient },
    scrollRestoration: true,
    defaultPreload: "intent",
    defaultPreloadStaleTime: 0,
    // The routes know nothing of languages: /en/features is /features to them.
    rewrite: {
      input: ({ url }) => {
        locale = localeOf(url.pathname)
        url.pathname = withoutLocale(url.pathname)
        return url
      },
      output: ({ url }) => {
        url.pathname = withLocale(url.pathname, locale)
        return url
      },
    },
  })
}

declare module "@tanstack/react-router" {
  interface Register {
    router: ReturnType<typeof getRouter>
  }
}
