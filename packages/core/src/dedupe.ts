import type { Article } from "./types.ts";
import { storyTokens } from "./normalize.ts";

export interface Cluster {
  /** Reprezentant klastra (najnowszy wpis). */
  lead: Article;
  others: Article[];
}

/**
 * Podobieństwo tytułów 0..1. Dwie reguły: Jaccard (zbiory podobnej wielkości) oraz zawieranie (krótszy tytuł prawie
 * w całości mieści się w dłuższym, np. "iPhone 18 z nowym chipem" vs "Apple pokazał iPhone 18 z nowym chipem A20").
 * Zawieranie wymaga min. 4 wspólnych słów, żeby nie sklejać krótkich, ogólnych tytułów.
 */
export function similarity(a: Set<string>, b: Set<string>): number {
  if (a.size === 0 || b.size === 0) return 0;
  let inter = 0;
  for (const t of a) if (b.has(t)) inter++;
  const jaccard = inter / (a.size + b.size - inter);
  const small = Math.min(a.size, b.size);
  const containment = small >= 4 && inter >= 4 ? (inter / small) * 0.9 : 0;
  return Math.max(jaccard, containment);
}

/**
 * Grupuje artykuły o tym samym wydarzeniu (ten sam URL lub bardzo podobny tytuł).
 * Złożoność O(n·k) względem liczby klastrów – wystarcza dla kilkuset wpisów na odświeżenie.
 */
export function clusterArticles(articles: Article[], threshold = 0.6): Cluster[] {
  const sorted = [...articles].sort((a, b) => b.publishedAt - a.publishedAt);
  const clusters: { cluster: Cluster; tokens: Set<string> }[] = [];
  const byUrl = new Map<string, Cluster>();
  const byKey = new Map<string, Cluster>();

  for (const art of sorted) {
    const dup = byUrl.get(art.url);
    if (dup) continue; // identyczny URL z innego feedu – pomijamy

    const keyed = art.storyKey ? byKey.get(art.storyKey) : undefined;
    if (keyed) {
      keyed.others.push(art);
      byUrl.set(art.url, keyed);
      continue;
    }

    const tokens = storyTokens(art.title);
    let target: Cluster | undefined;
    let best = 0;
    for (const c of clusters) {
      const sim = similarity(tokens, c.tokens);
      if (sim >= threshold && sim > best) {
        best = sim;
        target = c.cluster;
      }
    }
    if (target) {
      target.others.push(art);
    } else {
      const cluster: Cluster = { lead: art, others: [] };
      clusters.push({ cluster, tokens });
      byUrl.set(art.url, cluster);
      if (art.storyKey) byKey.set(art.storyKey, cluster);
      continue;
    }
    byUrl.set(art.url, target);
  }
  return clusters.map((c) => c.cluster);
}
