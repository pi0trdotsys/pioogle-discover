import { test } from "node:test";
import assert from "node:assert/strict";
import { clusterArticles } from "../src/dedupe.ts";
import type { Article } from "../src/types.ts";

const NOW = Date.parse("2026-12-08T12:00:00Z");
const H = 3_600_000;

const art = (id: string, sourceId: string, title: string, hoursAgo: number, extra: Partial<Article> = {}): Article => ({
  id,
  sourceId,
  title,
  url: `https://${sourceId}.test/${id}`,
  summary: "",
  publishedAt: NOW - hoursAgo * H,
  topic: "tech",
  ...extra,
});

test("clusterArticles: pusta lista i jeden artykuł", () => {
  assert.deepEqual(clusterArticles([]), []);
  const [c] = clusterArticles([art("1", "a", "Samotny temat", 1)]);
  assert.equal(c!.lead.id, "1");
  assert.deepEqual(c!.others, []);
});

test("clusterArticles: identyczny URL z innego feedu jest odrzucany", () => {
  const a = art("1", "a", "Premiera Androida 17", 1);
  const b = { ...art("2", "b", "Zupełnie inny tytuł", 2), url: a.url };
  const clusters = clusterArticles([b, a]);
  assert.equal(clusters.length, 1);
  assert.equal(clusters[0]!.lead.id, "1");
  assert.deepEqual(clusters[0]!.others, []);
});

test("clusterArticles: bardzo podobne tytuły trafiają do jednego klastra, lead to najnowszy", () => {
  const clusters = clusterArticles([
    art("2", "b", "Android 17 premiera z nowym launcherem", 3),
    art("1", "a", "Premiera Androida 17 z nowym launcherem", 2),
    art("3", "c", "Zupełnie inny temat o szachach", 1, { topic: "other" }),
  ]);
  assert.equal(clusters.length, 2);
  const android = clusters.find((c) => c.lead.id === "1")!;
  assert.deepEqual(android.others.map((o) => o.id), ["2"]);
});

test("clusterArticles: różne tytuły nie są łączone", () => {
  const clusters = clusterArticles([
    art("1", "a", "Nowy procesor od AMD", 1),
    art("2", "b", "Premiera gry na Steam", 2, { topic: "gaming" }),
  ]);
  assert.equal(clusters.length, 2);
});

test("clusterArticles: storyKey łączy wpisy o różnych tytułach", () => {
  const a = art("1", "a", "Nowy model AI rozumie polski", 1, { storyKey: "ai" });
  const b = art("2", "b", "Premiera modelu językowego", 2, { storyKey: "ai" });
  const clusters = clusterArticles([a, b]);
  assert.equal(clusters.length, 1);
  assert.equal(clusters[0]!.lead.id, "1");
  assert.deepEqual(clusters[0]!.others.map((o) => o.id), ["2"]);
});

test("clusterArticles: wyższy próg nie łączy umiarkowanie podobnych tytułów", () => {
  const arts = [
    art("1", "a", "Premiera Androida 17 z nowym launcherem", 2),
    art("2", "b", "Android 17 premiera z nowym launcherem", 3),
  ];
  assert.equal(clusterArticles(arts).length, 1);
  assert.equal(clusterArticles(arts, 0.9).length, 2);
});

test("clusterArticles: nie mutuje wejściowej kolejności", () => {
  const arts = [
    art("1", "a", "Starszy wpis pierwszy", 5),
    art("2", "b", "Nowszy wpis drugi", 1),
  ];
  clusterArticles(arts);
  assert.deepEqual(arts.map((a) => a.id), ["1", "2"]);
});
