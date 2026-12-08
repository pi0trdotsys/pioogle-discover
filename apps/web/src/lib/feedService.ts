import type { Article, FeedEvent, FeedItem, Source, Topic, UserProfile } from "./types";
import { MOCK_ARTICLES, MOCK_SOURCES } from "./mockData";
import { TOPIC_SHORT, sourcesPl } from "./topics";
import { ARTICLES_EN } from "./mockData.en";
import { getLang, tr } from "./i18n";

/** Contract to be swapped later for the real @pioogle/core package. */
export interface FeedService {
  getFeed(opts?: { limit?: number }): Promise<FeedItem[]>;
  record(event: FeedEvent): Promise<void>;
  getProfile(): Promise<UserProfile>;
  setSourceHidden(sourceId: string, hidden: boolean): Promise<void>;
  addMutedKeyword(k: string): Promise<void>;
}

/** Mockup-only extras used by the settings/sources screens. */
export interface PioogleService extends FeedService {
  getSources(): Promise<Source[]>;
  setSourceWeight(sourceId: string, weight: number): Promise<void>;
  addSource(src: { name: string; feedUrl: string; defaultTopic?: Topic }): Promise<Source>;
  removeMutedKeyword(k: string): Promise<void>;
  setTopicAffinity(topics: Topic[]): Promise<void>;
  clearProfile(): Promise<void>;
  isOnboarded(): Promise<boolean>;
}

const PROFILE_KEY = "pioogle.profile.v1";
const SOURCES_KEY = "pioogle.customSources.v1";
const WEIGHTS_KEY = "pioogle.sourceWeights.v1";

export const emptyProfile = (): UserProfile => ({
  topicAffinity: {},
  sourceBias: {},
  hiddenSources: [],
  mutedKeywords: [],
  updatedAt: Date.now(),
});

export interface Storage {
  get(key: string): string | null;
  set(key: string, value: string): void;
  remove(key: string): void;
}

const browserStorage: Storage = {
  get: (k) => (typeof localStorage === "undefined" ? null : localStorage.getItem(k)),
  set: (k, v) => typeof localStorage !== "undefined" && localStorage.setItem(k, v),
  remove: (k) => typeof localStorage !== "undefined" && localStorage.removeItem(k),
};

const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));

/** Affinity change per event type. */
export const EVENT_DELTA: Record<FeedEvent["type"], number> = {
  view: 0.01,
  click: 0.1,
  dwell: 0, // computed from seconds
  like: 0.2,
  hide: -0.3,
  mute_source: 0,
};

