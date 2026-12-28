import { useState } from "react"
import { cn } from "cn"
import {
  CheckIcon,
  CopyIcon,
  FileCheck2Icon,
  FileXIcon,
  FingerprintIcon,
} from "lucide-react"
import { Button } from "@/components/ui/button"
import { fill, useLanguage } from "@/i18n"
import type { Release } from "@/lib/releases"

type Result =
  | { state: "idle" }
  | { state: "busy"; name: string }
  | { state: "match" | "different"; name: string; version?: string }
  | { state: "failed" }

/** Compares an APK with the published checksum. The file is read in the browser and goes nowhere. */
export function Verify({ releases }: { releases: Release[] }) {
  const [result, setResult] = useState<Result>({ state: "idle" })
  const [over, setOver] = useState(false)
  const [copied, setCopied] = useState(false)
  const t = useLanguage().t.download
  const sha256 = releases[0].apk?.sha256 ?? ""

  const check = async (file: File | undefined) => {
    if (!file) return
    setResult({ state: "busy", name: file.name })
    try {
      const hash = await crypto.subtle.digest(
        "SHA-256",
        await file.arrayBuffer()
      )
      const hex = [...new Uint8Array(hash)]
        .map((one) => one.toString(16).padStart(2, "0"))
        .join("")
      const release = releases.find((one) => one.apk?.sha256 === hex)
      setResult({
        state: release ? "match" : "different",
        name: file.name,
        version: release?.name,
      })
    } catch {
      setResult({ state: "failed" })
    }
  }
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(sha256)
      setCopied(true)
      setTimeout(() => setCopied(false), 1800)
    } catch {
      // The text can still be selected.
    }
  }

  const isGood = result.state === "match"
  const isBad = result.state === "different" || result.state === "failed"
  const Icon = isGood ? FileCheck2Icon : isBad ? FileXIcon : FingerprintIcon
  return (
    <div className="flex flex-col gap-4">
      <label
        onDragOver={(event) => {
          event.preventDefault()
          setOver(true)
        }}
        onDragLeave={() => setOver(false)}
        onDrop={(event) => {
          event.preventDefault()
          setOver(false)
          void check(event.dataTransfer.files[0])
        }}
        className={cn(
          "flex min-h-44 cursor-pointer flex-col items-center justify-center gap-3 rounded-[1.75rem] border-2 border-dashed border-input p-6 text-center transition-colors squircle focus-within:border-ring hover:bg-muted/60",
          over && "border-system bg-muted",
          isGood && "border-solid border-far",
          isBad && "border-solid border-destructive"
        )}
      >
        <Icon
          className={cn(
            "size-8",
            isGood
              ? "text-far"
              : isBad
                ? "text-destructive"
                : "text-muted-foreground"
          )}
          strokeWidth={1.6}
        />
        <span aria-live="polite" className="flex flex-col gap-1">
          <span className="text-lg font-semibold">
            {result.state === "idle" && t.choose}
            {result.state === "busy" && t.checking}
            {result.state === "match" &&
              fill(t.match, { name: result.version ?? "" })}
            {result.state === "different" && t.different}
            {result.state === "failed" && t.failed}
          </span>
          <span className="text-sm leading-6 break-all text-muted-foreground">
            {result.state === "idle" && (
              <span className="break-normal">{t.chooseNote}</span>
            )}
            {result.state === "failed" && t.failedNote}
            {result.state === "different" &&
              fill(t.differentNote, { file: result.name })}
            {(result.state === "busy" || result.state === "match") &&
              result.name}
          </span>
        </span>
        <input
          type="file"
          accept=".apk,application/vnd.android.package-archive"
          className="sr-only"
          onChange={(event) => void check(event.target.files?.[0])}
        />
      </label>
      {sha256 && (
        <div className="flex items-center gap-3 rounded-2xl bg-muted py-2 ps-4 pe-2">
          <span
            dir="ltr"
            className="min-w-0 flex-1 font-mono text-[0.8125rem] leading-5 break-all"
          >
            {sha256}
          </span>
          <Button
            variant="ghost"
            size="icon-lg"
            aria-label={copied ? t.copied : t.copy}
            onClick={() => void copy()}
            className="coarse:size-11"
          >
            {copied ? <CheckIcon /> : <CopyIcon />}
          </Button>
        </div>
      )}
    </div>
  )
}
