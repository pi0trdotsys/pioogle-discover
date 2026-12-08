import { useEffect, useRef, useState } from "react";
import { tr } from "@/lib/i18n";
import { MoreHorizontal, ThumbsDown, EyeOff, VolumeX, HelpCircle, Heart } from "lucide-react";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { TOPIC_LABELS, relativeTimePl } from "@/lib/topics";
import type { FeedItem, Source } from "@/lib/types";
import { cn } from "@/lib/utils";
import { SourceBadge } from "./SourceBadge";

export type CardAction = "less" | "hideSource" | "mute" | "why" | "like" | "open";

export function FeedCard({ item, source, index, onAction }: { item: FeedItem; source?: Source; index: number; onAction: (a: CardAction) => void }) {
  const { article } = item;
  const wrap = useRef<HTMLDivElement>(null);
  const imgRef = useRef<HTMLImageElement>(null);
  const [broken, setBroken] = useState(false);
  const [liked, setLiked] = useState(false);

  // Parallax: shift image based on the card's position in the viewport.
  useEffect(() => {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let raf = 0;
    const update = () => {
      raf = 0;
      const el = wrap.current;
      const im = imgRef.current;
      if (!el || !im) return;
      const r = el.getBoundingClientRect();
      const p = (r.top + r.height / 2 - window.innerHeight / 2) / window.innerHeight;
      im.style.transform = `translateY(${(-p * 24).toFixed(1)}px) scale(1.15)`;
    };
    const onScroll = () => { if (!raf) raf = requestAnimationFrame(update); };
    update();
    window.addEventListener("scroll", onScroll, { capture: true, passive: true });
    return () => { window.removeEventListener("scroll", onScroll, { capture: true }); cancelAnimationFrame(raf); };
  }, []);

  const name = source?.name ?? article.sourceId;
  return (
    <article
      style={{ animationDelay: `${Math.min(index, 6) * 70}ms` }}
      className="animate-spring-in overflow-hidden rounded-[28px] border border-border bg-card shadow-card"
    >
      <button onClick={() => onAction("open")} className="block w-full text-left">
        <div ref={wrap} className="relative aspect-video overflow-hidden bg-muted">
          {article.imageUrl && !broken ? (
            <img
              ref={imgRef}
              src={article.imageUrl}
              alt=""
              loading={index < 2 ? "eager" : "lazy"}
              fetchPriority={index === 0 ? "high" : "auto"}
              onError={() => setBroken(true)}
              className="h-full w-full scale-[1.15] object-cover will-change-transform"
            />
          ) : (
            <div className="h-full w-full" style={{ background: "var(--gradient-brand)" }} />
          )}
          <span className="glass absolute top-3 left-3 rounded-full px-3 py-1 text-xs font-semibold text-foreground">
            {TOPIC_LABELS[article.topic]}
          </span>
        </div>
      </button>
      <div className="px-5 pt-4 pb-4">
        <div className="flex items-center gap-2 text-xs text-muted-foreground">
          <SourceBadge name={name} />
          <span className="min-w-0 truncate font-medium text-foreground/80">{name}</span>
          <span aria-hidden>·</span>
          <span className="shrink-0">{relativeTimePl(article.publishedAt)}</span>
        </div>
        <h2 className="mt-2 text-[19px] font-semibold leading-snug tracking-tight">
          <button onClick={() => onAction("open")} className="text-left">{article.title}</button>
        </h2>
        {item.reasons.length > 0 && (
          <div className="mt-3 flex flex-wrap gap-1.5">
            {item.reasons.map((r) => (
              <span key={r} className="rounded-full bg-accent px-2.5 py-1 text-[11px] font-semibold text-accent-foreground">{r}</span>
            ))}
          </div>
        )}
        <div className="mt-3 flex items-center justify-between">
          <p className="min-w-0 truncate text-xs text-muted-foreground">
            {item.alsoCoveredBy.length > 0 ? <>{tr("Opisuje też:")} <span className="text-foreground/80">{item.alsoCoveredBy.join(", ")}</span></> : "\u00a0"}
          </p>
          <div className="flex shrink-0 items-center">
            <button
              aria-label={tr("Lubię to")}
              aria-pressed={liked}
              onClick={() => { if (!liked) onAction("like"); setLiked(true); }}
              className={cn("rounded-full p-2 transition-transform active:scale-90", liked ? "text-brand-coral" : "text-muted-foreground")}
            >
              <Heart className={cn("size-5", liked && "fill-current")} />
            </button>
            <DropdownMenu>
              <DropdownMenuTrigger aria-label={tr("Więcej opcji")} className="rounded-full p-2 text-muted-foreground hover:bg-muted">
                <MoreHorizontal className="size-5" />
              </DropdownMenuTrigger>
              <DropdownMenuContent align="end" className="w-60 rounded-[20px] p-1.5">
                <DropdownMenuItem className="rounded-xl py-2.5" onSelect={() => onAction("less")}><ThumbsDown /> {tr("Mniej takich")}</DropdownMenuItem>
                <DropdownMenuItem className="rounded-xl py-2.5" onSelect={() => onAction("hideSource")}><EyeOff /> {tr("Ukryj źródło")}</DropdownMenuItem>
                <DropdownMenuItem className="rounded-xl py-2.5" onSelect={() => onAction("mute")}><VolumeX /> {tr("Wycisz słowo")}</DropdownMenuItem>
                <DropdownMenuItem className="rounded-xl py-2.5" onSelect={() => onAction("why")}><HelpCircle /> {tr("Dlaczego widzę ten wpis?")}</DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          </div>
        </div>
      </div>
    </article>
  );
}
