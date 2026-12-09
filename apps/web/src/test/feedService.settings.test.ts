import { afterEach, describe, expect, it } from "vitest";
import { createFeedService, parseOpml, type Storage } from "../lib/feedService";
import { setLang } from "../lib/i18n";

const NOW = Date.UTC(2026, 11, 9, 12, 0, 0);

const mem = (): Storage => {
  const m = new Map<string, string>();
  return { get: (k) => m.get(k) ?? null, set: (k, v) => void m.set(k, v), remove: (k) => void m.delete(k) };
};

afterEach(() => {
  setLang("pl");
  localStorage.clear();
});

describe("feedService settings (web layer)", () => {
  it("setSourceWeight clamps weights to 0..2", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.setSourceWeight("spidersweb", 5);
    await s.setSourceWeight("antyweb", -1);
    await s.setSourceWeight("benchmark", 1.5);
    const sources = await s.getSources();
    expect(sources.find((x) => x.id === "spidersweb")?.weight).toBe(2);
    expect(sources.find((x) => x.id === "antyweb")?.weight).toBe(0);
    expect(sources.find((x) => x.id === "benchmark")?.weight).toBe(1.5);
  });

  it("a source with weight 0 disappears from the feed", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.setSourceWeight("spidersweb", 0);
    const feed = await s.getFeed();
    expect(feed.some((i) => i.article.sourceId === "spidersweb")).toBe(false);
    expect(feed.length).toBeGreaterThan(0);
  });

  it("addSource adds a custom source and returns it again for the same feedUrl", async () => {
    const s = createFeedService(mem(), () => NOW);
    const added = await s.addSource({ name: "Mój blog", feedUrl: "https://example.com/feed.xml" });
    expect(added.weight).toBe(1);
    expect(added.lang).toBe("pl");
    expect(added.id).toMatch(/^custom-1-/);
    const again = await s.addSource({ name: "Inna nazwa", feedUrl: "https://example.com/feed.xml" });
    expect(again.id).toBe(added.id);
    expect((await s.getSources()).some((x) => x.id === added.id)).toBe(true);
  });

  it("addSource returns the existing mock source for a known feedUrl", async () => {
    const s = createFeedService(mem(), () => NOW);
    const existing = await s.addSource({ name: "Dubel", feedUrl: "https://spidersweb.pl/feed" });
    expect(existing.id).toBe("spidersweb");
  });

  it("addMutedKeyword normalizes, dedupes and ignores empty words", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.addMutedKeyword("  Mars ");
    await s.addMutedKeyword("mars");
    await s.addMutedKeyword("   ");
    expect((await s.getProfile()).mutedKeywords).toEqual(["mars"]);
  });

  it("removeMutedKeyword removes only the exact (lowercase) match", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.addMutedKeyword("plotki");
    await s.removeMutedKeyword("Plotki");
    expect((await s.getProfile()).mutedKeywords).toEqual(["plotki"]);
    await s.removeMutedKeyword("plotki");
    expect((await s.getProfile()).mutedKeywords).toEqual([]);
  });

  it("a muted keyword in the summary excludes the article", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.addMutedKeyword("idiomami");
    const feed = await s.getFeed();
    expect(feed.some((i) => i.article.id === "a1")).toBe(false);
  });

  it("setSourceHidden hides and then unhides a source", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.setSourceHidden("gryonline", true);
    expect((await s.getFeed()).some((i) => i.article.sourceId === "gryonline")).toBe(false);
    await s.setSourceHidden("gryonline", false);
    expect((await s.getFeed()).some((i) => i.article.sourceId === "gryonline")).toBe(true);
    expect((await s.getProfile()).hiddenSources).toEqual([]);
  });

  it("clearProfile removes profile, custom sources and weights", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.setTopicAffinity(["tech"]);
    await s.addMutedKeyword("plotki");
    await s.setSourceWeight("spidersweb", 0.2);
    await s.addSource({ name: "Mój blog", feedUrl: "https://example.com/feed.xml" });
    expect(await s.isOnboarded()).toBe(true);
    await s.clearProfile();
    expect(await s.isOnboarded()).toBe(false);
    expect((await s.getProfile()).mutedKeywords).toEqual([]);
    expect((await s.getSources()).length).toBe(13);
    expect((await s.getSources()).find((x) => x.id === "spidersweb")?.weight).toBe(1);
  });

  it("isOnboarded tracks topic affinity", async () => {
    const s = createFeedService(mem(), () => NOW);
    expect(await s.isOnboarded()).toBe(false);
    await s.setTopicAffinity(["tech", "science"]);
    expect(await s.isOnboarded()).toBe(true);
    const p = await s.getProfile();
    expect(p.topicAffinity.tech).toBe(0.9);
    expect(p.topicAffinity.science).toBe(0.9);
  });

  it("recorded events move topic affinity (like +0.12, view +0.002)", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.record({ type: "like", article: { topic: "tech", sourceId: "spidersweb" }, at: NOW });
    expect((await s.getProfile()).topicAffinity.tech).toBeCloseTo(0.62, 2);
    await s.record({ type: "view", article: { topic: "science", sourceId: "pulsnauki" }, at: NOW });
    expect((await s.getProfile()).topicAffinity.science).toBeCloseTo(0.502, 3);
  });

  it("getFeed respects the limit", async () => {
    const s = createFeedService(mem(), () => NOW);
    expect((await s.getFeed({ limit: 3 })).length).toBe(3);
    expect((await s.getFeed()).length).toBeGreaterThan(3);
  });

  it("history clustering: the cluster lead is the newest article", async () => {
    const s = createFeedService(mem(), () => NOW);
    const feed = await s.getFeed();
    const ai = feed.find((i) => i.alsoCoveredBy.length === 2 && i.article.topic === "tech");
    expect(ai?.article.id).toBe("a1");
    expect(ai?.alsoCoveredBy).toEqual(expect.arrayContaining(["Antyweb", "The Verge"]));
  });

  it("getFeed in English uses EN titles and localized reasons", async () => {
    const s = createFeedService(mem(), () => NOW);
    await s.setTopicAffinity(["gaming"]);
    setLang("en");
    const feed = await s.getFeed();
    const ai = feed.find((i) => i.article.id === "a1");
    expect(ai?.article.title).toBe("New AI model understands Polish better than ever. We test it in practice");
    expect(feed.find((i) => i.article.topic === "gaming")?.reasons).toContain("You like: gaming");
  });

  it("parseOpml parses outlines, skips entries without xmlUrl, falls back on title", () => {
    const xml = `<?xml version="1.0"?><opml><body>
      <outline title="Blog" xmlUrl="https://example.com/feed.xml" />
      <outline text="Bez tytułu" xmlUrl="https://example.org/rss" />
      <outline title="Bez URL" />
      <outline xmlUrl="https://example.net/feed" />
    </body></opml>`;
    expect(parseOpml(xml)).toEqual([
      { name: "Blog", feedUrl: "https://example.com/feed.xml" },
      { name: "Bez tytułu", feedUrl: "https://example.org/rss" },
      { name: "Źródło", feedUrl: "https://example.net/feed" },
    ]);
    expect(parseOpml("")).toEqual([]);
    expect(parseOpml("<opml><body></body></opml>")).toEqual([]);
  });
});
