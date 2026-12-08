import type { Topic } from "./types";
import { getLang, type Lang } from "./i18n";

const LABELS: Record<Lang, Record<Topic, string>> = {
  pl: {
    tech: "Technologia", world: "Świat", poland: "Polska", business: "Biznes", science: "Nauka",
    sport: "Sport", culture: "Kultura", gaming: "Gaming", health: "Zdrowie", other: "Inne",
  },
  en: {
    tech: "Technology", world: "World", poland: "Poland", business: "Business", science: "Science",
    sport: "Sports", culture: "Culture", gaming: "Gaming", health: "Health", other: "Other",
  },
};

const SHORT: Record<Lang, Record<Topic, string>> = {
  pl: {
    tech: "tech", world: "świat", poland: "Polska", business: "biznes", science: "nauka",
    sport: "sport", culture: "kultura", gaming: "gaming", health: "zdrowie", other: "inne",
  },
  en: {
    tech: "tech", world: "world", poland: "Poland", business: "business", science: "science",
    sport: "sports", culture: "culture", gaming: "gaming", health: "health", other: "other",
  },
};

/** Odczyt zawsze w aktualnym języku (Proxy, więc miejsca użycia `TOPIC_LABELS[t]` się nie zmieniają). */
export const TOPIC_LABELS = new Proxy({} as Record<Topic, string>, {
  get: (_t, k) => LABELS[getLang()][k as Topic],
});

export const TOPIC_SHORT = new Proxy({} as Record<Topic, string>, {
  get: (_t, k) => SHORT[getLang()][k as Topic],
});

export const ALL_TOPICS = Object.keys(LABELS.pl) as Topic[];

export function relativeTimePl(ts: number, now = Date.now()): string {
  const en = getLang() === "en";
  const min = Math.max(1, Math.round((now - ts) / 60000));
  if (min < 60) return en ? `${min} min ago` : `${min} min temu`;
  const h = Math.round(min / 60);
  if (h < 24) return en ? `${h} h ago` : `${h} godz. temu`;
  const d = Math.round(h / 24);
  if (en) return d === 1 ? "yesterday" : `${d} days ago`;
  return d === 1 ? "wczoraj" : `${d} dni temu`;
}

/** Liczba mnoga słowa „źródło” / „source”. */
export function sourcesPl(n: number): string {
  if (getLang() === "en") return n === 1 ? "source" : "sources";
  if (n === 1) return "źródło";
  const m10 = n % 10;
  const m100 = n % 100;
  if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return "źródła";
  return "źródeł";
}
