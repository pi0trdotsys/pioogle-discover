import type { Article, FeedItem, Source, UserProfile } from "./types.ts";
import { clusterArticles } from "./dedupe.ts";

export interface FeedOptions {
  limit?: number;
  /** Czas połowicznego zaniku świeżości w godzinach. */
  freshnessHalfLifeH?: number;
  /** Kara za kolejny wpis z tego samego źródła (MMR-podobna dywersyfikacja). */
  sourceRepeatPenalty?: number;
  /** Maks. wiek artykułu w godzinach. */
  maxAgeH?: number;
}

const DEFAULTS: Required<FeedOptions> = {
  limit: 30,
  freshnessHalfLifeH: 12,
  sourceRepeatPenalty: 0.25,
  maxAgeH: 72,
};

function isMuted(a: Article, profile: UserProfile): boolean {
  if (profile.mutedKeywords.length === 0) return false;
  const hay = `${a.title} ${a.summary}`.toLowerCase();
  return profile.mutedKeywords.some((k) => hay.includes(k.toLowerCase()));
}

/**
 * Pipeline: filtr (wiek / ukryte źródła / wyciszone słowa) → klastrowanie duplikatów →
 * scoring (świeżość × źródło × powinowactwo + bonus za pokrycie) → zachłanna dywersyfikacja.
 * Funkcja jest deterministyczna i czysta – łatwa do testowania i do uruchomienia na brzegu (Workers).
 */
export function buildFeed(
  articles: Article[],
  sources: Source[],
  profile: UserProfile,
  now: number = Date.now(),
  options: FeedOptions = {},
): FeedItem[] {
  const o = { ...DEFAULTS, ...options };
  const srcById = new Map(sources.map((s) => [s.id, s]));
  const nameOf = (id: string) => srcById.get(id)?.name ?? id;

  const eligible = articles.filter(
    (a) =>
      !profile.hiddenSources.includes(a.sourceId) &&
      !isMuted(a, profile) &&
      (now - a.publishedAt) / 3_600_000 <= o.maxAgeH,
  );

  const scored = clusterArticles(eligible).map((c) => {
    const a = c.lead;
    const ageH = Math.max(0, (now - a.publishedAt) / 3_600_000);
    const freshness = Math.pow(0.5, ageH / o.freshnessHalfLifeH);
    const srcWeight = srcById.get(a.sourceId)?.weight ?? 0.7;
    const bias = profile.sourceBias[a.sourceId] ?? 1;
    const affinity = profile.topicAffinity[a.topic] ?? 0.5;
    const coverage = 1 + Math.min(c.others.length, 4) * 0.08; // temat opisany przez wielu = ważniejszy

    const score = freshness * srcWeight * bias * (0.5 + affinity) * coverage;

    const reasons: string[] = [];
    if (freshness > 0.7) reasons.push("Świeże");
    if (affinity > 0.6) reasons.push(`Lubisz: ${a.topic}`);
    if (bias > 1.15) reasons.push(`Często czytasz: ${nameOf(a.sourceId)}`);
    if (c.others.length >= 2) reasons.push(`Opisuje ${c.others.length + 1} źródeł`);
    if (reasons.length === 0) reasons.push("Popularne w Twoich źródłach");

    const item: FeedItem = {
      article: a,
      score,
      reasons,
      alsoCoveredBy: [...new Set(c.others.map((x) => nameOf(x.sourceId)))],
    };
    return item;
  });

  // Zachłanny wybór z karą za powtórzenia źródła.
  const pool = [...scored];
  const picked: FeedItem[] = [];
  const perSource = new Map<string, number>();
  while (picked.length < o.limit && pool.length > 0) {
    let bi = 0;
    let bs = -Infinity;
    for (let i = 0; i < pool.length; i++) {
      const it = pool[i]!;
      const n = perSource.get(it.article.sourceId) ?? 0;
      const adj = it.score * Math.pow(1 - o.sourceRepeatPenalty, n);
      if (adj > bs) {
        bs = adj;
        bi = i;
      }
    }
    const [chosen] = pool.splice(bi, 1);
    perSource.set(chosen!.article.sourceId, (perSource.get(chosen!.article.sourceId) ?? 0) + 1);
    picked.push({ ...chosen!, score: bs });
  }
  return picked;
}
