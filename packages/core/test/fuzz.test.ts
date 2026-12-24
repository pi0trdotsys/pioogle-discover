import * as fc from "fast-check";
import { test } from "node:test";
import assert from "node:assert/strict";
import { canonicalUrl, hashId, isWebUrl, stripHtml } from "../src/normalize.ts";
import { parseFeed } from "../src/rss.ts";
import type { Source } from "../src/types.ts";

// Kanały RSS piszą obcy ludzie, więc parser dostaje tu losowe dane, a nie tylko przykłady z głowy. Gdy test padnie,
// fast-check wypisze najkrótsze wejście, które psuje parser, oraz `seed` i `path` do powtórzenia tego samego przebiegu.
const RUNS = { numRuns: 2000 };
const NOW = Date.parse("2026-12-08T12:00:00Z");
const source: Source = { id: "a", name: "A", feedUrl: "https://a.test/rss", defaultTopic: "tech", weight: 1, lang: "pl" };

const text = fc.string({ unit: "grapheme", maxLength: 40 });
const webUrl = fc.webUrl({ withQueryParameters: true, withFragments: true });
const badUrl = fc.constantFrom("javascript:alert(1)", "data:text/html,x", "intent://x#Intent;end", "/sciezka", "//cdn.test/i.jpg", "12345");
const escapeXml = (s: string) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

/** Kawałki znaczników w przypadkowej kolejności: niezamknięte, zagnieżdżone, urwane w połowie. */
const markup = fc.constantFrom(
  "<rss>", "<feed>", "<item>", "</item>", "<entry>", "</entry>", "<title>", "</title>", "<link>", "</link>", '<link href="', '"/>',
  "<guid>", "</guid>", "<description>", "</description>", "<![CDATA[", "]]>", "<script>", "</script>", '<img src="', '">',
  '<media:content url="', "<pubDate>", "</pubDate>", "&amp;", "&#x", "&#55296;", "&#1114112;", ";", "<", ">",
);
const soup = fc.array(fc.oneof(markup, markup, text, webUrl, badUrl), { maxLength: 40 }).map((parts) => parts.join(""));

const entry = fc.record({ title: text, link: fc.oneof(webUrl, badUrl, text), date: fc.oneof(fc.date().map(String), text), image: fc.oneof(webUrl, badUrl), body: soup });
const strangeFeed = fc.array(entry, { maxLength: 4 }).map(
  (entries) =>
    `<rss><channel>${entries
      .map(
        (e) =>
          `<item><title>${escapeXml(e.title)}</title><link>${escapeXml(e.link)}</link><pubDate>${escapeXml(e.date)}</pubDate>` +
          `<media:content url="${escapeXml(e.image)}"/><description>${e.body}</description></item>`,
      )
      .join("")}</channel></rss>`,
);

test("parseFeed: z dowolnych danych wychodzą tylko poprawne artykuły", async () => {
  await fc.assert(
    fc.property(fc.oneof(strangeFeed, soup, fc.string({ unit: "binary", maxLength: 200 })), (xml) => {
      for (const a of parseFeed(xml, source, NOW)) {
        assert.ok(a.title && a.title === a.title.trim(), "tytuł jest pusty albo ma zbędne spacje");
        assert.ok(isWebUrl(a.url), `adres artykułu: ${a.url}`);
        assert.ok(a.imageUrl === undefined || isWebUrl(a.imageUrl), `adres obrazka: ${a.imageUrl}`);
        assert.equal(a.id, hashId(a.url));
        assert.ok(a.publishedAt <= NOW, "data z przyszłości albo NaN");
        assert.ok(a.summary.length <= 280);
      }
    }),
    RUNS,
  );
});

test("parseFeed: poprawny wpis RSS i Atom zachowuje tytuł i adres", async () => {
  const title = text.filter((t) => t.trim() !== "");
  await fc.assert(
    fc.property(fc.array(fc.record({ title, url: webUrl }), { minLength: 1, maxLength: 5 }), fc.boolean(), (entries, atom) => {
      const items = entries.map(({ title: t, url }) =>
        atom
          ? `<entry><title>${escapeXml(t)}</title><link rel="alternate" href="${escapeXml(url)}"/></entry>`
          : `<item><title>${escapeXml(t)}</title><link>${escapeXml(url)}</link></item>`,
      );
      const parsed = parseFeed(atom ? `<feed>${items.join("")}</feed>` : `<rss>${items.join("")}</rss>`, source, NOW);
      assert.deepEqual(
        parsed.map((a) => ({ title: a.title, url: a.url })),
        entries.map((e) => ({ title: e.title.replace(/\s+/g, " ").trim(), url: canonicalUrl(e.url) })),
      );
    }),
    RUNS,
  );
});

test("canonicalUrl: drugi raz nic już nie zmienia (inaczej ten sam artykuł miałby dwa ID)", async () => {
  await fc.assert(
    fc.property(webUrl, fc.constantFrom("", "/", "//", "?utm_source=x&ref=y", "#a"), (url, ending) => {
      const once = canonicalUrl(url + ending);
      assert.equal(canonicalUrl(once), once);
      assert.ok(once.startsWith("https://"));
    }),
    RUNS,
  );
});

test("stripHtml: nie rzuca wyjątku i nie zostawia zbędnych spacji", async () => {
  await fc.assert(
    fc.property(soup, (html) => {
      const plain = stripHtml(html);
      assert.equal(plain, plain.replace(/\s+/g, " ").trim());
    }),
    RUNS,
  );
});
