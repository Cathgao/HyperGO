import { Marked } from "marked"
import { REPO_URL } from "@/lib/releases"

const escape = (text: string) =>
  text.replace(
    /[&<>"]/g,
    (one) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[one]!
  )

const marked = new Marked({
  gfm: true,
  renderer: {
    // Release notes are text. Whatever HTML is in them is shown and not run.
    html: ({ text }) => escape(text),
    image: ({ text }) => escape(text),
    link({ href, tokens }) {
      const words = this.parser.parseInline(tokens)
      return /^https?:\/\//.test(href)
        ? `<a href="${escape(href)}">${words}</a>`
        : words
    },
    heading({ tokens }) {
      return `<h3>${this.parser.parseInline(tokens)}</h3>`
    },
  },
})

export function notesToHtml(notes: string): string {
  const linked = notes.replace(
    /(?<![[\w/])EggFine\/HyperGO#(\d+)/g,
    `[#$1](${REPO_URL}/issues/$1)`
  )
  return marked.parse(linked, { async: false })
}
