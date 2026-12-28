import { createFileRoute } from "@tanstack/react-router"
import { NotFound } from "@/components/site/not-found"
import { languageOf } from "@/i18n"

/** Every address without a page. Hosts answer those with 404.html, the frame of the site, and this fills it. */
export const Route = createFileRoute("/$")({
  head: ({ matches }) => ({
    meta: [
      { title: `${languageOf(matches).t.notFound.title} - HyperGO` },
      { name: "robots", content: "noindex" },
    ],
  }),
  component: NotFound,
})
