import { test } from "node:test";
import assert from "node:assert/strict";
import {
  applyEvents,
  buildFeed,
  canonicalUrl,
  emptyProfile,
  parseFeed,
  type Article,
  type Source,
} from "../src/index.ts";

const NOW = Date.parse("2026-12-08T12:00:00Z");
const H = 3_600_000;

const src = (id: string, topic: Source["defaultTopic"] = "tech", weight = 1): Source => ({
  id,
  name: id.toUpperCase(),
  feedUrl: `https://${id}.test/rss`,
  defaultTopic: topic,
  weight,
  lang: "pl",
});

const art = (id: string, sourceId: string, title: string, hoursAgo: number, topic: Article["topic"] = "tech"): Article => ({
  id,
  sourceId,
  title,
  url: `https://${sourceId}.test/${id}`,
  summary: "",
  publishedAt: NOW - hoursAgo * H,
  topic,
});

test("canonicalUrl usuwa śledzenie, fragment i http", () => {
  assert.equal(canonicalUrl("http://x.pl/a/?utm_source=fb&b=2&a=1#top"), "https://x.pl/a?a=1&b=2");
});

test("parseFeed: RSS z CDATA, encjami i obrazkiem", () => {
  const xml = `<?xml version="1.0"?><rss><channel>
  <item>
    <title><![CDATA[Nowy Android &amp; Pixel]]></title>
    <link>https://a.test/n1?utm_medium=x</link>
    <description><![CDATA[<p>Opis <b>pogrubiony</b></p><img src="https://a.test/i.jpg">]]></description>
    <pubDate>Tue, 08 Dec 2026 10:00:00 GMT</pubDate>
  </item>
  <item><title>Bez linku</title></item>
  </channel></rss>`;
  const [a, ...rest] = parseFeed(xml, src("a"), NOW);
  assert.equal(rest.length, 0);
  assert.equal(a!.title, "Nowy Android & Pixel");
  assert.equal(a!.url, "https://a.test/n1");
  assert.equal(a!.summary, "Opis pogrubiony");
  assert.equal(a!.imageUrl, "https://a.test/i.jpg");
  assert.equal(a!.publishedAt, Date.parse("2026-12-08T10:00:00Z"));
});

test("parseFeed: Atom i data z przyszłości ucięta do teraz", () => {
  const xml = `<feed xmlns="http://www.w3.org/2005/Atom"><entry>
    <title>Wpis Atom</title>
    <link rel="alternate" href="https://b.test/1"/>
    <updated>2030-01-01T00:00:00Z</updated>
    <summary>Streszczenie</summary>
  </entry></feed>`;
  const [a] = parseFeed(xml, src("b", "world"), NOW);
  assert.equal(a!.url, "https://b.test/1");
  assert.equal(a!.publishedAt, NOW);
});

test("feed: deduplikuje to samo wydarzenie z różnych źródeł i podaje, kto jeszcze pisze", () => {
  const sources = [src("a"), src("b"), src("c")];
  const arts = [
    art("1", "a", "Premiera Androida 17 z nowym launcherem", 2),
    art("2", "b", "Android 17 premiera z nowym launcherem", 3),
    art("3", "c", "Zupełnie inny temat o szachach", 1, "other"),
  ];
  const feed = buildFeed(arts, sources, emptyProfile(NOW), NOW);
  assert.equal(feed.length, 2);
  const android = feed.find((f) => f.article.id === "1")!;
  assert.deepEqual(android.alsoCoveredBy, ["B"]);
});

test("feed: świeże wygrywa ze starym, filtry wieku/źródeł/słów", () => {
  const sources = [src("a"), src("b"), src("c")];
  const arts = [
    art("old", "a", "Stary wpis ważny", 40),
    art("new", "a", "Nowy wpis ważny inaczej", 1),
    art("ancient", "a", "Prastary wpis", 200),
    art("hid", "b", "Ukryte źródło", 1),
    art("mut", "c", "Plotki o celebrytach", 1),
  ];
  const profile = { ...emptyProfile(NOW), hiddenSources: ["b"], mutedKeywords: ["celebryt"] };
  const feed = buildFeed(arts, sources, profile, NOW);
  assert.deepEqual(feed.map((f) => f.article.id), ["new", "old"]);
});

test("feed: dywersyfikacja – jedno źródło nie zalewa feedu", () => {
  const sources = [src("a", "tech", 1), src("b", "tech", 0.8)];
  const arts = [
    art("a1", "a", "Alfa temat jeden pierwszy", 1),
    art("a2", "a", "Beta kolejny odmienny zupełnie", 1.1),
    art("a3", "a", "Gamma jeszcze inny wpis", 1.2),
    art("b1", "b", "Delta artykuł z drugiego źródła", 1.5),
  ];
  const ids = buildFeed(arts, sources, emptyProfile(NOW), NOW, { limit: 3 }).map((f) => f.article.id);
  assert.ok(ids.includes("b1"), `oczekiwano b1 w ${ids}`);
});

test("profil: kliknięcia podnoszą temat, hide obniża, brak mutacji wejścia", () => {
  const p0 = emptyProfile(NOW);
  const frozen = JSON.stringify(p0);
  const ev = (type: "click" | "hide", topic: Article["topic"]) => ({
    type,
    article: { topic, sourceId: "a" },
    at: NOW,
  });
  const p1 = applyEvents(p0, [ev("click", "gaming"), ev("click", "gaming"), ev("hide", "sport")], NOW);
  assert.ok(p1.topicAffinity.gaming! > 0.5);
  assert.ok(p1.topicAffinity.sport! < 0.5);
  assert.equal(JSON.stringify(p0), frozen);
});

test("profil: zanik ku neutralnemu po 30 dniach ≈ połowa", () => {
  const p = { ...emptyProfile(NOW), topicAffinity: { gaming: 0.9 } };
  const later = applyEvents(p, [], NOW + 30 * 24 * H);
  assert.ok(Math.abs(later.topicAffinity.gaming! - 0.7) < 1e-9);
});

test("personalizacja: polubiony temat wyprzedza neutralny przy podobnej świeżości", () => {
  const sources = [src("a", "tech"), src("b", "gaming")];
  const arts = [art("t", "a", "Nowy procesor od AMD", 2, "tech"), art("g", "b", "Premiera gry na Steam", 2, "gaming")];
  const liked = applyEvents(
    emptyProfile(NOW),
    Array.from({ length: 6 }, () => ({ type: "like" as const, article: { topic: "gaming" as const, sourceId: "b" }, at: NOW })),
    NOW,
  );
  const feed = buildFeed(arts, sources, liked, NOW);
  assert.equal(feed[0]!.article.id, "g");
  assert.ok(feed[0]!.reasons.some((r) => r.startsWith("Lubisz")));
});

test("klastrowanie: storyKey łączy wpisy o różnych tytułach", () => {
  const a = { ...art("1", "a", "Nowy model AI rozumie polski", 1, "tech"), storyKey: "ai" };
  const b = { ...art("2", "b", "Premiera modelu językowego", 2, "tech"), storyKey: "ai" };
  const c = art("3", "c", "Zupełnie inny temat o kosmosie", 3, "science");
  const feed = buildFeed([a, b, c], [src("a", "tech"), src("b", "tech"), src("c", "science")], emptyProfile(NOW), NOW);
  assert.equal(feed.length, 2);
  assert.equal(feed.find((i) => i.article.id === "1")!.alsoCoveredBy.length, 1);
});
