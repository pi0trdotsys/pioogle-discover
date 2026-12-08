import { createFileRoute } from "@tanstack/react-router";
import { tr } from "@/lib/i18n";
import { useCallback, useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import { CheckCircle2, Loader2 } from "lucide-react";
import { MobileShell } from "@/components/pioogle/BottomNav";
import { Wordmark } from "@/components/pioogle/Wordmark";
import { Onboarding } from "@/components/pioogle/Onboarding";
import { FeedCard, type CardAction } from "@/components/pioogle/FeedCard";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Drawer, DrawerContent, DrawerDescription, DrawerHeader, DrawerTitle } from "@/components/ui/drawer";
import { Input } from "@/components/ui/input";
import { feedService } from "@/lib/feedService";
import { ALL_TOPICS, TOPIC_LABELS } from "@/lib/topics";
import type { FeedItem, Source, Topic } from "@/lib/types";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/")({
  head: () => ({
    meta: [
      { title: "Pioogle Discover" },
      { name: "description", content: "Twój lepszy feed wiadomości." },
      { property: "og:title", content: "Pioogle Discover" },
      { property: "og:description", content: "Twój lepszy feed wiadomości." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Index,
});

const PULL_MAX = 88;
const PULL_TRIGGER = 64;

function Index() {
  const [onboarded, setOnboarded] = useState<boolean | null>(null);
  const [items, setItems] = useState<FeedItem[]>([]);
  const [sources, setSources] = useState<Source[]>([]);
  const [topic, setTopic] = useState<Topic | "all">("all");
  const [why, setWhy] = useState<FeedItem | null>(null);
  const [muteFor, setMuteFor] = useState<FeedItem | null>(null);
  const [muteWord, setMuteWord] = useState("");
  const [pull, setPull] = useState(0);
  const [refreshing, setRefreshing] = useState(false);
  const touchY = useRef<number | null>(null);

  const load = useCallback(async () => {
    const [feed, src] = await Promise.all([feedService.getFeed(), feedService.getSources()]);
    setItems(feed);
    setSources(src);
  }, []);

  useEffect(() => {
    void feedService.isOnboarded().then((o) => {
      setOnboarded(o);
      if (o) void load();
    });
  }, [load]);

  const refresh = async () => {
    setRefreshing(true);
    setPull(PULL_TRIGGER);
    await Promise.all([load(), new Promise((r) => setTimeout(r, 700))]);
    setRefreshing(false);
    setPull(0);
    toast(tr("Odświeżono"));
  };

  const onTouchStart = (e: React.TouchEvent) => {
    touchY.current = window.scrollY <= 0 && !refreshing ? (e.touches[0]?.clientY ?? null) : null;
  };
  const onTouchMove = (e: React.TouchEvent) => {
    if (touchY.current === null) return;
    const dy = (e.touches[0]?.clientY ?? 0) - touchY.current;
    if (dy > 0 && window.scrollY <= 0) setPull(Math.min(PULL_MAX, dy * 0.5));
    else if (dy <= 0) setPull(0);
  };
  const onTouchEnd = () => {
    if (touchY.current === null) return;
    touchY.current = null;
    if (pull >= PULL_TRIGGER) void refresh();
    else setPull(0);
  };

  if (onboarded === null) return null;
  if (!onboarded) {
    return (
      <Onboarding
        onDone={async (t) => {
          await feedService.setTopicAffinity(t);
          setOnboarded(true);
          await load();
        }}
      />
    );
  }

  const act = async (it: FeedItem, a: CardAction) => {
    const ev = { article: it.article, at: Date.now() };
    if (a === "why") {
      setWhy(it);
      return;
    }
    if (a === "mute") {
      setMuteFor(it);
      setMuteWord("");
      return;
    }
    if (a === "less") await feedService.record({ ...ev, type: "hide" });
    else if (a === "hideSource") await feedService.setSourceHidden(it.article.sourceId, true);
    else if (a === "like") await feedService.record({ ...ev, type: "like" });
    else if (a === "open") await feedService.record({ ...ev, type: "click" });
    // "like" i "open" nie zmieniają kolejności od razu, żeby karta nie uciekła spod palca
    if (a === "less" || a === "hideSource") {
      toast(a === "less" ? tr("Pokażemy mniej takich") : tr("Źródło ukryte"));
      await load();
    }
  };

  const submitMute = async () => {
    const w = muteWord.trim();
    if (!w) return;
    await feedService.addMutedKeyword(w);
    setMuteFor(null);
    toast(tr("Wyciszono: {w}", { w: w.toLowerCase() }));
    await load();
  };

  const present = new Set(items.map((i) => i.article.topic));
  const topics = ALL_TOPICS.filter((t) => present.has(t));
  const visible = topic === "all" ? items : items.filter((i) => i.article.topic === topic);
  const nameOf = (id: string) => sources.find((s) => s.id === id)?.name ?? id;

  return (
    <MobileShell>
      <header className="glass sticky top-0 z-30">
        <div className="px-5 pt-4 pb-3">
          <Wordmark />
        </div>
        <div role="tablist" aria-label={tr("Tematy")} className="no-scrollbar flex gap-2 overflow-x-auto px-4 pb-3">
          {(["all", ...topics] as const).map((t) => (
            <button
              key={t}
              role="tab"
              aria-selected={topic === t}
              onClick={() => setTopic(t)}
              className={cn(
                "shrink-0 rounded-full border px-3.5 py-1.5 text-xs font-semibold transition-colors",
                topic === t ? "border-transparent bg-primary text-primary-foreground" : "border-border text-muted-foreground",
              )}
            >
              {t === "all" ? tr("Dla Ciebie") : TOPIC_LABELS[t]}
            </button>
          ))}
        </div>
      </header>

      <div onTouchStart={onTouchStart} onTouchMove={onTouchMove} onTouchEnd={onTouchEnd} onTouchCancel={onTouchEnd}>
        <div
          aria-live="polite"
          className="flex items-center justify-center overflow-hidden text-xs text-muted-foreground"
          style={{ height: pull, transition: touchY.current === null ? "height .25s" : "none" }}
        >
          {refreshing ? (
            <Loader2 className="size-5 animate-spin" />
          ) : pull >= PULL_TRIGGER ? (
            tr("Puść, aby odświeżyć")
          ) : pull > 8 ? (
            tr("Pociągnij, aby odświeżyć")
          ) : null}
        </div>
        <div className="flex flex-col gap-5 px-4 pt-2">
          {visible.length === 0 && (
            <p className="py-16 text-center text-sm text-muted-foreground">{tr("Brak wpisów w tym temacie.")}</p>
          )}
          {visible.map((it, i) => (
            <FeedCard
              key={it.article.id}
              item={it}
              index={i}
              {...(sources.find((s) => s.id === it.article.sourceId) ? { source: sources.find((s) => s.id === it.article.sourceId)! } : {})}
              onAction={(a) => void act(it, a)}
            />
          ))}
        </div>
      </div>

      {/* Dlaczego widzę ten wpis? */}
      <Drawer open={why !== null} onOpenChange={(o) => !o && setWhy(null)}>
        <DrawerContent className="rounded-t-[32px]">
          <DrawerHeader className="text-left">
            <DrawerTitle>{tr("Dlaczego widzę ten wpis?")}</DrawerTitle>
            <DrawerDescription className="line-clamp-2">{why?.article.title}</DrawerDescription>
          </DrawerHeader>
          <ul className="space-y-2.5 px-4 pb-2">
            {(why?.reasons.length ? why.reasons : [tr("Popularne w Twoich źródłach")]).map((r) => (
              <li key={r} className="flex items-center gap-2.5 text-sm">
                <CheckCircle2 className="size-5 shrink-0 text-brand-mint" />
                {r}
              </li>
            ))}
          </ul>
          <p className="px-4 pt-3 pb-6 text-xs text-muted-foreground">
            {why && `${nameOf(why.article.sourceId)} · ${tr("wynik rankingu")} ${why.score.toFixed(2)}. `}
            {tr("Ranking liczymy na tym urządzeniu. Nic nie wysyłamy na serwer.")}
          </p>
        </DrawerContent>
      </Drawer>

      {/* Wycisz słowo */}
      <Dialog open={muteFor !== null} onOpenChange={(o) => !o && setMuteFor(null)}>
        <DialogContent className="rounded-[28px]">
          <DialogHeader>
            <DialogTitle>{tr("Wycisz słowo")}</DialogTitle>
            <DialogDescription>{tr("Wpisy z tym słowem znikną z feedu. Zmienisz to w Ustawieniach.")}</DialogDescription>
          </DialogHeader>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              void submitMute();
            }}
          >
            <Input autoFocus value={muteWord} onChange={(e) => setMuteWord(e.target.value)} placeholder={tr("np. plotki")} className="rounded-2xl" />
            <DialogFooter className="mt-4">
              <Button type="button" variant="secondary" className="rounded-full" onClick={() => setMuteFor(null)}>{tr("Anuluj")}</Button>
              <Button type="submit" className="rounded-full" disabled={!muteWord.trim()}>{tr("Wycisz")}</Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </MobileShell>
  );
}
