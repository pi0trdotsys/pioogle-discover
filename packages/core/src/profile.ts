import type { FeedEvent, UserProfile } from "./types.ts";

export function emptyProfile(now = Date.now()): UserProfile {
  return { topicAffinity: {}, sourceBias: {}, hiddenSources: [], mutedKeywords: [], updatedAt: now };
}

const clamp = (x: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, x));

/** Siła sygnału (zmiana powinowactwa) dla zdarzenia. */
function delta(e: FeedEvent): number {
  switch (e.type) {
    case "view":
      return 0.002;
    case "click":
      return 0.05;
    case "dwell":
      return clamp((e.seconds ?? 0) / 60, 0, 1) * 0.08; // do 0.08 za minutę czytania
    case "like":
      return 0.12;
    case "hide":
      return -0.15;
    case "mute_source":
      return 0;
  }
}

const HALF_LIFE_DAYS = 30;

/**
 * Czyste (niemutujące) przeliczenie profilu. Profil zbiega ku neutralnemu (0.5 / 1.0)
 * z połowicznym zanikiem co 30 dni, żeby stare nawyki nie "przyklejały się" na zawsze.
 */
export function applyEvents(profile: UserProfile, events: FeedEvent[], now = Date.now()): UserProfile {
  const days = Math.max(0, (now - profile.updatedAt) / 86_400_000);
  const keep = Math.pow(0.5, days / HALF_LIFE_DAYS);

  const topicAffinity: UserProfile["topicAffinity"] = {};
  for (const [t, v] of Object.entries(profile.topicAffinity)) {
    topicAffinity[t as keyof typeof topicAffinity] = 0.5 + (v! - 0.5) * keep;
  }
  const sourceBias: Record<string, number> = {};
  for (const [s, v] of Object.entries(profile.sourceBias)) sourceBias[s] = 1 + (v - 1) * keep;
  const hidden = new Set(profile.hiddenSources);

  for (const e of events) {
    if (e.type === "mute_source") {
      hidden.add(e.article.sourceId);
      continue;
    }
    const d = delta(e);
    const cur = topicAffinity[e.article.topic] ?? 0.5;
    topicAffinity[e.article.topic] = clamp(cur + d, 0.02, 0.98);
    const sb = sourceBias[e.article.sourceId] ?? 1;
    sourceBias[e.article.sourceId] = clamp(sb + d * 2, 0.3, 2);
  }

  return { ...profile, topicAffinity, sourceBias, hiddenSources: [...hidden], updatedAt: now };
}
