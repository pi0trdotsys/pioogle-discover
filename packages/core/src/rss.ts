import type { Article, Source, Topic } from "./types.ts";
import { canonicalUrl, decodeEntities, hashId, isWebUrl, stripHtml } from "./normalize.ts";

/**
 * Slowa kluczowe tematow. `stems` to poczatki wyrazow (dopasowanie z odmiana: "inteligencj" lapie "inteligencji"),
 * `exact` to calkowite tokeny (krotkie skroty typu "ai", "ue", "f1", zeby nie lapac ich w srodku innych slow).
 * Granice slow sa unicode'owe – `\b` w JS nie rozpoznaje polskich liter jako znakow slowa.
 */
interface Keywords {
  stems: string[];
  exact?: string[];
}

const TOPIC_KEYWORDS: Record<Exclude<Topic, "other">, Keywords> = {
  tech: {
    stems: ["sztuczn", "inteligencj", "android", "iphone", "procesor", "smartfon", "telefon", "laptop", "komputer", "linux", "windows",
      "oprogramowan", "aplikacj", "cyberbezpiecz", "cyberatak", "haker", "chatgpt", "openai", "nvidia", "samsung", "xiaomi", "apple",
      "microsoft", "software", "router", "algorytm", "chmur", "dron", "robot", "gadżet", "gadzet", "kart graficzn", "smartwatch"],
    exact: ["ai", "ios", "gpu", "cpu", "chip", "amd", "intel", "5g", "wi-fi", "wifi", "pc"],
  },
  gaming: {
    stems: ["playstation", "xbox", "nintendo", "esport", "gameplay", "gaming", "growy", "growa", "growe"],
    exact: ["gier", "gry", "game", "games", "ps5", "ps4", "steam", "rpg", "fps", "dlc", "switch", "gta"],
  },
  science: {
    stems: ["nauk", "badani", "kosm", "odkry", "fizyk", "biolog", "astronom", "planet", "teleskop", "ewolucj", "mózg", "mozg", "klimat"],
    exact: ["nasa", "esa", "space", "dna", "cern"],
  },
  business: {
    stems: ["giełd", "gield", "inflacj", "bank", "rynk", "akcj", "gospodar", "econom", "podatk", "kredyt", "inwest", "przychod", "zysk", "stock"],
    exact: ["rynek", "market", "pln", "pkb"],
  },
  sport: {
    stems: ["mecz", "liga", "piłk", "pilk", "siatk", "tenis", "olimp", "mistrzostw", "bramk", "trener", "żużel", "zuzel", "formuł", "formul"],
    exact: ["f1", "football", "nba", "nhl"],
  },
  health: {
    stems: ["zdrowi", "lekarz", "chorob", "szczepion", "diet", "leczeni", "szpital", "nowotwor", "medycyn", "witamin", "health"],
    exact: ["rak"],
  },
  culture: {
    stems: ["film", "serial", "muzyk", "koncert", "książk", "ksiazk", "album", "kino", "netflix", "hbo", "teatr", "wystaw", "spin-off", "aktor", "reżyser", "rezyser", "disney", "oscar", "festiwal", "komiks"],
  },
  poland: {
    stems: ["sejm", "senat", "rząd", "rzad", "prezydent", "minister", "ministr", "polityk", "tusk", "nawrocki", "kaczyński", "warszaw"],
    exact: ["premier", "ustawa", "ustawy", "ustawie"],
  },
  world: {
    stems: ["wojn", "ukrain", "chin", "rosj", "izrael", "gaza", "trump", "putin", "biden", "iran", "unia europejsk"],
    exact: ["usa", "ue", "onz", "nato"],
  },
};

const TOPIC_ORDER = Object.keys(TOPIC_KEYWORDS) as Exclude<Topic, "other">[];
const WORD = "[\\p{L}\\p{N}]";

function compile(k: Keywords): RegExp[] {
  const stems = k.stems.map((s) => new RegExp(`(?<!${WORD})${escapeRe(s)}${WORD}*`, "iu"));
  const exact = (k.exact ?? []).map((s) => new RegExp(`(?<!${WORD})${escapeRe(s)}(?!${WORD})`, "iu"));
  return [...stems, ...exact];
}
const escapeRe = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
const COMPILED = Object.fromEntries(TOPIC_ORDER.map((t) => [t, compile(TOPIC_KEYWORDS[t])])) as Record<Exclude<Topic, "other">, RegExp[]>;

