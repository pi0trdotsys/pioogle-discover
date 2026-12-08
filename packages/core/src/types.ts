export type Topic =
  | "tech"
  | "world"
  | "poland"
  | "business"
  | "science"
  | "sport"
  | "culture"
  | "gaming"
  | "health"
  | "other";

export interface Source {
  id: string;
  name: string;
  feedUrl: string;
  /** Domyślny temat, gdy nie da się go wywnioskować z treści. */
  defaultTopic: Topic;
  /** Wiarygodność/jakość 0..1 – mnożnik rankingu. */
  weight: number;
  lang: "pl" | "en";
}

export interface Article {
  id: string;
  sourceId: string;
  title: string;
  url: string;
  summary: string;
  imageUrl?: string;
  /** Opcjonalny klucz historii, gdy znamy go z góry (np. z ingestu); łączy wpisy bez podobnych tytułów. */
  storyKey?: string;
  publishedAt: number; // epoch ms
  topic: Topic;
}

export interface UserProfile {
  /** Powinowactwo do tematów, 0..1 (0.5 = neutralne). */
  topicAffinity: Partial<Record<Topic, number>>;
  /** Mnożnik źródła, 0..2 (1 = neutralne). */
  sourceBias: Record<string, number>;
  hiddenSources: string[];
  mutedKeywords: string[];
  /** Ostatnia aktualizacja profilu (do wygaszania). */
  updatedAt: number;
}

export type EventType = "view" | "click" | "dwell" | "like" | "hide" | "mute_source";

export interface FeedEvent {
  type: EventType;
  article: Pick<Article, "topic" | "sourceId">;
  /** Dla "dwell": czas w sekundach. */
  seconds?: number;
  at: number;
}

export interface FeedItem {
  article: Article;
  score: number;
  /** Wyjaśnienie rankingu – "Dlaczego widzę ten wpis?" */
  reasons: string[];
  /** Pozostałe źródła opisujące ten sam temat. */
  alsoCoveredBy: string[];
}
