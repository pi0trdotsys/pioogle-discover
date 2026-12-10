import { test } from "node:test";
import assert from "node:assert/strict";
import { decodeBody, extractImage, fetchArticleImage, fetchFeed, nextFetchDelayMs, MAX_BODY_BYTES, USER_AGENT } from "../src/fetchFeed.ts";
import { parseArticlesQuery, parseOffset } from "../src/api.ts";

const NOW = Date.parse("2026-12-08T12:00:00Z");
const SRC = { id: "t", name: "T", feedUrl: "https://t.test/rss", defaultTopic: "tech" as const, weight: 1, lang: "pl" as const };

const rss = (title = "Wpis") =>
  `<?xml version="1.0"?><rss><channel><item><title>${title}</title><link>https://t.test/a</link>` +
  `<pubDate>Tue, 08 Dec 2026 10:00:00 GMT</pubDate></item></channel></rss>`;

const fakeFetch =
  (res: Response | Error, seen?: { headers?: Headers }): typeof fetch =>
  async (_input, init) => {
    if (seen) seen.headers = new Headers(init?.headers);
    if (res instanceof Error) throw res;
    return res;
  };

test("decodeBody: ISO-8859-2 z nagłówka i z deklaracji XML", () => {
  const bytes = new Uint8Array([0xbf, 0xf3, 0xb3, 0xe6]); // żółć
  assert.equal(decodeBody(bytes.buffer, "text/xml; charset=ISO-8859-2"), "żółć");
  const withDecl = new TextEncoder().encode('<?xml version="1.0" encoding="iso-8859-2"?>');
  const buf = new Uint8Array([...withDecl, 0xbf]).buffer;
  assert.ok(decodeBody(buf, "text/xml").endsWith("ż"));
});

test("decodeBody: nieznany charset nie wywala, wraca do UTF-8", () => {
  assert.equal(decodeBody(new TextEncoder().encode("zażółć").buffer, "text/xml; charset=x-nieistnieje"), "zażółć");
});

test("fetchFeed: poprawny RSS i walidatory z nagłówków", async () => {
  const res = new Response(rss("Nowy"), { headers: { etag: '"abc"', "last-modified": "Tue, 08 Dec 2026 11:00:00 GMT", "content-type": "application/rss+xml" } });
  const out = await fetchFeed(SRC, { fetchImpl: fakeFetch(res), now: NOW });
  assert.equal(out.kind, "ok");
  if (out.kind !== "ok") return;
  assert.equal(out.articles[0]!.title, "Nowy");
  assert.equal(out.validators.etag, '"abc"');
});

test("fetchFeed: wysyła warunkowe nagłówki i generyczny User-Agent", async () => {
  const seen: { headers?: Headers } = {};
  await fetchFeed(SRC, { fetchImpl: fakeFetch(new Response(null, { status: 304 }), seen), etag: '"abc"', lastModified: "X" });
  assert.equal(seen.headers!.get("if-none-match"), '"abc"');
  assert.equal(seen.headers!.get("if-modified-since"), "X");
  assert.equal(seen.headers!.get("user-agent"), USER_AGENT);
  assert.ok(!/@|github|piotr|pi0tr/i.test(USER_AGENT), "UA nie może zawierać danych osobowych");
});

test("fetchFeed: 304, 500, brak sieci, nie-feed i zbyt duże ciało", async () => {
  assert.deepEqual(await fetchFeed(SRC, { fetchImpl: fakeFetch(new Response(null, { status: 304 })) }), { kind: "not_modified" });
  assert.deepEqual(await fetchFeed(SRC, { fetchImpl: fakeFetch(new Response("x", { status: 500 })) }), { kind: "error", reason: "http_500" });
  assert.deepEqual(await fetchFeed(SRC, { fetchImpl: fakeFetch(new Error("boom")) }), { kind: "error", reason: "Error" });
  assert.deepEqual(await fetchFeed(SRC, { fetchImpl: fakeFetch(new Response("<html>to nie feed</html>")) }), { kind: "error", reason: "not_a_feed" });
  const big = new Response(new Uint8Array(MAX_BODY_BYTES + 1));
  assert.deepEqual(await fetchFeed(SRC, { fetchImpl: fakeFetch(big) }), { kind: "error", reason: "too_large" });
  const declared = new Response("<rss/>", { headers: { "content-length": String(MAX_BODY_BYTES + 1) } });
  assert.deepEqual(await fetchFeed(SRC, { fetchImpl: fakeFetch(declared) }), { kind: "error", reason: "too_large" });
});

test("nextFetchDelayMs: rośnie wykładniczo i ma sufit 6 h", () => {
  assert.equal(nextFetchDelayMs(0), 15 * 60_000);
  assert.equal(nextFetchDelayMs(1), 30 * 60_000);
  assert.equal(nextFetchDelayMs(50), 6 * 3_600_000);
});

test("extractImage: og:image, twitter:image i JSON-LD", () => {
  assert.equal(extractImage(`<meta property="og:image" content="https://x.pl/img.jpg">`), "https://x.pl/img.jpg");
  assert.equal(extractImage(`<meta name="twitter:image" content="https://t.pl/tw.jpg">`), "https://t.pl/tw.jpg");
  assert.equal(extractImage(`{"image": {"url": "https://j.pl/j.jpg"}}`), "https://j.pl/j.jpg");
  assert.equal(extractImage(`<html><body>bez meta</body></html>`), undefined);
});

test("fetchArticleImage: sieć nieudolna zwraca undefined", async () => {
  assert.equal(await fetchArticleImage("https://a.pl/x", fakeFetch(new Error("boom"))), undefined);
});

test("parseArticlesQuery: wartości domyślne i przycinanie", () => {
  const q = parseArticlesQuery(new URL("https://x/v1/articles"), NOW);
  assert.equal(q.limit, 100);
  assert.equal(q.since, NOW - 48 * 3_600_000);
  assert.deepEqual([q.topic, q.lang, q.sources], [null, null, []]);
  assert.equal(parseArticlesQuery(new URL("https://x/?limit=99999"), NOW).limit, 200);
  assert.equal(parseArticlesQuery(new URL("https://x/?limit=-5"), NOW).limit, 1);
  assert.equal(parseArticlesQuery(new URL("https://x/?limit=abc"), NOW).limit, 100);
  assert.equal(parseArticlesQuery(new URL(`https://x/?since=${NOW + 10 ** 9}`), NOW).since, NOW);
});

test("parseArticlesQuery: nie ufa wejściu (topic, lang, lista źródeł)", () => {
  const url = new URL("https://x/?topic=drop%20table&lang=de&sources=spidersweb,x%27%3B--,verge,,a b");
  const q = parseArticlesQuery(url, NOW);
  assert.equal(q.topic, null);
  assert.equal(q.lang, null);
  assert.deepEqual(q.sources, ["spidersweb", "verge"]);
  const ok = parseArticlesQuery(new URL("https://x/?topic=gaming&lang=en"), NOW);
  assert.deepEqual([ok.topic, ok.lang], ["gaming", "en"]);
});

test("parseOffset: domyslnie 0, przycina do puli, ignoruje smieci", () => {
  assert.equal(parseOffset(new URL("https://x/v1/feed")), 0);
  assert.equal(parseOffset(new URL("https://x/?offset=40")), 40);
  assert.equal(parseOffset(new URL("https://x/?offset=99999")), 200);
  assert.equal(parseOffset(new URL("https://x/?offset=-3")), 0);
  assert.equal(parseOffset(new URL("https://x/?offset=abc")), 0);
});
