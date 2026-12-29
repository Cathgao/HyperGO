import { defineConfig } from "vite"
import { tanstackStart } from "@tanstack/react-start/plugin/vite"
import viteReact from "@vitejs/plugin-react"
import tailwindcss from "@tailwindcss/vite"
import { langOf, LOCALE_IDS, withLocale } from "./src/i18n/locales.ts"
import { PAGES, SITE_URL } from "./src/lib/address.ts"

const pages = LOCALE_IDS.flatMap((locale) => [
  ...PAGES.map((path) => ({
    path: withLocale(path, locale),
    sitemap: {
      alternateRefs: LOCALE_IDS.map((one) => ({
        hreflang: langOf(one),
        href: SITE_URL + withLocale(path, one),
      })),
    },
  })),
  // The frame of the site without a page in it. Hosts show the nearest one for addresses they do not have.
  {
    path: withLocale("/404", locale),
    sitemap: { exclude: true },
    prerender: { headers: { "X-TSS_SHELL": "true" } },
  },
])

export default defineConfig({
  resolve: { tsconfigPaths: true },
  // The screenshots and the payment codes come from the folders of the app next door.
  server: { fs: { allow: [".."] } },
  plugins: [
    tailwindcss(),
    // Every page becomes a static file, so any host will do.
    tanstackStart({
      pages,
      prerender: {
        enabled: true,
        // It would also visit /features?c=... and write each of them over /features.
        crawlLinks: false,
        failOnError: true,
        // features.html and not features/index.html, so that hosts serve /features without sending visitors to /features/.
        autoSubfolderIndex: false,
      },
      sitemap: { enabled: true, host: SITE_URL },
    }),
    viteReact(),
  ],
})