/** Segmenty adresu artykulu, ktore jednoznacznie wskazuja dzial serwisu (np. /sport/, /nauka/). */
const URL_HINTS: [RegExp, Exclude<Topic, "other">][] = [
  [/\/(sport|sports|pilka-nozna|siatkowka)(\/|-|$)/i, "sport"],
  [/\/(nauka|science|kosmos)(\/|-|$)/i, "science"],
  [/\/(gry|gaming|games|esport)(\/|-|$)/i, "gaming"],
  [/\/(film|filmy|seriale|kultura|rozrywka|telewizja|muzyka|kino|popkultura)(\/|-|$)/i, "culture"],
  [/\/(zdrowie|health|medycyna)(\/|-|$)/i, "health"],
  [/\/(biznes|business|ekonomia|finanse|gielda)(\/|-|$)/i, "business"],
  [/\/(swiat|world|zagranica)(\/|-|$)/i, "world"],
  [/\/(polska|kraj|polityka)(\/|-|$)/i, "poland"],
  [/\/(tech|technologia|technology|mobile|sprzet|nowe-technologie|oprogramowanie)(\/|-|$)/i, "tech"],
];

/** Punkty, ktore dostaje temat domyslny zrodla – serwis tematyczny ma przewage nad pojedynczym slowem w tekscie. */
const SOURCE_PRIOR = 3;
const URL_HINT_POINTS = 4;

export interface TopicContext {
  /** Sam tytul: slowo w tytule liczy sie podwojnie wzgledem slowa w streszczeniu. */
  title?: string;
  /** Adres artykulu – segment dzialu (np. /sport/) to mocna wskazowka. */
  url?: string;
}

/**
 * Wybiera temat przez punktowanie: kazde slowo kluczowe to 1 pkt (2, gdy jest w tytule), segment dzialu w adresie
 * to 4 pkt, a temat domyslny zrodla dostaje 3 pkt zapasu. Dzieki temu artykul z serwisu technologicznego nie zmienia
 * tematu przez jedno przypadkowe slowo ("gra", "polski"), ale wyrazna wskazowka (dzial w URL, kilka slow w tytule) go zmienia.
 * Remis rozstrzyga temat domyslny, potem kolejnosc w `TOPIC_KEYWORDS`.
 */
/** Wersja klasyfikatora tematów – podbij przy zmianie reguł, a cron przeklasyfikuje starsze artykuły w bazie. */
export const TOPIC_VERSION = 2;

export function guessTopic(text: string, fallback: Topic, ctx: TopicContext = {}): Topic {
  const scores = new Map<Topic, number>();
  const add = (t: Topic, n: number) => scores.set(t, (scores.get(t) ?? 0) + n);
  if (fallback !== "other") add(fallback, SOURCE_PRIOR);
  for (const topic of TOPIC_ORDER) {
    for (const re of COMPILED[topic]) {
      if (re.test(text)) add(topic, 1);
      if (ctx.title && re.test(ctx.title)) add(topic, 1);
    }
  }
  if (ctx.url) {
    for (const [re, topic] of URL_HINTS) {
      if (re.test(ctx.url)) {
        add(topic, URL_HINT_POINTS);
        break;
      }
    }
  }
  let best: Topic = fallback;
  let bestScore = 0;
  const order: Topic[] = fallback !== "other" ? [fallback, ...TOPIC_ORDER.filter((t) => t !== fallback)] : TOPIC_ORDER;
  for (const t of order) {
    const s = scores.get(t) ?? 0;
    if (s > bestScore) {
      best = t;
      bestScore = s;
    }
  }
  return best;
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
    // Wartosc konczy sie tym samym cudzyslowem, ktorym sie zaczela: w adresie moze byc apostrof.
    const a = new RegExp(`${attrName}\\s*=\\s*("[^"]+"|'[^']+')`, "i").exec(attrs);
    if (a) return decodeEntities(a[1]!.slice(1, -1));
  }
  return undefined;
}

function firstImage(block: string, html: string): string | undefined {
  const raw =
    attr(block, "media:content", "url") ??
    attr(block, "media:thumbnail", "url") ??
    attr(block, "enclosure", "url", /type\s*=\s*["']image\//i) ??
    /<img[^>]+src\s*=\s*["']([^"']+)["']/i.exec(html)?.[1];
  // `//cdn.example/i.jpg` znaczy "protokol strony", a tu strony nie ma, wiec dopisujemy https.
  const url = raw?.trim().replace(/^\/\//, "https://");
  return url && isWebUrl(url) ? url : undefined;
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
      : decodeEntities(tag(block, "link") ?? tag(block, "guid") ?? "");
    if (!title || !rawUrl) continue;
    const url = canonicalUrl(rawUrl.trim());
    if (!isWebUrl(url)) continue;

    const html = decodeEntities(
      tag(block, "content:encoded") ?? tag(block, "description") ?? tag(block, "summary") ?? tag(block, "content") ?? "",
    );
    const summary = stripHtml(html).slice(0, 280);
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
      topic: guessTopic(`${title} ${summary}`, source.defaultTopic, { title, url }),
    });
  }
  return out;
}
