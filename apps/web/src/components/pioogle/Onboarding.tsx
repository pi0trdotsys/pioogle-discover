import { useState } from "react";
import { tr } from "@/lib/i18n";
import { Check } from "lucide-react";
import { Button } from "@/components/ui/button";
import { ALL_TOPICS, TOPIC_LABELS } from "@/lib/topics";
import type { Topic } from "@/lib/types";
import { cn } from "@/lib/utils";
import { Wordmark } from "./Wordmark";

const CHOICES = ALL_TOPICS.filter((t) => t !== "other");

export function Onboarding({ onDone }: { onDone: (topics: Topic[]) => void }) {
  const [picked, setPicked] = useState<Topic[]>([]);
  const toggle = (t: Topic) => setPicked((p) => (p.includes(t) ? p.filter((x) => x !== t) : [...p, t]));
  const ready = picked.length >= 3;
  return (
    <div className="mx-auto flex min-h-dvh max-w-[430px] flex-col px-6 pt-14 pb-8">
      <Wordmark />
      <h1 className="mt-8 text-3xl font-bold leading-tight tracking-tight">{tr("Co cię ciekawi?")}</h1>
      <p className="mt-2 text-muted-foreground">{tr("Wybierz co najmniej 3 tematy. Bez konta — profil zostaje na tym urządzeniu.")}</p>
      <div className="mt-8 grid grid-cols-2 gap-3">
        {CHOICES.map((t, i) => {
          const on = picked.includes(t);
          return (
            <button
              key={t}
              onClick={() => toggle(t)}
              aria-pressed={on}
              style={{ animationDelay: `${i * 40}ms` }}
              className={cn(
                "animate-spring-in flex items-center justify-between rounded-[24px] border px-4 py-4 text-left font-semibold shadow-soft transition-all active:scale-95",
                on ? "border-primary bg-accent text-accent-foreground" : "border-border bg-card",
              )}
            >
              {TOPIC_LABELS[t]}
              {on && <Check className="size-4" />}
            </button>
          );
        })}
      </div>
      <div className="mt-auto pt-8">
        <Button disabled={!ready} onClick={() => onDone(picked)} className="h-14 w-full rounded-[24px] text-base font-semibold">
          {ready ? tr("Zaczynamy") : tr("Wybierz jeszcze {n}", { n: 3 - picked.length })}
        </Button>
      </div>
    </div>
  );
}
