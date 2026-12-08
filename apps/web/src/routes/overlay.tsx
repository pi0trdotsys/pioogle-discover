import { createFileRoute } from "@tanstack/react-router";
import { tr } from "@/lib/i18n";
import { useEffect, useRef, useState } from "react";
import {
  Calendar,
  Camera,
  Globe,
  Image as ImageIcon,
  Mail,
  Map as MapIcon,
  MessageCircle,
  Music,
  Phone,
  Search,
  Settings,
  X,
} from "lucide-react";
import { MobileShell } from "@/components/pioogle/BottomNav";
import { PageHeader } from "@/components/pioogle/PageHeader";
import { Wordmark } from "@/components/pioogle/Wordmark";
import { feedService } from "@/lib/feedService";
import { TOPIC_LABELS, relativeTimePl } from "@/lib/topics";
import type { FeedItem, Source } from "@/lib/types";

export const Route = createFileRoute("/overlay")({
  head: () => ({
    meta: [
      { title: "Nakładka — Pioogle Discover" },
      { name: "description", content: "Demo przesunięcia w prawo na ekranie głównym (Lawnchair)." },
      { property: "og:title", content: "Nakładka — Pioogle Discover" },
      { property: "og:description", content: "Demo przesunięcia w prawo na ekranie głównym (Lawnchair)." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: OverlayDemo,
});

const clamp = (v: number, lo = 0, hi = 1) => Math.min(hi, Math.max(lo, v));
/** Próg domknięcia – ten sam, którego użyje natywny overlay (ILauncherOverlay.endScroll). */
const SNAP_THRESHOLD = 0.4;
const EDGE_PX = 28;

const APPS = [
  { label: tr("Telefon"), icon: Phone, color: "var(--brand-mint)" },
  { label: tr("Wiadomości"), icon: MessageCircle, color: "var(--brand-indigo)" },
  { label: tr("Aparat"), icon: Camera, color: "var(--brand-coral)" },
  { label: tr("Przeglądarka"), icon: Globe, color: "var(--brand-sun)" },
  { label: tr("Mapy"), icon: MapIcon, color: "var(--brand-mint)" },
  { label: tr("Muzyka"), icon: Music, color: "var(--brand-coral)" },
  { label: tr("Galeria"), icon: ImageIcon, color: "var(--brand-indigo)" },
  { label: tr("Poczta"), icon: Mail, color: "var(--brand-sun)" },
  { label: tr("Kalendarz"), icon: Calendar, color: "var(--brand-indigo)" },
  { label: tr("Ustawienia"), icon: Settings, color: "var(--brand-mint)" },
] as const;

function AppIcon({ label, icon: Icon, color }: (typeof APPS)[number]) {
  return (
    <div className="flex flex-col items-center gap-1.5">
      <div
        className="grid size-[52px] place-items-center rounded-[18px] text-white shadow-soft"
        style={{ background: `color-mix(in oklab, ${color} 85%, black)` }}
      >
        <Icon className="size-6" />
      </div>
      <span className="text-[10.5px] font-medium text-white/90 drop-shadow">{tr(label)}</span>
    </div>
  );
}

function OverlayDemo() {
  const frame = useRef<HTMLDivElement>(null);
  const [progress, setProgress] = useState(0);
  const [dragging, setDragging] = useState(false);
  const [items, setItems] = useState<FeedItem[]>([]);
  const [sources, setSources] = useState<Source[]>([]);
  const drag = useRef<{ startX: number; base: number; width: number } | null>(null);

  useEffect(() => {
    void feedService.getFeed({ limit: 10 }).then(setItems);
    void feedService.getSources().then(setSources);
  }, []);

  const panelWidth = () => (frame.current?.clientWidth ?? 380) * 0.92;

  const begin = (base: number) => (e: React.PointerEvent) => {
    (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
    drag.current = { startX: e.clientX, base, width: panelWidth() };
    setDragging(true);
  };
  const move = (e: React.PointerEvent) => {
    const d = drag.current;
    if (!d) return;
    setProgress(clamp(d.base + (e.clientX - d.startX) / d.width));
  };
  const end = () => {
    if (!drag.current) return;
    drag.current = null;
    setDragging(false);
    setProgress((p) => (p > SNAP_THRESHOLD ? 1 : 0));
  };

  const isOpen = progress >= 0.99;
  const nameOf = (id: string) => sources.find((s) => s.id === id)?.name ?? id;

  return (
    <MobileShell>
      <PageHeader title={tr("Nakładka")} subtitle={tr("Przeciągnij od lewej krawędzi ekranu, jak w Lawnchair.")} />
      <div className="px-4">
        <div
          ref={frame}
          className="relative mx-auto h-[calc(100dvh-17rem)] min-h-[460px] w-full max-w-[380px] select-none overflow-hidden rounded-[40px] border border-border shadow-card"
          style={{
            background:
              "radial-gradient(120% 80% at 20% 0%, oklch(0.55 0.2 300) 0%, transparent 60%), radial-gradient(100% 70% at 90% 30%, oklch(0.65 0.17 20) 0%, transparent 55%), linear-gradient(180deg, oklch(0.3 0.1 270), oklch(0.18 0.06 260))",
          }}
        >
          {/* Ekran główny */}
          <div className="absolute inset-0 flex flex-col px-5 pt-10 pb-4">
            <div className="text-center text-white">
              <div className="text-5xl font-light tracking-tight">9:41</div>
              <div className="mt-1 text-xs text-white/70">{tr("wtorek, 8 grudnia")}</div>
            </div>
            <div className="mt-8 grid grid-cols-4 gap-y-5">
              {APPS.slice(0, 8).map((a) => (
                <AppIcon key={a.label} {...a} />
              ))}
            </div>
            <div className="mt-auto space-y-3">
              <div className="glass flex items-center gap-2 rounded-full px-4 py-2.5 text-sm text-white/80">
                <Search className="size-4" /> {tr("Szukaj")}
              </div>
              <div className="grid grid-cols-4">
                {APPS.slice(8).concat(APPS[0]!, APPS[1]!).slice(0, 4).map((a, i) => (
                  <AppIcon key={`${a.label}-${i}`} {...a} />
                ))}
              </div>
            </div>
          </div>

          {/* Strefa krawędzi – przechwytuje gest */}
          {!isOpen && (
            <div
              aria-hidden
              className="absolute inset-y-0 left-0 z-20 touch-none"
              style={{ width: EDGE_PX }}
              onPointerDown={begin(0)}
              onPointerMove={move}
              onPointerUp={end}
              onPointerCancel={end}
            >
              <div
                className="absolute top-1/2 left-1 h-16 w-1 -translate-y-1/2 rounded-full bg-white/50"
                style={{ opacity: progress === 0 ? 1 : 0, transition: "opacity .2s" }}
              />
            </div>
          )}

          {/* Scrim */}
          <div
            className="absolute inset-0 z-10 bg-black"
            style={{
              opacity: progress * 0.55,
              pointerEvents: progress > 0.05 ? "auto" : "none",
              transition: dragging ? "none" : "opacity .3s",
            }}
            onClick={() => setProgress(0)}
          />

          {/* Panel feedu */}
          <aside
            role="dialog"
            aria-label="Pioogle Discover"
            aria-hidden={progress === 0}
            className="absolute inset-y-0 left-0 z-30 flex w-[92%] flex-col rounded-r-[32px] bg-background shadow-card"
            style={{
              transform: `translateX(${(progress - 1) * 100}%)`,
              transition: dragging ? "none" : "transform .32s cubic-bezier(.2,.8,.2,1)",
              visibility: progress === 0 && !dragging ? "hidden" : "visible",
            }}
          >
            <header
              className="glass flex touch-none items-center justify-between rounded-tr-[32px] px-5 py-4"
              onPointerDown={begin(1)}
              onPointerMove={move}
              onPointerUp={end}
              onPointerCancel={end}
            >
              <Wordmark small />
              <button aria-label={tr("Zamknij")} onClick={() => setProgress(0)} className="rounded-full p-1.5 text-muted-foreground hover:bg-muted">
                <X className="size-5" />
              </button>
            </header>
            <div className="no-scrollbar flex-1 space-y-3 overflow-y-auto px-4 pt-2 pb-6">
              {items.map(({ article, reasons }) => (
                <article key={article.id} className="flex gap-3 rounded-[22px] border border-border bg-card p-2.5">
                  <div className="size-[72px] shrink-0 overflow-hidden rounded-[16px] bg-muted">
                    {article.imageUrl && (
                      <img
                        src={article.imageUrl}
                        alt=""
                        loading="lazy"
                        className="h-full w-full object-cover"
                        onError={(e) => {
                          (e.currentTarget as HTMLImageElement).style.display = "none";
                        }}
                      />
                    )}
                  </div>
                  <div className="min-w-0 flex-1">
                    <h3 className="line-clamp-2 text-[13.5px] leading-snug font-semibold">{article.title}</h3>
                    <p className="mt-1 truncate text-[11px] text-muted-foreground">
                      {nameOf(article.sourceId)} · {relativeTimePl(article.publishedAt)} · {TOPIC_LABELS[article.topic]}
                    </p>
                    {reasons[0] && (
                      <span className="mt-1 inline-block rounded-full bg-accent px-2 py-0.5 text-[10px] font-semibold text-accent-foreground">
                        {reasons[0]}
                      </span>
                    )}
                  </div>
                </article>
              ))}
            </div>
          </aside>
        </div>

        {/* Odczyt progresu – to samo, co launcher wysyła przez overlayScrollChanged(float) */}
        <div className="mx-auto mt-4 max-w-[380px]">
          <div className="flex items-center justify-between text-xs text-muted-foreground">
            <span>{tr("progres")}</span>
            <span className="font-mono tabular-nums">{progress.toFixed(2)}</span>
          </div>
          <div className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-muted">
            <div className="h-full rounded-full" style={{ width: `${progress * 100}%`, background: "var(--gradient-brand)" }} />
          </div>
          <p className="mt-2 text-xs text-muted-foreground">
            {tr("Puszczenie powyżej {n} otwiera feed, poniżej cofa. Możesz też przeciągnąć nagłówek panelu w lewo.", { n: SNAP_THRESHOLD })}
          </p>
        </div>
      </div>
    </MobileShell>
  );
}
