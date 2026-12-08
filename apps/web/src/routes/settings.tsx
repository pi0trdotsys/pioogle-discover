import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { tr } from "@/lib/i18n";
import { useEffect, useState } from "react";
import { toast } from "sonner";
import { Moon, ShieldCheck, Sun, X } from "lucide-react";
import { MobileShell } from "@/components/pioogle/BottomNav";
import { PageHeader } from "@/components/pioogle/PageHeader";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { feedService } from "@/lib/feedService";
import { getLang, setLang } from "@/lib/i18n";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/settings")({
  head: () => ({
    meta: [
      { title: "Ustawienia — Pioogle Discover" },
      { name: "description", content: "Wyciszone słowa, motyw i prywatność." },
      { property: "og:title", content: "Ustawienia — Pioogle Discover" },
      { property: "og:description", content: "Wyciszone słowa, motyw i prywatność." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: SettingsPage,
});

const THEME_KEY = "pioogle.theme";
type Theme = "dark" | "light";

function applyTheme(t: Theme) {
  document.documentElement.classList.toggle("dark", t === "dark");
  try {
    localStorage.setItem(THEME_KEY, t);
  } catch {
    /* tryb prywatny – pomijamy */
  }
}

function SettingsPage() {
  const navigate = useNavigate();
  const [muted, setMuted] = useState<string[]>([]);
  const [word, setWord] = useState("");
  const [theme, setTheme] = useState<Theme>("dark");

  useEffect(() => {
    setTheme(document.documentElement.classList.contains("dark") ? "dark" : "light");
    void feedService.getProfile().then((p) => setMuted(p.mutedKeywords));
  }, []);

  const addWord = async (e: React.FormEvent) => {
    e.preventDefault();
    const w = word.trim().toLowerCase();
    if (!w) return;
    await feedService.addMutedKeyword(w);
    setMuted((m) => (m.includes(w) ? m : [...m, w]));
    setWord("");
  };
  const removeWord = async (w: string) => {
    await feedService.removeMutedKeyword(w);
    setMuted((m) => m.filter((x) => x !== w));
  };
  const choose = (t: Theme) => {
    setTheme(t);
    applyTheme(t);
  };
  const clear = async () => {
    await feedService.clearProfile();
    setMuted([]);
    toast.success(tr("Profil wyczyszczony"));
    await navigate({ to: "/" });
  };

  return (
    <MobileShell>
      <PageHeader title={tr("Ustawienia")} />
      <div className="space-y-4 px-4">
        <section className="rounded-[28px] border border-border bg-card p-4 shadow-card">
          <h2 className="text-sm font-semibold">{tr("Wyciszone słowa")}</h2>
          <p className="mt-0.5 text-xs text-muted-foreground">{tr("Wpisy zawierające te słowa nie pojawią się w feedzie.")}</p>
          <form onSubmit={addWord} className="mt-3 flex gap-2">
            <Input value={word} onChange={(e) => setWord(e.target.value)} placeholder={tr("np. plotki")} className="rounded-2xl" />
            <Button type="submit" className="rounded-full">{tr("Dodaj")}</Button>
          </form>
          <ul className="mt-3 flex flex-wrap gap-2">
            {muted.length === 0 && <li className="text-xs text-muted-foreground">{tr("Brak wyciszonych słów.")}</li>}
            {muted.map((w) => (
              <li key={w} className="flex items-center gap-1 rounded-full bg-accent py-1 pr-1 pl-3 text-xs font-semibold text-accent-foreground">
                {w}
                <button aria-label={tr("Usuń {w}", { w })} onClick={() => void removeWord(w)} className="rounded-full p-1 hover:bg-background/40">
                  <X className="size-3.5" />
                </button>
              </li>
            ))}
          </ul>
        </section>

        <section className="rounded-[28px] border border-border bg-card p-4 shadow-card">
          <h2 className="text-sm font-semibold">{tr("Motyw")}</h2>
          <div role="radiogroup" aria-label={tr("Motyw")} className="mt-3 grid grid-cols-2 gap-2">
            {([
              ["dark", tr("Ciemny"), Moon],
              ["light", tr("Jasny"), Sun],
            ] as const).map(([id, label, Icon]) => (
              <button
                key={id}
                role="radio"
                aria-checked={theme === id}
                onClick={() => choose(id)}
                className={cn(
                  "flex items-center justify-center gap-2 rounded-full border py-2.5 text-sm font-semibold transition-colors",
                  theme === id ? "border-primary bg-accent text-accent-foreground" : "border-border text-muted-foreground",
                )}
              >
                <Icon className="size-4" /> {label}
              </button>
            ))}
          </div>
        </section>

        <section className="rounded-[28px] border border-border bg-card p-4 shadow-card">
          <h2 className="text-sm font-semibold">{tr("Język")}</h2>
          <div role="radiogroup" aria-label={tr("Język")} className="mt-3 grid grid-cols-2 gap-2">
            {(["pl", "en"] as const).map((l) => (
              <button
                key={l}
                role="radio"
                aria-checked={getLang() === l}
                onClick={() => setLang(l)}
                className={cn(
                  "rounded-full border py-2.5 text-sm font-semibold transition-colors",
                  getLang() === l ? "border-primary bg-accent text-accent-foreground" : "border-border text-muted-foreground",
                )}
              >
                {l === "pl" ? "Polski" : "English"}
              </button>
            ))}
          </div>
        </section>

        <section className="rounded-[28px] border border-border bg-card p-4 shadow-card">
          <div className="flex items-start gap-3">
            <ShieldCheck className="mt-0.5 size-5 shrink-0 text-brand-mint" />
            <div>
              <h2 className="text-sm font-semibold">{tr("Profil zostaje na tym urządzeniu")}</h2>
              <p className="mt-0.5 text-xs text-muted-foreground">
                {tr("Twoje zainteresowania liczymy lokalnie. Nie ma konta, śledzenia ani wysyłania historii na serwer.")}
              </p>
            </div>
          </div>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="destructive" className="mt-4 w-full rounded-full">{tr("Wyczyść profil")}</Button>
            </AlertDialogTrigger>
            <AlertDialogContent className="rounded-[28px]">
              <AlertDialogHeader>
                <AlertDialogTitle>{tr("Wyczyścić profil?")}</AlertDialogTitle>
                <AlertDialogDescription>
                  {tr("Usuniemy zainteresowania, wyciszone słowa, własne źródła i wagi. Tej operacji nie można cofnąć.")}
                </AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel className="rounded-full">{tr("Anuluj")}</AlertDialogCancel>
                <AlertDialogAction className="rounded-full" onClick={() => void clear()}>{tr("Wyczyść")}</AlertDialogAction>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </section>
      </div>
    </MobileShell>
  );
}
