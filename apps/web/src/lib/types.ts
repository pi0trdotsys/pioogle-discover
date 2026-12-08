export type Topic = "tech" | "world" | "poland" | "business" | "science" | "sport" | "culture" | "gaming" | "health" | "other";
export interface Source { id: string; name: string; feedUrl: string; defaultTopic: Topic; weight: number; lang: "pl" | "en"; }
export interface Article { id: string; sourceId: string; title: string; url: string; summary: string; imageUrl?: string; publishedAt: number; topic: Topic; }
export interface UserProfile { topicAffinity: Partial<Record<Topic, number>>; sourceBias: Record<string, number>; hiddenSources: string[]; mutedKeywords: string[]; updatedAt: number; }
export type EventType = "view" | "click" | "dwell" | "like" | "hide" | "mute_source";
export interface FeedEvent { type: EventType; article: Pick<Article, "topic" | "sourceId">; seconds?: number; at: number; }
export interface FeedItem { article: Article; score: number; reasons: string[]; alsoCoveredBy: string[]; }
