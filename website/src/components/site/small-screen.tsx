import { useEffect, useRef } from "react"
import { useStore } from "@tanstack/react-store"
import { useRouterState } from "@tanstack/react-router"
import { gsap, MOTION } from "@/lib/gsap"
import { useLanguage } from "@/i18n"
import { smallScreen } from "@/lib/store"

const SCALE = 0.72
const leave = () => smallScreen.setState(() => null)

/**
 * The one-handed mode of the module, for this page. The bar and the light are fixed and the page scrolls, so each
 * gets the same transform with its origin in the same corner of the window; the page is cut to what was in view.
 */
export function SmallScreen() {
  const side = useStore(smallScreen)
  const { t } = useLanguage()
  const path = useRouterState({ select: (state) => state.location.pathname })
  const blank = useRef<HTMLButtonElement>(null)

  useEffect(leave, [path])
  useEffect(() => {
    if (!side) return
    const page = document.getElementById("page")!
    const parts = [
      ...document.querySelectorAll<HTMLElement>("#light, #status-bar"),
      page,
    ]
    const back = document.activeElement as HTMLElement | null
    const x = side === "left" ? "0%" : "100%"
    const top = scrollY
    const hidden = page.offsetHeight - top - innerHeight
    const duration = matchMedia(MOTION).matches ? 0.55 : 0
    const cut = (corner: number) =>
      `inset(${top}px 0px ${Math.max(0, hidden)}px 0px round ${corner}px)`

    for (const part of parts)
      part.style.transformOrigin = `${x} ${part === page ? top + innerHeight : innerHeight}px`
    gsap.killTweensOf(parts)
    gsap.fromTo(
      page,
      { clipPath: cut(0) },
      { clipPath: cut(44), scale: SCALE, duration, ease: "expo.out" }
    )
    gsap.fromTo(
      "#status-bar",
      { clipPath: "inset(0px 0px -500px 0px round 0px)" },
      {
        clipPath: "inset(0px 0px -500px 0px round 44px)",
        scale: SCALE,
        duration,
        ease: "expo.out",
      }
    )
    gsap.set("#light", { visibility: "hidden" })
    blank.current?.focus({ preventScroll: true })

    const stop = (event: Event) => event.preventDefault()
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") leave()
      else if (
        [
          " ",
          "PageDown",
          "PageUp",
          "Home",
          "End",
          "ArrowDown",
          "ArrowUp",
        ].includes(event.key) &&
        event.target === document.body
      )
        event.preventDefault()
    }
    addEventListener("wheel", stop, { passive: false })
    addEventListener("touchmove", stop, { passive: false })
    addEventListener("keydown", onKey)
    addEventListener("resize", leave)
    return () => {
      removeEventListener("wheel", stop)
      removeEventListener("touchmove", stop)
      removeEventListener("keydown", onKey)
      removeEventListener("resize", leave)
      const clearProps = "clipPath,scale,transform,transformOrigin,visibility"
      gsap.to(page, {
        clipPath: cut(0),
        scale: 1,
        duration: duration * 0.75,
        ease: "power3.out",
        clearProps,
      })
      gsap.to("#status-bar", {
        scale: 1,
        duration: duration * 0.75,
        ease: "power3.out",
        clearProps,
      })
      gsap.set("#light", { clearProps, delay: duration * 0.75 })
      back?.focus({ preventScroll: true })
    }
  }, [side])

  if (!side) return null
  return (
    <>
      <div aria-hidden className="fixed inset-0 -z-10 bg-black" />
      <button
        ref={blank}
        type="button"
        onClick={leave}
        className="fixed inset-x-0 top-0 z-[60] flex h-[28dvh] items-center justify-center text-base font-medium text-white/75 outline-none focus-visible:text-white"
      >
        {t.small.restore}
      </button>
      <button
        type="button"
        tabIndex={-1}
        aria-hidden
        onClick={leave}
        className="fixed bottom-0 z-[60] h-[72dvh] w-[28vw]"
        style={side === "left" ? { right: 0 } : { left: 0 }}
      />
    </>
  )
}
