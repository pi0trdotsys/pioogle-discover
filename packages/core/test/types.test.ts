import { test } from "node:test";
import assert from "node:assert/strict";
import * as core from "../src/index.ts";
import type { Article, FeedItem, Source, UserProfile } from "../src/types.ts";

// types.ts nie ma kodu wykonywalnego — ten plik sprawdza kontrakt typów
// (kształty, których używają rss/feed/profile) oraz to, że barrel index.ts
// eksportuje wszystkie funkcje runtime z pozostałych modułów.

test("types: kształty Article, Source i UserProfile da się zbudować zgodnie z typami", () => {
  const source: Source = {
    id: "a",
    name: "A",
    feedUrl: "https://a.test/rss",
    defaultTopic: "tech",
    weight: 0.9,
    lang: "pl",
  };
  const article: Article = {
    id: "1",
    sourceId: "a",
    title: "Tytuł",
    url: "https://a.test/1",
    summary: "Streszczenie",
    publishedAt: 1_700_000_000_000,
    topic: "tech",
  };
  const profile: UserProfile = {
    topicAffinity: { tech: 0.7 },
    sourceBias: { a: 1.2 },
    hiddenSources: [],
    mutedKeywords: ["spam"],
    updatedAt: 1_700_000_000_000,
  };
  const item: FeedItem = { article, score: 1.5, reasons: ["Świeże"], alsoCoveredBy: ["B"] };
  assert.equal(source.weight, 0.9);
  assert.equal(article.topic, "tech");
  assert.equal(profile.topicAffinity.tech, 0.7);
  assert.equal(item.alsoCoveredBy[0], "B");
});

test("types: Article dopuszcza opcjonalne imageUrl i storyKey", () => {
  const article: Article = {
    id: "1",
    sourceId: "a",
    title: "Tytuł",
    url: "https://a.test/1",
    summary: "",
    imageUrl: "https://a.test/i.jpg",
    storyKey: "k",
    publishedAt: 0,
    topic: "other",
  };
  assert.equal(article.imageUrl, "https://a.test/i.jpg");
  assert.equal(article.storyKey, "k");
});

test("index: barrel eksportuje wszystkie funkcje runtime modułów core", () => {
  for (const name of [
    "parseFeed",
    "guessTopic",
    "buildFeed",
    "clusterArticles",
    "canonicalUrl",
    "decodeEntities",
    "stripHtml",
    "hashId",
    "titleTokens",
    "storyTokens",
    "similarity",
    "emptyProfile",
    "applyEvents",
  ] as const) {
    assert.equal(typeof core[name], "function", `brak eksportu: ${name}`);
  }
});
