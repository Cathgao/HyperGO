import { useGSAP } from "@gsap/react"
import { gsap } from "gsap"
import { ScrollTrigger } from "gsap/ScrollTrigger"
import { SplitText } from "gsap/SplitText"

gsap.registerPlugin(useGSAP, ScrollTrigger, SplitText)
// The bar of a mobile browser comes and goes; that is no reason to measure everything again.
ScrollTrigger.config({ ignoreMobileResize: true })
gsap.defaults({ ease: "power3.out", duration: 0.9 })

/** Movement only for those who want it. The page is complete without. */
export const MOTION = "(prefers-reduced-motion: no-preference)"

export { gsap, ScrollTrigger, SplitText, useGSAP }
