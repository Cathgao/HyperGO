import { cn } from "cn"

/** A row of settings as in the app: what it is, what it does, and its control. */
export function SettingRow({
  title,
  note,
  children,
  stacked,
  className,
  ...props
}: {
  title: string
  note?: string
  stacked?: boolean
} & React.ComponentProps<"div">) {
  return (
    <div
      className={cn(
        "flex min-h-18 gap-x-6 gap-y-3 px-5 py-4 sm:px-6",
        // The control moves below the words when they would get too narrow.
        stacked ? "flex-col" : "flex-wrap items-center justify-between",
        className
      )}
      {...props}
    >
      <div
        className={cn(
          "flex min-w-0 flex-col gap-1",
          !stacked && "flex-[1_1_11.5rem]"
        )}
      >
        <span className="text-base font-semibold">{title}</span>
        {note && (
          <span className="text-sm leading-6 text-muted-foreground">
            {note}
          </span>
        )}
      </div>
      <div className={cn("flex items-center", stacked ? "w-full" : "shrink-0")}>
        {children}
      </div>
    </div>
  )
}

export function SettingCard({
  className,
  ...props
}: React.ComponentProps<"div">) {
  return (
    <div
      className={cn(
        "divide-y divide-border rounded-[1.75rem] bg-card ring-1 ring-border squircle",
        className
      )}
      {...props}
    />
  )
}
