import type { Article, Source, Topic } from "./types.ts";
import { canonicalUrl, decodeEntities, hashId, stripHtml } from "./normalize.ts";

const TOPIC_KEYWORDS: Record<Exclude<Topic, "other">, RegExp> = {
  tech: /\b(ai|sztuczn\w+ inteligencj\w+|android|iphone|procesor|smartfon|linux|software|aplikacj\w+|cyber\w*|chip|gpu)\b/i,
  gaming: /\b(gra|gry|games?|playstation|xbox|nintendo|steam|esport\w*)\b/i,
  science: /\b(nauk\w+|badani\w+|kosmos|nasa|esa|odkry\w+|fizyk\w+|biolog\w+|space)\b/i,
  business: /\b(gie[łl]d\w+|inflacj\w+|bank\w*|rynek|akcje|gospodar\w+|econom\w+|market)\b/i,
  sport: /\b(mecz\w*|liga|piłk\w+|siatk\w+|tenis\w*|f1|football|nba)\b/i,
  health: /\b(zdrowi\w+|lekarz\w*|choroba|szczepionk\w+|dieta|health)\b/i,
  culture: /\b(film\w*|serial\w*|muzyk\w+|koncert\w*|książk\w+|ksiazk\w+|album)\b/i,
  poland: /\b(polsk\w+|sejm|rząd|rzad|warszaw\w+|premier)\b/i,
  world: /\b(wojn\w+|ukrain\w+|usa|chiny|ue|unia europejska|onz|nato)\b/i,
};

export function guessTopic(text: string, fallback: Topic): Topic {
  for (const [topic, re] of Object.entries(TOPIC_KEYWORDS) as [Topic, RegExp][]) {
    if (re.test(text)) return topic;
  }
  return fallback;
}

function tag(block: string, name: string): string | undefined {
  const re = new RegExp(`<${name}\\b[^>]*>([\\s\\S]*?)</${name}>`, "i");
  const m = re.exec(block);
  if (!m) return undefined;
  return unwrapCdata(m[1]!).trim();
}

function unwrapCdata(s: string): string {
  const m = /^\s*<!\[CDATA\[([\s\S]*?)\]\]>\s*$/.exec(s);
  return m ? m[1]! : s;
}

function attr(block: string, tagName: string, attrName: string, filter?: RegExp): string | undefined {
  const re = new RegExp(`<${tagName}\\b([^>]*)/?>`, "gi");
  let m: RegExpExecArray | null;
  while ((m = re.exec(block))) {
    const attrs = m[1]!;
    if (filter && !filter.test(attrs)) continue;
    const a = new RegExp(`${attrName}\\s*=\\s*["']([^"']+)["']`, "i").exec(attrs);
    if (a) return decodeEntities(a[1]!);
  }
  return undefined;
}

function firstImage(block: string, html: string): string | undefined {
  return (
    attr(block, "media:content", "url") ??
    attr(block, "media:thumbnail", "url") ??
    attr(block, "enclosure", "url", /type\s*=\s*["']image\//i) ??
    /<img[^>]+src\s*=\s*["']([^"']+)["']/i.exec(html)?.[1]
  );
}

function parseDate(s: string | undefined, fallback: number): number {
  if (!s) return fallback;
  const t = Date.parse(s);
  return Number.isNaN(t) ? fallback : t;
}

/**
 * Minimalny, odporny parser RSS 2.0 i Atom. Celowo bez zależności, żeby działał
 * identycznie w Node, Cloudflare Workers i (po zbudowaniu) w WebView.
 */
export function parseFeed(xml: string, source: Source, now: number = Date.now()): Article[] {
  const isAtom = /<feed\b/i.test(xml) && /<entry\b/i.test(xml);
  const blocks = [...xml.matchAll(isAtom ? /<entry\b[\s\S]*?<\/entry>/gi : /<item\b[\s\S]*?<\/item>/gi)].map(
    (m) => m[0],
  );

  const out: Article[] = [];
  for (const block of blocks) {
    const title = stripHtml(tag(block, "title") ?? "");
    const rawUrl = isAtom
      ? (attr(block, "link", "href", /rel\s*=\s*["']alternate["']/i) ?? attr(block, "link", "href"))
      : (tag(block, "link") ?? tag(block, "guid"));
    if (!title || !rawUrl) continue;

    const html = decodeEntities(
      tag(block, "content:encoded") ?? tag(block, "description") ?? tag(block, "summary") ?? tag(block, "content") ?? "",
    );
    const summary = stripHtml(html).slice(0, 280);
    const url = canonicalUrl(rawUrl.trim());
    const publishedAt = Math.min(
      parseDate(tag(block, "pubDate") ?? tag(block, "published") ?? tag(block, "updated") ?? tag(block, "dc:date"), now),
      now, // ucinamy daty z przyszłości
    );

    const imageUrl = firstImage(block, html);
    out.push({
      id: hashId(url),
      sourceId: source.id,
      title,
      url,
      summary,
      ...(imageUrl ? { imageUrl } : {}),
      publishedAt,
      topic: guessTopic(`${title} ${summary}`, source.defaultTopic),
    });
  }
  return out;
}
