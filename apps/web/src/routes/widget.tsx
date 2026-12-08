import { createFileRoute } from "@tanstack/react-router";
import { tr } from "@/lib/i18n";
import { useEffect, useState } from "react";
import { MobileShell } from "@/components/pioogle/BottomNav";
import { PageHeader } from "@/components/pioogle/PageHeader";
import { feedService } from "@/lib/feedService";
import { TOPIC_LABELS, relativeTimePl } from "@/lib/topics";
import type { FeedItem, Source } from "@/lib/types";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/widget")({
  head: () => ({
    meta: [
      { title: "Widżety — Pioogle Discover" },
      { name: "description", content: "Podgląd widżetów ekranu głównego Pioogle Discover." },
      { property: "og:title", content: "Widżety — Pioogle Discover" },
      { property: "og:description", content: "Podgląd widżetów ekranu głównego Pioogle Discover." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: WidgetGallery,
});

/** Paleta symulująca kolory dynamiczne Material You wyciągnięte z tapety. */
interface Wallpaper {
  id: string;
  name: string;
  bg: string;
  surface: string; // szklana powierzchnia widżetu
  text: string;
  accent: string;
  onAccent: string;
}

const WALLPAPERS: Wallpaper[] = [
  {
    id: "dusk",
    name: tr("Zmierzch"),
    bg: "radial-gradient(110% 80% at 15% 0%, #7c5cff 0%, transparent 60%), linear-gradient(160deg, #2a1b5e, #0f0b24)",
    surface: "rgba(30, 22, 70, 0.55)",
    text: "#f1ecff",
    accent: "#b9a6ff",
    onAccent: "#1d1240",
  },
  {
    id: "mint",
    name: tr("Mięta"),
    bg: "radial-gradient(110% 80% at 85% 0%, #2dd4a8 0%, transparent 60%), linear-gradient(160deg, #0d4a45, #06201f)",
    surface: "rgba(8, 48, 44, 0.55)",
    text: "#e6fff7",
    accent: "#7ff0cf",
    onAccent: "#04302a",
  },
  {
    id: "coral",
    name: tr("Koral"),
    bg: "radial-gradient(110% 80% at 80% 10%, #ff6b6b 0%, transparent 60%), linear-gradient(160deg, #5a1f3a, #1f0c18)",
    surface: "rgba(70, 20, 40, 0.55)",
    text: "#fff0f0",
    accent: "#ffb3a7",
    onAccent: "#3a0d14",
  },
];

function Thumb({ src, className }: { src?: string | undefined; className?: string | undefined }) {
  const [broken, setBroken] = useState(false);
  if (!src || broken) {
    return <div className={className} style={{ background: "var(--gradient-brand)" }} />;
  }
  return <img src={src} alt="" loading="lazy" onError={() => setBroken(true)} className={cn("object-cover", className)} />;
}

function Frame({ w, className, children }: { w: Wallpaper; className?: string; children: React.ReactNode }) {
  return (
    <div
      className={cn("overflow-hidden rounded-[28px] border backdrop-blur-xl", className)}
      style={{ background: w.surface, color: w.text, borderColor: "rgba(255,255,255,.14)", boxShadow: "0 18px 40px -18px rgba(0,0,0,.6)" }}
    >
      {children}
    </div>
  );
}

function Widget2x2({ w, item }: { w: Wallpaper; item?: FeedItem | undefined }) {
  if (!item) return null;
  return (
    <Frame w={w} className="relative aspect-square w-full">
      <Thumb src={item.article.imageUrl} className="absolute inset-0 h-full w-full" />
      <div className="absolute inset-0" style={{ background: "linear-gradient(180deg, transparent 25%, rgba(0,0,0,.78))" }} />
      <div className="absolute inset-x-0 bottom-0 p-3.5 text-white">
        <span className="rounded-full px-2 py-0.5 text-[10px] font-bold" style={{ background: w.accent, color: w.onAccent }}>
          {TOPIC_LABELS[item.article.topic]}
        </span>
        <h4 className="mt-1.5 line-clamp-3 text-[13px] leading-snug font-semibold">{item.article.title}</h4>
      </div>
    </Frame>
  );
}

function Widget4x2({ w, items, nameOf }: { w: Wallpaper; items: FeedItem[]; nameOf: (id: string) => string }) {
  return (
    <Frame w={w} className="w-full p-4">
      <div className="mb-2 flex items-center justify-between">
        <span className="text-sm font-bold tracking-tight">Pioogle <span style={{ color: w.accent }}>Discover</span></span>
        <span className="text-[10px] opacity-60">{tr("teraz")}</span>
      </div>
      <ul className="space-y-2.5">
        {items.slice(0, 3).map(({ article }) => (
          <li key={article.id} className="flex items-start gap-2.5">
            <span className="mt-1.5 size-2 shrink-0 rounded-full" style={{ background: w.accent }} />
            <div className="min-w-0">
              <p className="line-clamp-2 text-[13px] leading-snug font-semibold">{article.title}</p>
              <p className="text-[10.5px] opacity-60">
                {nameOf(article.sourceId)} · {relativeTimePl(article.publishedAt)}
              </p>
            </div>
          </li>
        ))}
      </ul>
    </Frame>
  );
}

function Widget4x4({ w, items, nameOf }: { w: Wallpaper; items: FeedItem[]; nameOf: (id: string) => string }) {
  const [idx, setIdx] = useState(0);
  const slides = items.slice(0, 5);
  return (
    <Frame w={w} className="w-full">
      <div
        className="no-scrollbar flex snap-x snap-mandatory overflow-x-auto"
        onScroll={(e) => {
          const el = e.currentTarget;
          setIdx(Math.round(el.scrollLeft / el.clientWidth));
        }}
      >
        {slides.map(({ article }) => (
          <div key={article.id} className="w-full shrink-0 snap-center">
            <Thumb src={article.imageUrl} className="aspect-[16/10] w-full" />
            <div className="p-4">
              <p className="text-[10.5px] opacity-60">
                {nameOf(article.sourceId)} · {relativeTimePl(article.publishedAt)}
              </p>
              <h4 className="mt-1 line-clamp-3 text-[17px] leading-snug font-bold">{article.title}</h4>
              <p className="mt-1.5 line-clamp-2 text-xs opacity-70">{article.summary}</p>
            </div>
          </div>
        ))}
      </div>
      <div className="flex justify-center gap-1.5 pb-3.5">
        {slides.map((s, i) => (
          <span
            key={s.article.id}
            className="h-1.5 rounded-full transition-all"
            style={{ width: i === idx ? 18 : 6, background: i === idx ? w.accent : "rgba(255,255,255,.3)" }}
          />
        ))}
      </div>
    </Frame>
  );
}

function WidgetGallery() {
  const [wp, setWp] = useState(WALLPAPERS[0]!);
  const [items, setItems] = useState<FeedItem[]>([]);
  const [sources, setSources] = useState<Source[]>([]);
  useEffect(() => {
    void feedService.getFeed({ limit: 8 }).then(setItems);
    void feedService.getSources().then(setSources);
  }, []);
  const nameOf = (id: string) => sources.find((s) => s.id === id)?.name ?? id;

  return (
    <MobileShell>
      <PageHeader title={tr("Widżety")} subtitle={tr("Android App Widget (Glance), kolory dynamiczne z tapety.")} />
      <div className="px-4">
        <div role="radiogroup" aria-label={tr("Tapeta")} className="mb-4 flex gap-2">
          {WALLPAPERS.map((w) => (
            <button
              key={w.id}
              role="radio"
              aria-checked={w.id === wp.id}
              onClick={() => setWp(w)}
              className={cn(
                "flex flex-1 items-center gap-2 rounded-full border p-1.5 pr-3 text-xs font-semibold transition-colors",
                w.id === wp.id ? "border-primary bg-accent text-accent-foreground" : "border-border text-muted-foreground",
              )}
            >
              <span className="size-7 rounded-full border border-white/20" style={{ background: w.bg }} />
              {tr(w.name)}
            </button>
          ))}
        </div>

        <div className="space-y-5 rounded-[36px] p-4 transition-[background] duration-500" style={{ background: wp.bg }}>
          <section>
            <h2 className="mb-2 px-1 text-[11px] font-semibold tracking-wider text-white/70 uppercase">2×2</h2>
            <div className="grid grid-cols-2 gap-3">
              <Widget2x2 w={wp} item={items[0]} />
              <Widget2x2 w={wp} item={items[1]} />
            </div>
          </section>
          <section>
            <h2 className="mb-2 px-1 text-[11px] font-semibold tracking-wider text-white/70 uppercase">4×2</h2>
            <Widget4x2 w={wp} items={items} nameOf={nameOf} />
          </section>
          <section>
            <h2 className="mb-2 px-1 text-[11px] font-semibold tracking-wider text-white/70 uppercase">{tr("4×4 · karuzela")}</h2>
            <Widget4x4 w={wp} items={items} nameOf={nameOf} />
          </section>
        </div>
        <p className="mt-3 px-1 text-xs text-muted-foreground">
          {tr("Widżet działa w każdym launcherze, także tam, gdzie nie ma przesuwanego feedu.")}
        </p>
      </div>
    </MobileShell>
  );
}
