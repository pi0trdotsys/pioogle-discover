import { test } from "node:test";
import assert from "node:assert/strict";
import { guessTopic, parseFeed } from "../src/rss.ts";
import type { Source } from "../src/types.ts";

const NOW = Date.parse("2026-12-08T12:00:00Z");

const src = (id: string, topic: Source["defaultTopic"] = "tech", weight = 1): Source => ({
  id,
  name: id.toUpperCase(),
  feedUrl: `https://${id}.test/rss`,
  defaultTopic: topic,
  weight,
  lang: "pl",
});

// Przeniesione bez zmian z core.test.ts.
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

// Przeniesione bez zmian z core.test.ts.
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

test("parseFeed: pusty feed i uszkodzony XML dają pustą listę", () => {
  assert.deepEqual(parseFeed("", src("a"), NOW), []);
  assert.deepEqual(parseFeed("<rss><channel></channel></rss>", src("a"), NOW), []);
  assert.deepEqual(parseFeed("<feed></feed>", src("a"), NOW), []);
  // Niezamknięty <item> nie daje bloku do sparsowania.
  assert.deepEqual(parseFeed("<rss><channel><item><title>Urwan", src("a"), NOW), []);
});

test("parseFeed: pomija wpisy bez tytułu i bez linku", () => {
  const xml = `<rss><channel>
    <item><title></title><link>https://a.test/1</link></item>
    <item><link>https://a.test/2</link></item>
    <item><title>Bez linku ani guid</title></item>
    <item><title>OK</title><link>https://a.test/3</link></item>
  </channel></rss>`;
  const out = parseFeed(xml, src("a"), NOW);
  assert.deepEqual(out.map((a) => a.url), ["https://a.test/3"]);
});

test("parseFeed: guid zastępuje brakujący link, brak daty to teraz", () => {
  const xml = `<rss><channel><item>
    <title>Z guid</title>
    <guid>https://a.test/g1</guid>
    <description>Opis</description>
  </item></channel></rss>`;
  const [a] = parseFeed(xml, src("a"), NOW);
  assert.equal(a!.url, "https://a.test/g1");
  assert.equal(a!.publishedAt, NOW);
});

test("parseFeed: nieprawidłowa data to teraz, dc:date jest czytana", () => {
  const bad = `<rss><channel><item>
    <title>Zła data</title><link>https://a.test/1</link>
    <pubDate>to nie jest data</pubDate>
  </item></channel></rss>`;
  assert.equal(parseFeed(bad, src("a"), NOW)[0]!.publishedAt, NOW);

  const dc = `<rss><channel><item>
    <title>DC</title><link>https://a.test/2</link>
    <dc:date>2026-12-07T09:00:00Z</dc:date>
  </item></channel></rss>`;
  assert.equal(parseFeed(dc, src("a"), NOW)[0]!.publishedAt, Date.parse("2026-12-07T09:00:00Z"));
});

test("parseFeed: Atom bez rel=alternate bierze pierwszy link, published zamiast updated", () => {
  const xml = `<feed xmlns="http://www.w3.org/2005/Atom"><entry>
    <title>Atom bez alternate</title>
    <link href="https://b.test/9"/>
    <published>2026-12-08T08:30:00Z</published>
    <content>Treść wpisu</content>
  </entry></feed>`;
  const [a] = parseFeed(xml, src("b", "world"), NOW);
  assert.equal(a!.url, "https://b.test/9");
  assert.equal(a!.summary, "Treść wpisu");
  assert.equal(a!.publishedAt, Date.parse("2026-12-08T08:30:00Z"));
});

test("parseFeed: obrazek z media:thumbnail i z enclosure, streszczenie ucinane do 280 znaków", () => {
  const long = "x".repeat(500);
  const xml = `<rss><channel>
    <item><title>Z thumb</title><link>https://a.test/1</link>
      <media:thumbnail url="https://a.test/t.jpg"/><description>Krótki</description></item>
    <item><title>Z enclosure</title><link>https://a.test/2</link>
      <enclosure url="https://a.test/e.jpg" type="image/jpeg"/><description>Krótki</description></item>
    <item><title>Długi</title><link>https://a.test/3</link>
      <description>${long}</description></item>
  </channel></rss>`;
  const out = parseFeed(xml, src("a"), NOW);
  assert.equal(out[0]!.imageUrl, "https://a.test/t.jpg");
  assert.equal(out[1]!.imageUrl, "https://a.test/e.jpg");
  assert.equal(out[2]!.summary.length, 280);
});

test("parseFeed: obrazek z media:content ma pierwszeństwo przed img w opisie", () => {
  const xml = `<rss><channel><item>
    <title>Z media</title><link>https://a.test/1</link>
    <media:content url="https://a.test/m.jpg" type="image/jpeg"/>
    <description><img src="https://a.test/inline.jpg"></description>
  </item></channel></rss>`;
  assert.equal(parseFeed(xml, src("a"), NOW)[0]!.imageUrl, "https://a.test/m.jpg");
});