export function createMockFeedService(storage: Storage = browserStorage, now: () => number = Date.now): PioogleService {
  const read = <T>(k: string, fallback: T): T => {
    try {
      const raw = storage.get(k);
      return raw ? (JSON.parse(raw) as T) : fallback;
    } catch {
      return fallback;
    }
  };
  const loadProfile = () => read<UserProfile>(PROFILE_KEY, emptyProfile());
  const saveProfile = (p: UserProfile) => storage.set(PROFILE_KEY, JSON.stringify({ ...p, updatedAt: now() }));
  const customSources = () => read<Source[]>(SOURCES_KEY, []);
  const weights = () => read<Record<string, number>>(WEIGHTS_KEY, {});

  const allSources = (): Source[] => {
    const w = weights();
    return [...MOCK_SOURCES, ...customSources()].map((s) => ({ ...s, weight: w[s.id] ?? s.weight }));
  };

  const service: PioogleService = {
    async getFeed(opts) {
      const t = now();
      const profile = loadProfile();
      const sources = allSources();
      const byId = new Map(sources.map((s) => [s.id, s]));
      const muted = profile.mutedKeywords.map((k) => k.toLowerCase());

      const candidates = MOCK_ARTICLES.filter((a) => {
        const src = byId.get(a.sourceId);
        if (!src || src.weight <= 0) return false;
        if (profile.hiddenSources.includes(a.sourceId)) return false;
        const en = ARTICLES_EN[a.id];
        const text = `${a.title} ${a.summary} ${en?.title ?? ""} ${en?.summary ?? ""}`.toLowerCase();
        return !muted.some((k) => k && text.includes(k));
      });

      const scored = candidates.map((seed) => {
        const en = getLang() === "en" ? ARTICLES_EN[seed.id] : undefined;
        const article: Article = {
          id: seed.id,
          sourceId: seed.sourceId,
          title: en?.title ?? seed.title,
          url: `https://pioogle.example/a/${seed.id}`,
          summary: en?.summary ?? seed.summary,
          imageUrl: seed.image,
          publishedAt: t - seed.minutesAgo * 60000,
          topic: seed.topic,
        };
        const hours = seed.minutesAgo / 60;
        const recency = Math.exp(-hours / 12);
        const affinity = profile.topicAffinity[seed.topic] ?? 0;
        const bias = profile.sourceBias[seed.sourceId] ?? 0;
        const weight = byId.get(seed.sourceId)?.weight ?? 1;
        const score = recency * (1 + affinity) * weight * (1 + bias);
        return { seed, article, score, affinity, weight };
      });

      // Cluster duplicates: keep best-scoring article, list the rest as alsoCoveredBy.
      const clusters = new Map<string, typeof scored>();
      for (const s of scored) {
        const key = s.seed.cluster ?? s.seed.id;
        clusters.set(key, [...(clusters.get(key) ?? []), s]);
      }

      const items: FeedItem[] = [];
      for (const group of clusters.values()) {
        group.sort((a, b) => b.score - a.score);
        const [top, ...rest] = group;
        if (!top) continue;
        const reasons: string[] = [];
        if (top.seed.minutesAgo <= 180) reasons.push(tr("Świeże"));
        if (top.affinity >= 0.5) reasons.push(tr("Lubisz: {t}", { t: TOPIC_SHORT[top.seed.topic] }));
        if (group.length > 1) reasons.push(tr("Opisuje {n} {s}", { n: group.length, s: sourcesPl(group.length) }));
        if (top.weight >= 1.3) reasons.push(tr("Zaufane źródło"));
        items.push({
          article: top.article,
          score: Math.round(top.score * (1 + 0.15 * (group.length - 1)) * 1000) / 1000,
          reasons,
          alsoCoveredBy: rest.map((r) => byId.get(r.seed.sourceId)?.name ?? r.seed.sourceId),
        });
      }
      items.sort((a, b) => b.score - a.score);
      return items.slice(0, opts?.limit ?? 50);
    },

    async record(event) {
      const p = loadProfile();
      const { topic, sourceId } = event.article;
      if (event.type === "mute_source") {
        if (!p.hiddenSources.includes(sourceId)) p.hiddenSources.push(sourceId);
      } else {
        const delta = event.type === "dwell" ? Math.min(0.15, (event.seconds ?? 0) * 0.005) : EVENT_DELTA[event.type];
        p.topicAffinity[topic] = clamp((p.topicAffinity[topic] ?? 0) + delta, -1, 2);
        if (event.type === "hide") p.sourceBias[sourceId] = clamp((p.sourceBias[sourceId] ?? 0) - 0.1, -0.9, 1);
        if (event.type === "click" || event.type === "like")
          p.sourceBias[sourceId] = clamp((p.sourceBias[sourceId] ?? 0) + 0.05, -0.9, 1);
      }
      saveProfile(p);
    },

    async getProfile() {
      return loadProfile();
    },

    async setSourceHidden(sourceId, hidden) {
      const p = loadProfile();
      p.hiddenSources = hidden ? [...new Set([...p.hiddenSources, sourceId])] : p.hiddenSources.filter((s) => s !== sourceId);
      saveProfile(p);
    },

    async addMutedKeyword(k) {
      const word = k.trim().toLowerCase();
      if (!word) return;
      const p = loadProfile();
      if (!p.mutedKeywords.includes(word)) p.mutedKeywords.push(word);
      saveProfile(p);
    },

    async removeMutedKeyword(k) {
      const p = loadProfile();
      p.mutedKeywords = p.mutedKeywords.filter((m) => m !== k);
      saveProfile(p);
    },

    async getSources() {
      return allSources();
    },

    async setSourceWeight(sourceId, weight) {
      storage.set(WEIGHTS_KEY, JSON.stringify({ ...weights(), [sourceId]: clamp(weight, 0, 2) }));
    },

    async addSource({ name, feedUrl, defaultTopic = "other" }) {
      const list = customSources();
      const existing = [...MOCK_SOURCES, ...list].find((s) => s.feedUrl === feedUrl);
      if (existing) return existing;
      const src: Source = { id: `custom-${list.length + 1}-${now()}`, name, feedUrl, defaultTopic, weight: 1, lang: "pl" };
      storage.set(SOURCES_KEY, JSON.stringify([...list, src]));
      return src;
    },

    async setTopicAffinity(topics) {
      const p = loadProfile();
      p.topicAffinity = Object.fromEntries(topics.map((t) => [t, 1]));
      saveProfile(p);
    },

    async clearProfile() {
      storage.remove(PROFILE_KEY);
      storage.remove(SOURCES_KEY);
      storage.remove(WEIGHTS_KEY);
    },

    async isOnboarded() {
      return Object.keys(loadProfile().topicAffinity).length > 0;
    },
  };
  return service;
}

export const feedService: PioogleService = createMockFeedService();

/** Parse OPML text into feed entries. */
export function parseOpml(xml: string): { name: string; feedUrl: string }[] {
  const doc = new DOMParser().parseFromString(xml, "text/xml");
  return Array.from(doc.querySelectorAll("outline[xmlUrl]")).map((o) => ({
    name: o.getAttribute("title") ?? o.getAttribute("text") ?? "Źródło",
    feedUrl: o.getAttribute("xmlUrl") ?? "",
  })).filter((o) => o.feedUrl);
}
