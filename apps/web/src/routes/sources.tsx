import { createFileRoute } from "@tanstack/react-router";
import { tr } from "@/lib/i18n";
import { useCallback, useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import { FileUp, Plus } from "lucide-react";
import { MobileShell } from "@/components/pioogle/BottomNav";
import { PageHeader } from "@/components/pioogle/PageHeader";
import { SourceBadge } from "@/components/pioogle/SourceBadge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Slider } from "@/components/ui/slider";
import { Switch } from "@/components/ui/switch";
import { feedService, parseOpml } from "@/lib/feedService";
import { TOPIC_LABELS } from "@/lib/topics";
import type { Source } from "@/lib/types";

export const Route = createFileRoute("/sources")({
  head: () => ({
    meta: [
      { title: "Źródła — Pioogle Discover" },
      { name: "description", content: "Zarządzaj źródłami, wagami, własnym RSS i importem OPML." },
      { property: "og:title", content: "Źródła — Pioogle Discover" },
      { property: "og:description", content: "Zarządzaj źródłami, wagami, własnym RSS i importem OPML." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: SourcesPage,
});

function isHttpUrl(s: string): boolean {
  try {
    const u = new URL(s);
    return u.protocol === "http:" || u.protocol === "https:";
  } catch {
    return false;
  }
}

function SourcesPage() {
  const [sources, setSources] = useState<Source[]>([]);
  const [hidden, setHidden] = useState<string[]>([]);
  const [name, setName] = useState("");
  const [url, setUrl] = useState("");
  const fileRef = useRef<HTMLInputElement>(null);

  const reload = useCallback(async () => {
    const [s, p] = await Promise.all([feedService.getSources(), feedService.getProfile()]);
    setSources(s);
    setHidden(p.hiddenSources);
  }, []);
  useEffect(() => {
    void reload();
  }, [reload]);

  const toggle = async (id: string, on: boolean) => {
    await feedService.setSourceHidden(id, !on);
    await reload();
  };
  const setWeight = (id: string, w: number) => setSources((list) => list.map((s) => (s.id === id ? { ...s, weight: w } : s)));

  const add = async (e: React.FormEvent) => {
    e.preventDefault();
    const feedUrl = url.trim();
    if (!isHttpUrl(feedUrl)) {
      toast.error(tr("Podaj poprawny adres http(s) kanału RSS"));
      return;
    }
    let label = name.trim();
    if (!label) label = new URL(feedUrl).hostname.replace(/^www\./, "");
    await feedService.addSource({ name: label, feedUrl });
    setName("");
    setUrl("");
    toast.success(tr("Dodano: {x}", { x: label }));
    await reload();
  };

  const importOpml = async (file: File) => {
    try {
      const entries = parseOpml(await file.text()).filter((o) => isHttpUrl(o.feedUrl));
      if (entries.length === 0) {
        toast.error(tr("W pliku nie znaleziono żadnych kanałów"));
        return;
      }
      for (const o of entries) await feedService.addSource(o);
      toast.success(tr("Zaimportowano {n} źródeł", { n: entries.length }));
      await reload();
    } catch {
      toast.error(tr("Nie udało się odczytać pliku OPML"));
    }
  };

  return (
    <MobileShell>
      <PageHeader title={tr("Źródła")} subtitle={tr("Wybierz, skąd czytasz i jak bardzo im ufasz.")} />
      <div className="space-y-4 px-4">
        <form onSubmit={add} className="space-y-2.5 rounded-[28px] border border-border bg-card p-4 shadow-card">
          <h2 className="text-sm font-semibold">{tr("Dodaj własny RSS")}</h2>
          <Input value={name} onChange={(e) => setName(e.target.value)} placeholder={tr("Nazwa (opcjonalnie)")} className="rounded-2xl" />
          <Input
            value={url}
            onChange={(e) => setUrl(e.target.value)}
            placeholder="https://example.com/feed.xml"
            inputMode="url"
            className="rounded-2xl"
          />
          <div className="flex gap-2">
            <Button type="submit" className="flex-1 rounded-full">
              <Plus /> {tr("Dodaj")}
            </Button>
            <Button type="button" variant="secondary" className="flex-1 rounded-full" onClick={() => fileRef.current?.click()}>
              <FileUp /> Import OPML
            </Button>
            <input
              ref={fileRef}
              type="file"
              accept=".opml,.xml,text/xml,application/xml"
              className="hidden"
              onChange={(e) => {
                const f = e.target.files?.[0];
                if (f) void importOpml(f);
                e.target.value = "";
              }}
            />
          </div>
        </form>

        <ul className="space-y-3">
          {sources.map((s) => {
            const on = !hidden.includes(s.id);
            return (
              <li key={s.id} className="rounded-[24px] border border-border bg-card p-4">
                <div className="flex items-center gap-3">
                  <SourceBadge name={s.name} />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-semibold">{s.name}</p>
                    <p className="truncate text-[11px] text-muted-foreground">
                      {TOPIC_LABELS[s.defaultTopic]} · {s.lang.toUpperCase()}
                    </p>
                  </div>
                  <Switch checked={on} onCheckedChange={(v) => void toggle(s.id, v)} aria-label={tr("Włącz źródło {x}", { x: s.name })} />
                </div>
                <div className={on ? "mt-3 flex items-center gap-3" : "mt-3 flex items-center gap-3 opacity-40"}>
                  <span className="w-12 text-[11px] text-muted-foreground">{tr("Waga")}</span>
                  <Slider
                    value={[s.weight]}
                    min={0}
                    max={2}
                    step={0.1}
                    disabled={!on}
                    onValueChange={([v]) => setWeight(s.id, v ?? s.weight)}
                    onValueCommit={([v]) => void feedService.setSourceWeight(s.id, v ?? s.weight)}
                    aria-label={tr("Waga źródła {x}", { x: s.name })}
                  />
                  <span className="w-8 text-right font-mono text-xs tabular-nums">{s.weight.toFixed(1)}</span>
                </div>
              </li>
            );
          })}
        </ul>
      </div>
    </MobileShell>
  );
}
