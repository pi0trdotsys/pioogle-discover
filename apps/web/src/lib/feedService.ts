import type { Article, FeedEvent, FeedItem, Source, Topic, UserProfile } from "./types";
import { MOCK_ARTICLES, MOCK_SOURCES } from "./mockData";
import { TOPIC_SHORT, sourcesPl } from "./topics";
import { ARTICLES_EN } from "./mockData.en";
import { getLang, tr } from "./i18n";
import { applyEvents, buildFeed, emptyProfile as coreEmptyProfile } from "@pioogle/core";

/** Kontrakt serwisu; ranking liczy prawdziwy @pioogle/core. */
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

export const emptyProfile = (): UserProfile => coreEmptyProfile();

/** Powody z core sa po polsku; tu mapujemy je na wersje jezykowe UI. */
function localizeReason(r: string, sourcesCount: number): string {
  if (r.startsWith("Lubisz: ")) {
    const topic = r.slice(8) as Topic;
    return tr("Lubisz: {t}", { t: TOPIC_SHORT[topic] ?? topic });
  }
  if (/^Opisuje \d+ /.test(r)) return tr("Opisuje {n} {s}", { n: sourcesCount, s: sourcesPl(sourcesCount) });
  return tr(r);
}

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

export function createFeedService(storage: Storage = browserStorage, now: () => number = Date.now): PioogleService {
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
      const sources = allSources().filter((s) => s.weight > 0);
      const known = new Set(sources.map((s) => s.id));
      const articles: Article[] = MOCK_ARTICLES.filter((seed) => known.has(seed.sourceId)).map((seed) => {
        const en = getLang() === "en" ? ARTICLES_EN[seed.id] : undefined;
        return {
          id: seed.id,
          sourceId: seed.sourceId,
          title: en?.title ?? seed.title,
          url: `https://pioogle.example/a/${seed.id}`,
          summary: en?.summary ?? seed.summary,
          ...(seed.image ? { imageUrl: seed.image } : {}),
          ...(seed.cluster ? { storyKey: seed.cluster } : {}),
          publishedAt: t - seed.minutesAgo * 60000,
          topic: seed.topic,
        };
      });
      // Prawdziwy ranking z @pioogle/core (ten sam, co liczy Edge API i aplikacja na Androidzie).
      const items = buildFeed(articles, sources, profile, t, { limit: opts?.limit ?? 50, maxAgeH: 24 * 14 });
      return items.map((it) => ({
        ...it,
        reasons: it.reasons.map((r) => localizeReason(r, it.alsoCoveredBy.length + 1)),
      }));
    },

    async record(event) {
      saveProfile(applyEvents(loadProfile(), [event], now()));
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
      p.topicAffinity = Object.fromEntries(topics.map((t) => [t, 0.9]));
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

export const feedService: PioogleService = createFeedService();

/** Parse OPML text into feed entries. */
export function parseOpml(xml: string): { name: string; feedUrl: string }[] {
  const doc = new DOMParser().parseFromString(xml, "text/xml");
  return Array.from(doc.querySelectorAll("outline[xmlUrl]")).map((o) => ({
    name: o.getAttribute("title") ?? o.getAttribute("text") ?? "Źródło",
    feedUrl: o.getAttribute("xmlUrl") ?? "",
  })).filter((o) => o.feedUrl);
}
