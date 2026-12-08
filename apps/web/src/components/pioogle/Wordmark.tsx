import { cn } from "@/lib/utils";

const LETTERS: { ch: string; cls: string }[] = [
  { ch: "P", cls: "text-brand-indigo" },
  { ch: "i", cls: "text-brand-coral" },
  { ch: "o", cls: "text-brand-sun" },
  { ch: "o", cls: "text-brand-mint" },
  { ch: "g", cls: "text-brand-indigo" },
  { ch: "l", cls: "text-brand-coral" },
  { ch: "e", cls: "text-brand-mint" },
];

export function Wordmark({ className, small }: { className?: string; small?: boolean }) {
  return (
    <span className={cn("inline-flex items-baseline gap-1.5 select-none", className)} aria-label="Pioogle Discover">
      <span className={cn("font-extrabold tracking-tight", small ? "text-lg" : "text-2xl")} aria-hidden>
        {LETTERS.map((l, i) => (
          <span key={i} className={l.cls}>{l.ch}</span>
        ))}
      </span>
      <span className={cn("font-medium text-muted-foreground", small ? "text-xs" : "text-sm")} aria-hidden>Discover</span>
    </span>
  );
}
