import { useCallback, useEffect, useRef, useState } from "react"

/** How far, in pixels, a jump may be from where it should end and still count as there. */
const THERE = 4

/**
 * Which part of the page is being read, by the id of its heading.
 *
 * What was jumped to stays current until the page is scrolled away from it. The last parts can not reach
 * the top of the screen, so their place alone does not tell which one was asked for.
 */
export function useReading(ids: string[]) {
  const [current, setCurrent] = useState(ids[0])
  const jump = useRef<{ id: string; left: number }>(null)
  const settle = useRef<(after: number) => void>(null)

  const jumpTo = useCallback((id: string) => {
    jump.current = { id, left: Infinity }
    setCurrent(id)
    settle.current?.(600)
  }, [])

  useEffect(() => {
    const headings = ids.map((id) => document.getElementById(id)!)
    let timer = 0

    const read = () => {
      const tops = headings.map((one) => one.getBoundingClientRect().top)
      const rest = document.documentElement.scrollHeight - innerHeight - scrollY
      // Where a jump puts a heading.
      const landing =
        parseFloat(
          getComputedStyle(document.documentElement).scrollPaddingTop
        ) + parseFloat(getComputedStyle(headings[0]).scrollMarginTop)

      const to = jump.current
      if (to) {
        const way = tops[ids.indexOf(to.id)] - landing
        const left = Math.abs(Math.max(-scrollY, Math.min(way, rest)))
        if (left <= to.left + THERE) {
          to.left = Math.min(left, to.left)
          return
        }
        jump.current = null
      }
      // Near the end of the page the line moves down, so that every part gets its turn.
      const line = Math.max(
        landing + Math.min(innerHeight * 0.15, 140),
        tops[tops.length - 1] - 2 * rest + 1
      )
      const last = tops.findLastIndex((top) => top <= line)
      setCurrent(ids[Math.max(last, 0)])
    }

    // A jump that was stopped on the way is over.
    const wait = (after: number) => {
      clearTimeout(timer)
      timer = window.setTimeout(() => {
        read()
        if (jump.current && jump.current.left > THERE) {
          jump.current = null
          read()
        }
      }, after)
    }
    const onScroll = () => {
      read()
      wait(160)
    }

    settle.current = wait
    read()
    addEventListener("scroll", onScroll, { passive: true })
    addEventListener("resize", onScroll)
    return () => {
      settle.current = null
      clearTimeout(timer)
      removeEventListener("scroll", onScroll)
      removeEventListener("resize", onScroll)
    }
  }, [ids])

  // An address can name a part.
  useEffect(() => {
    const id = decodeURIComponent(location.hash.slice(1))
    if (ids.includes(id)) jumpTo(id)
    // Only the address the page was opened with. Later ones come from a click.
  }, [])

  return [current, jumpTo] as const
}
