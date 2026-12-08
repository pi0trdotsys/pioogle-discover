import { describe, expect, it } from "vitest";
import { createMockFeedService, type Storage } from "../lib/feedService";

const mem = (): Storage => {
  const m = new Map<string, string>();
  return { get: (k) => m.get(k) ?? null, set: (k, v) => void m.set(k, v), remove: (k) => void m.delete(k) };
};

describe("mockFeedService", () => {
  it("groups duplicate stories into alsoCoveredBy", async () => {
    const s = createMockFeedService(mem());
    const feed = await s.getFeed();
    const ai = feed.find((i) => i.alsoCoveredBy.length === 2 && i.article.topic === "tech");
    expect(ai?.reasons).toContain("Opisuje 3 źródła");
  });
  it("hidden sources and muted keywords are excluded", async () => {
    const s = createMockFeedService(mem());
    await s.setSourceHidden("gryonline", true);
    await s.addMutedKeyword("Marsie");
    const feed = await s.getFeed();
    expect(feed.some((i) => i.article.sourceId === "gryonline")).toBe(false);
    expect(feed.some((i) => i.article.title.toLowerCase().includes("marsie"))).toBe(false);
  });
  it("onboarding topics boost affinity and add 'Lubisz' reason", async () => {
    const s = createMockFeedService(mem());
    expect(await s.isOnboarded()).toBe(false);
    await s.setTopicAffinity(["gaming", "science", "sport"]);
    expect(await s.isOnboarded()).toBe(true);
    const feed = await s.getFeed();
    expect(feed.find((i) => i.article.topic === "gaming")?.reasons).toContain("Lubisz: gaming");
  });
  it("'Mniej takich' lowers topic affinity", async () => {
    const s = createMockFeedService(mem());
    await s.record({ type: "hide", article: { topic: "sport", sourceId: "sportpl" }, at: 0 });
    expect((await s.getProfile()).topicAffinity.sport).toBeCloseTo(-0.3);
  });
});
