"use client"

import { Switch as SwitchPrimitive } from "@base-ui/react/switch"
import { cn } from "cn"

/** The switch of HyperOS: blue when it is on, with a round white thumb. */
function Switch({
  className,
  size = "default",
  ...props
}: SwitchPrimitive.Root.Props & {
  size?: "default" | "lg"
}) {
  return (
    <SwitchPrimitive.Root
      data-slot="switch"
      data-size={size}
      className={cn(
        "peer group/switch relative inline-flex shrink-0 cursor-pointer items-center rounded-full p-1 transition-colors duration-300 outline-none after:absolute after:-inset-x-2 after:-inset-y-2 focus-visible:ring-3 focus-visible:ring-ring/50 data-[size=default]:h-7 data-[size=default]:w-12.5 data-[size=lg]:h-9 data-[size=lg]:w-16 data-checked:bg-system data-unchecked:bg-input data-disabled:cursor-not-allowed data-disabled:opacity-50",
        className
      )}
      {...props}
    >
      <SwitchPrimitive.Thumb
        data-slot="switch-thumb"
        className="pointer-events-none block rounded-full bg-white shadow-sm transition-[translate,width] duration-300 ease-glass group-active/switch:w-[calc(var(--thumb)+0.25rem)] group-data-[size=default]/switch:h-5 group-data-[size=default]/switch:w-(--thumb) group-data-[size=default]/switch:[--thumb:--spacing(5)] group-data-[size=lg]/switch:h-7 group-data-[size=lg]/switch:w-(--thumb) group-data-[size=lg]/switch:[--thumb:--spacing(7)] data-checked:translate-x-[calc(100%+0.125rem)] group-active/switch:data-checked:translate-x-[calc(100%-0.375rem)] group-data-[size=lg]/switch:data-checked:translate-x-full rtl:data-checked:-translate-x-[calc(100%+0.125rem)] rtl:group-active/switch:data-checked:-translate-x-[calc(100%-0.375rem)] rtl:group-data-[size=lg]/switch:data-checked:-translate-x-full data-unchecked:translate-x-0"
      />
    </SwitchPrimitive.Root>
  )
}

export { Switch }
