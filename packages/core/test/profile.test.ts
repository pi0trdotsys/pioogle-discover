import { test } from "node:test";
import assert from "node:assert/strict";
import { applyEvents, emptyProfile } from "../src/profile.ts";
import type { Article, FeedEvent } from "../src/types.ts";

const NOW = Date.parse("2026-12-08T12:00:00Z");
const H = 3_600_000;

const ev = (type: FeedEvent["type"], topic: Article["topic"], sourceId = "a", seconds?: number): FeedEvent => ({
  type,
  article: { topic, sourceId },
  ...(seconds !== undefined ? { seconds } : {}),
  at: NOW,
});

// Przeniesione bez zmian z core.test.ts.
test("profil: kliknięcia podnoszą temat, hide obniża, brak mutacji wejścia", () => {
  const p0 = emptyProfile(NOW);
  const frozen = JSON.stringify(p0);
  const p1 = applyEvents(p0, [ev("click", "gaming"), ev("click", "gaming"), ev("hide", "sport")], NOW);
  assert.ok(p1.topicAffinity.gaming! > 0.5);
  assert.ok(p1.topicAffinity.sport! < 0.5);
  assert.equal(JSON.stringify(p0), frozen);
});

// Przeniesione bez zmian z core.test.ts.
test("profil: zanik ku neutralnemu po 30 dniach ≈ połowa", () => {
  const p = { ...emptyProfile(NOW), topicAffinity: { gaming: 0.9 } };
  const later = applyEvents(p, [], NOW + 30 * 24 * H);
  assert.ok(Math.abs(later.topicAffinity.gaming! - 0.7) < 1e-9);
});

test("emptyProfile: neutralne wartości i podany czas", () => {
  const p = emptyProfile(NOW);
  assert.deepEqual(p.topicAffinity, {});
  assert.deepEqual(p.sourceBias, {});
  assert.deepEqual(p.hiddenSources, []);
  assert.deepEqual(p.mutedKeywords, []);
  assert.equal(p.updatedAt, NOW);
});

test("profil: view i dwell dają małe sygnały, dwell jest ograniczony do minuty", () => {
  const p = applyEvents(emptyProfile(NOW), [ev("view", "tech"), ev("dwell", "tech", "a", 30)], NOW);
  // view +0.002, dwell 30 s: (30/60)*0.08 = +0.04
  assert.ok(Math.abs(p.topicAffinity.tech! - 0.542) < 1e-9);
  const capped = applyEvents(emptyProfile(NOW), [ev("dwell", "tech", "a", 600)], NOW);
  assert.ok(Math.abs(capped.topicAffinity.tech! - 0.58) < 1e-9);
});

test("profil: like podnosi temat i bias źródła, hide obniża oba", () => {
  const p = applyEvents(emptyProfile(NOW), [ev("like", "gaming", "b")], NOW);
  assert.ok(Math.abs(p.topicAffinity.gaming! - 0.62) < 1e-9);
  assert.ok(Math.abs(p.sourceBias["b"]! - 1.24) < 1e-9);
  const p2 = applyEvents(emptyProfile(NOW), [ev("hide", "sport", "c")], NOW);
  assert.ok(Math.abs(p2.topicAffinity.sport! - 0.35) < 1e-9);
  assert.ok(Math.abs(p2.sourceBias["c"]! - 0.7) < 1e-9);
});

test("profil: mute_source ukrywa źródło i nie zmienia powinowactwa", () => {
  const p = applyEvents(emptyProfile(NOW), [ev("mute_source", "tech", "b")], NOW);
  assert.deepEqual(p.hiddenSources, ["b"]);
  assert.equal(p.topicAffinity.tech, undefined);
  assert.equal(p.sourceBias["b"], undefined);
  // Powtórne wyciszenie nie duplikuje wpisu.
  const p2 = applyEvents(p, [ev("mute_source", "tech", "b")], NOW);
  assert.deepEqual(p2.hiddenSources, ["b"]);
});

test("profil: wartości są ograniczane do przedziałów", () => {
  const manyLikes = Array.from({ length: 20 }, () => ev("like", "gaming", "b"));
  const p = applyEvents(emptyProfile(NOW), manyLikes, NOW);
  assert.equal(p.topicAffinity.gaming, 0.98);
  assert.equal(p.sourceBias["b"], 2);
  const manyHides = Array.from({ length: 20 }, () => ev("hide", "sport", "c"));
  const p2 = applyEvents(emptyProfile(NOW), manyHides, NOW);
  assert.equal(p2.topicAffinity.sport, 0.02);
  assert.equal(p2.sourceBias["c"], 0.3);
});

test("profil: zanik dotyczy też biasu źródła, a updatedAt jest ustawiane na now", () => {
  const p = { ...emptyProfile(NOW), sourceBias: { b: 1.6 } };
  const later = applyEvents(p, [], NOW + 30 * 24 * H);
  assert.ok(Math.abs(later.sourceBias["b"]! - 1.3) < 1e-9);
  assert.equal(later.updatedAt, NOW + 30 * 24 * H);
});

test("profil: applyEvents nie mutuje wejścia ani jego list", () => {
  const p0 = { ...emptyProfile(NOW), hiddenSources: ["x"] };
  const frozen = JSON.stringify(p0);
  applyEvents(p0, [ev("mute_source", "tech", "y"), ev("click", "tech")], NOW);
  assert.equal(JSON.stringify(p0), frozen);
  assert.deepEqual(p0.hiddenSources, ["x"]);
});
