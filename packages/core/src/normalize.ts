const ENTITIES: Record<string, string> = {
  amp: "&",
  lt: "<",
  gt: ">",
  quot: '"',
  apos: "'",
  nbsp: " ",
  hellip: "…",
  ndash: "–",
  mdash: "—",
};

export function decodeEntities(s: string): string {
  return s.replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (whole, e: string) => {
    if (e[0] === "#") {
      const code = e[1]!.toLowerCase() === "x" ? parseInt(e.slice(2), 16) : parseInt(e.slice(1), 10);
      return Number.isFinite(code) && code > 0 && code < 0x110000 ? String.fromCodePoint(code) : whole;
    }
    return ENTITIES[e.toLowerCase()] ?? whole;
  });
}

export function stripHtml(s: string): string {
  return decodeEntities(
    s
      .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
      .replace(/<(script|style)[\s\S]*?<\/\1>/gi, " ")
      .replace(/<[^>]+>/g, " "),
  )
    .replace(/\s+/g, " ")
    .trim();
}

const TRACKING = /^(utm_\w+|fbclid|gclid|mc_cid|mc_eid|ref|ref_src|igshid|yclid)$/i;

/** Usuwa parametry śledzące, fragment i końcowe slashe – podstawa deduplikacji po URL. */
export function canonicalUrl(raw: string): string {
  try {
    const u = new URL(raw);
    u.hash = "";
    u.protocol = u.protocol === "http:" ? "https:" : u.protocol;
    for (const k of [...u.searchParams.keys()]) if (TRACKING.test(k)) u.searchParams.delete(k);
    u.searchParams.sort();
    let path = u.pathname;
    while (path.length > 1 && path.endsWith("/")) path = path.slice(0, -1);
    u.pathname = path;
    return u.toString();
  } catch {
    return raw;
  }
}

/** Czy to pełny adres http(s). Kanał może podać `javascript:`, `intent:` albo samą ścieżkę – takich adresów nie otwieramy. */
export function isWebUrl(raw: string): boolean {
  try {
    return /^https?:$/.test(new URL(raw).protocol);
  } catch {
    return false;
  }
}

/** FNV-1a 64-bit (BigInt) – stabilne ID bez node:crypto (działa także w Workers/WebView). */
export function hashId(s: string): string {
  let h = 0xcbf29ce484222325n;
  for (let i = 0; i < s.length; i++) {
    h ^= BigInt(s.charCodeAt(i));
    h = (h * 0x100000001b3n) & 0xffffffffffffffffn;
  }
  return h.toString(16).padStart(16, "0");
}

const STOP = new Set([
  "i", "w", "z", "na", "do", "o", "że", "to", "się", "jest", "po", "za", "od", "dla", "co", "jak",
  "the", "a", "an", "of", "to", "in", "on", "for", "and", "is", "at", "by",
]);

/**
 * Tokeny do porównywania tytułów między źródłami: jak `titleTokens`, ale z uproszczonym stemmingiem (długie słowa
 * skracamy do 6 liter, więc "Apple"/"Applem" czy "premiera"/"premierę" się schodzą). Liczby zostają jak są.
 */
export function storyTokens(title: string): Set<string> {
  return new Set([...titleTokens(title)].map((t) => (t.length > 6 ? t.slice(0, 6) : t)));
}

export function titleTokens(title: string): Set<string> {
  return new Set(
    title
      .toLowerCase()
      .normalize("NFKD")
      .replace(/[̀-ͯ]/g, "")
      .replace(/ł/g, "l")
      .split(/[^a-z0-9]+/)
      .filter((t) => t.length > 2 && !STOP.has(t)),
  );
}
