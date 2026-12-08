import { cn } from "@/lib/utils";

const TONES = ["bg-brand-indigo", "bg-brand-coral", "bg-brand-mint", "bg-brand-sun"];

/** Letter favicon (no external favicon service calls). */
export function SourceBadge({ name, className }: { name: string; className?: string }) {
  const idx = [...name].reduce((a, c) => a + c.charCodeAt(0), 0) % TONES.length;
  return (
    <span className={cn("inline-flex size-5 shrink-0 items-center justify-center rounded-md text-[10px] font-bold text-background", TONES[idx], className)} aria-hidden>
      {name.charAt(0).toUpperCase()}
    </span>
  );
}
