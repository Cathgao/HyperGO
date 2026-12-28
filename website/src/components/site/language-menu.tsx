import { cn } from "cn"
import { CheckIcon, LanguagesIcon } from "lucide-react"
import { Button } from "@/components/ui/button"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import { useLanguageLinks } from "@/hooks/use-language-links"
import { useLanguage } from "@/i18n"

/** Every language under its own name. */
export function LanguageMenu({ className }: { className?: string }) {
  const { locale, t } = useLanguage()
  const links = useLanguageLinks()
  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        render={
          <Button
            variant="ghost"
            size="icon-lg"
            aria-label={t.language.choose}
            className={cn("coarse:min-h-11 coarse:min-w-11", className)}
          />
        }
      >
        <LanguagesIcon />
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-44">
        <DropdownMenuGroup>
          {links.map((one) => (
            <DropdownMenuItem
              key={one.locale}
              className="min-h-10 cursor-pointer justify-between coarse:min-h-11"
              render={
                <a
                  {...one.props}
                  aria-current={one.locale === locale ? "true" : undefined}
                />
              }
            >
              {one.name}
              {one.locale === locale && <CheckIcon />}
            </DropdownMenuItem>
          ))}
        </DropdownMenuGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}