test("parseFeed: content:encoded ma pierwszeństwo przed description", () => {
  const xml = `<rss><channel><item>
    <title>T</title><link>https://a.test/1</link>
    <description>Krótki opis</description>
    <content:encoded><![CDATA[<p>Pełna treść</p>]]></content:encoded>
  </item></channel></rss>`;
  assert.equal(parseFeed(xml, src("a"), NOW)[0]!.summary, "Pełna treść");
});

test("guessTopic: wykrywa temat, przy braku dopasowania wraca fallback", () => {
  assert.equal(guessTopic("Nowy procesor AMD i GPU", "other"), "tech");
  assert.equal(guessTopic("Mecz Polska — Niemcy", "other"), "sport");
  assert.equal(guessTopic("Zupełnie neutralny tekst o niczym", "world"), "world");
  assert.equal(guessTopic("", "other"), "other");
});

test("guessTopic: kolejność reguł wygrywa z kolejnością słów w tekście", () => {
  // "science" jest sprawdzane przed "culture", choć "film" jest wcześniej w tekście.
  assert.equal(guessTopic("Nowy film o locie w kosmos", "other"), "science");
});

test("guessTopic: serwis tematyczny nie zmienia tematu przez jedno przypadkowe slowo", () => {
  // Wczesniej "gra" => gaming, a "polski" => poland, choc to artykuly ze zrodel technologicznych.
  assert.equal(guessTopic("Pamiętacie jeszcze ALLPlayera? Polski odtwarzacz multimedialny powraca", "tech"), "tech");
  assert.equal(guessTopic("Jak działa gra w otwarte karty z klientem", "business"), "business");
});

test("guessTopic: dzial w adresie URL jest mocna wskazowka", () => {
  const url = "https://www.telepolis.pl/rozrywka/telewizja-i-vod/gra-o-tron-zastapi-jona-snowa";
  assert.equal(guessTopic("Gra o Tron zastąpi Jona Snowa kimś innym w nowym spin-offie", "tech", { url }), "culture");
  assert.equal(guessTopic("Wynik", "tech", { url: "https://x.pl/sport/pilka-nozna/wynik" }), "sport");
});

test("guessTopic: kilka slow w tytule przebija domyslny temat zrodla", () => {
  const title = "Mecz Ligi Mistrzów: bramka w ostatniej minucie";
  assert.equal(guessTopic(title, "tech", { title }), "sport");
});

test("guessTopic: polskie litery i odmiana, krotkie skroty tylko jako cale slowa", () => {
  assert.equal(guessTopic("Giełda w Warszawie: inflacja spada", "other"), "business");
  assert.equal(guessTopic("Premier i Sejm o ustawie", "other"), "poland");
  assert.equal(guessTopic("Maintain a stable pain", "other"), "other", "'ai' w środku słowa nie jest AI");
  assert.equal(guessTopic("Nowy model AI od OpenAI", "other"), "tech");
});

test("guessTopic: gdy brak wskazowek i fallback other, zostaje other", () => {
  assert.equal(guessTopic("Zwykły tekst bez słów kluczowych", "other"), "other");
});

test("parseFeed: link RSS z &amp; to jeden adres, a nie parametr „amp;b”", () => {
  const item = (link: string) => `<rss><channel><item><title>T</title><link>${link}</link></item></channel></rss>`;
  assert.equal(parseFeed(item("https://a.test/n?a=1&amp;b=2"), src("a"), NOW)[0]!.url, "https://a.test/n?a=1&b=2");
  assert.equal(parseFeed(item("https://a.test/n?utm_source=rss&amp;utm_medium=feed"), src("a"), NOW)[0]!.url, "https://a.test/n");
  assert.equal(parseFeed(item("<![CDATA[https://a.test/n?a=1&b=2]]>"), src("a"), NOW)[0]!.url, "https://a.test/n?a=1&b=2");
});

test("parseFeed: pomija wpis, którego link nie jest adresem http(s)", () => {
  for (const link of ["javascript:alert(1)", "intent://x#Intent;end", "/artykul", "12345"]) {
    const xml = `<rss><channel><item><title>T</title><link>${link}</link></item></channel></rss>`;
    assert.deepEqual(parseFeed(xml, src("a"), NOW), [], link);
  }
});

test("parseFeed: obrazek tylko z adresu http(s), a //host dostaje https", () => {
  const image = (url: string) =>
    parseFeed(
      `<rss><channel><item><title>T</title><link>https://a.test/1</link><media:content url="${url}"/></item></channel></rss>`,
      src("a"),
      NOW,
    )[0]!.imageUrl;
  assert.equal(image("//cdn.test/i.jpg"), "https://cdn.test/i.jpg");
  assert.equal(image("javascript:alert(1)"), undefined);
  assert.equal(image("/i.jpg"), undefined);
});

test("parseFeed: apostrof w adresie Atom nie ucina linku", () => {
  const xml = `<feed><entry><title>T</title><link rel="alternate" href="https://b.test/it's?x='1'"/></entry></feed>`;
  assert.equal(parseFeed(xml, src("b"), NOW)[0]!.url, "https://b.test/it's?x=%271%27");
});
