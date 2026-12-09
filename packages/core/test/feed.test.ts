import { test } from "node:test";
import assert from "node:assert/strict";
import { applyEvents, buildFeed, emptyProfile, type Article, type Source } from "../src/index.ts";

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

// Przeniesione bez zmian z core.test.ts.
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

// Przeniesione bez zmian z core.test.ts.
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

// Przeniesione bez zmian z core.test.ts.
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

// Przeniesione bez zmian z core.test.ts.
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

// Przeniesione bez zmian z core.test.ts.
test("klastrowanie: storyKey łączy wpisy o różnych tytułach", () => {
  const a = { ...art("1", "a", "Nowy model AI rozumie polski", 1, "tech"), storyKey: "ai" };
  const b = { ...art("2", "b", "Premiera modelu językowego", 2, "tech"), storyKey: "ai" };
  const c = art("3", "c", "Zupełnie inny temat o kosmosie", 3, "science");
  const feed = buildFeed([a, b, c], [src("a", "tech"), src("b", "tech"), src("c", "science")], emptyProfile(NOW), NOW);
  assert.equal(feed.length, 2);
  assert.equal(feed.find((i) => i.article.id === "1")!.alsoCoveredBy.length, 1);
});

test("feed: pusta lista artykułów daje pusty feed", () => {
  assert.deepEqual(buildFeed([], [src("a")], emptyProfile(NOW), NOW), []);
});

test("feed: waga źródła decyduje przy równej świeżości i temacie", () => {
  const sources = [src("a", "tech", 1), src("b", "tech", 0.4)];
  const arts = [
    art("b1", "b", "Wpis ze słabego źródła pierwszy", 1),
    art("a1", "a", "Wpis z mocnego źródła drugi", 1),
  ];
  const feed = buildFeed(arts, sources, emptyProfile(NOW), NOW);
  assert.equal(feed[0]!.article.id, "a1");
});

test("feed: nieznane źródło dostaje domyślną wagę 0.7 i nazwę równą id", () => {
  const arts = [art("x1", "nieznane", "Wpis bez znanego źródła", 1)];
  const feed = buildFeed(arts, [], emptyProfile(NOW), NOW);
  assert.equal(feed.length, 1);
  assert.ok(feed[0]!.score > 0);
});

test("feed: bias źródła podnosi wpis i daje powód 'Często czytasz'", () => {
  const sources = [src("a"), src("b")];
  const arts = [art("t", "a", "Nowy procesor od AMD", 2, "tech"), art("g", "b", "Premiera gry na Steam", 2, "gaming")];
  const profile = { ...emptyProfile(NOW), sourceBias: { b: 2 } };
  const feed = buildFeed(arts, sources, profile, NOW);
  assert.equal(feed[0]!.article.id, "g");
  assert.ok(feed[0]!.reasons.some((r) => r.startsWith("Często czytasz")));
});

test("feed: wyciszone słowo działa też w streszczeniu i bez względu na wielkość liter", () => {
  const sources = [src("a")];
  const arts = [
    { ...art("1", "a", "Neutralny tytuł", 1), summary: "W tekście jest CELEBRYTA" },
    art("2", "a", "Drugi neutralny wpis", 1),
  ];
  const profile = { ...emptyProfile(NOW), mutedKeywords: ["celebryt"] };
  const feed = buildFeed(arts, sources, profile, NOW);
  assert.deepEqual(feed.map((f) => f.article.id), ["2"]);
});

test("feed: powód 'Świeże' dla nowych, 'Popularne w Twoich źródłach' dla starych bez sygnałów", () => {
  const sources = [src("a")];
  const fresh = buildFeed([art("1", "a", "Świeży wpis unikalny", 1)], sources, emptyProfile(NOW), NOW);
  assert.ok(fresh[0]!.reasons.includes("Świeże"));
  const stale = buildFeed([art("2", "a", "Stary wpis unikalny", 40)], sources, emptyProfile(NOW), NOW);
  assert.deepEqual(stale[0]!.reasons, ["Popularne w Twoich źródłach"]);
});

test("feed: pokrycie przez 3 źródła daje bonus i powód 'Opisuje 3 źródeł'", () => {
  const sources = [src("a"), src("b"), src("c")];
  const arts = [
    art("1", "a", "Premiera Androida 17 z nowym launcherem", 2),
    art("2", "b", "Android 17 premiera z nowym launcherem", 3),
    { ...art("3", "c", "Android 17 premiera z nowym launcherem", 4), url: "https://c.test/inny" },
  ];
  const feed = buildFeed(arts, sources, emptyProfile(NOW), NOW);
  assert.equal(feed.length, 1);
  assert.ok(feed[0]!.reasons.some((r) => r === "Opisuje 3 źródeł"));
  assert.deepEqual(feed[0]!.alsoCoveredBy.sort(), ["B", "C"]);
});

test("feed: limit i maxAgeH są respektowane", () => {
  const sources = [src("a")];
  const arts = [
    art("1", "a", "Wpis pierwszy unikalny", 0.5),
    art("2", "a", "Wpis drugi odmienny", 0.6),
    art("3", "a", "Wpis trzeci inny", 5),
  ];
  assert.equal(buildFeed(arts, sources, emptyProfile(NOW), NOW, { limit: 2 }).length, 2);
  assert.deepEqual(
    buildFeed(arts, sources, emptyProfile(NOW), NOW, { maxAgeH: 1 }).map((f) => f.article.id),
    ["1", "2"],
  );
});

test("feed: nie mutuje wejściowej listy artykułów", () => {
  const sources = [src("a")];
  const arts = [art("1", "a", "Starszy wpis pierwszy", 5), art("2", "a", "Nowszy wpis drugi", 1)];
  buildFeed(arts, sources, emptyProfile(NOW), NOW);
  assert.deepEqual(arts.map((a) => a.id), ["1", "2"]);
});
