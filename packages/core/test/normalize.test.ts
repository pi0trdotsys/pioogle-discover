import { test } from "node:test";
import assert from "node:assert/strict";
import { canonicalUrl, decodeEntities, hashId, stripHtml, titleTokens } from "../src/normalize.ts";

// Przeniesione bez zmian z core.test.ts — chroni kanonizację URL-i, podstawę deduplikacji.
test("canonicalUrl usuwa śledzenie, fragment i http", () => {
  assert.equal(canonicalUrl("http://x.pl/a/?utm_source=fb&b=2&a=1#top"), "https://x.pl/a?a=1&b=2");
});

test("canonicalUrl: usuwa wszystkie znane parametry śledzące, zostawia pozostałe", () => {
  assert.equal(
    canonicalUrl("https://x.pl/a?utm_campaign=promo&fbclid=abc&gclid=def&mc_cid=1&ref=tw&igshid=z&page=2"),
    "https://x.pl/a?page=2",
  );
  assert.equal(canonicalUrl("https://x.pl/a/?yclid=1&b=2"), "https://x.pl/a?b=2");
});

test("canonicalUrl: sortuje parametry i ucina końcowy slash ścieżki", () => {
  assert.equal(canonicalUrl("https://x.pl/a/b/?z=1&y=2"), "https://x.pl/a/b?y=2&z=1");
  assert.equal(canonicalUrl("https://x.pl/"), "https://x.pl/");
  assert.equal(canonicalUrl("https://x.pl/a//"), "https://x.pl/a");
});

test("canonicalUrl: niepoprawny URL wraca bez zmian", () => {
  assert.equal(canonicalUrl("to nie jest url"), "to nie jest url");
  assert.equal(canonicalUrl(""), "");
});

test("decodeEntities: nazwane, dziesiętne i szesnastkowe", () => {
  assert.equal(decodeEntities("A &amp; B &lt;tag&gt; &quot;x&quot;"), 'A & B <tag> "x"');
  assert.equal(decodeEntities("&#65;&#x42;"), "AB");
  assert.equal(decodeEntities("a&nbsp;b&hellip;"), "a b…");
});

test("decodeEntities: nieznana encja i niepoprawny kod zostają bez zmian", () => {
  assert.equal(decodeEntities("&nieznana;"), "&nieznana;");
  assert.equal(decodeEntities("&#0;"), "&#0;");
});

test("stripHtml: usuwa tagi, skrypty i style, zwija białe znaki", () => {
  assert.equal(stripHtml("<p>Hello <b>świecie</b></p>"), "Hello świecie");
  assert.equal(stripHtml("<script>alert(1)</script>tekst"), "tekst");
  assert.equal(stripHtml("<style>.a{}</style>tekst"), "tekst");
  assert.equal(stripHtml("a\n\n  b\t\tc"), "a b c");
  assert.equal(stripHtml("<![CDATA[tresc]]>"), "tresc");
});

test("stripHtml: dekoduje encje po usunięciu tagów", () => {
  assert.equal(stripHtml("&amp; &lt;tag&gt;"), "& <tag>");
});

test("hashId: deterministyczne, 16 znaków hex, różne wejścia dają różne ID", () => {
  const a = hashId("https://x.pl/a");
  assert.equal(a, hashId("https://x.pl/a"));
  assert.match(a, /^[0-9a-f]{16}$/);
  assert.notEqual(a, hashId("https://x.pl/b"));
  assert.equal(hashId(""), hashId(""));
});

test("titleTokens: małe litery, bez polskich znaków, bez stop-słów i krótkich tokenów", () => {
  assert.deepEqual([...titleTokens("Nowy Android 17 z Łodzi")].sort(), ["android", "lodzi", "nowy"]);
  assert.deepEqual([...titleTokens("The best of the day")].sort(), ["best", "day"]);
  assert.deepEqual([...titleTokens("a i w na")], []);
});
