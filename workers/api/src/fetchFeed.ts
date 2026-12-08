import { parseFeed, type Article, type Source } from "@pioogle/core";

export const MAX_BODY_BYTES = 3 * 1024 * 1024;
export const FETCH_TIMEOUT_MS = 8000;
/** Generyczny UA: bez adresów kontaktowych ani danych osobowych. */
export const USER_AGENT = "PioogleDiscover/0.1 (RSS reader)";

export interface Validators {
  etag: string | null;
  lastModified: string | null;
}

export type FetchResult =
  | { kind: "ok"; articles: Article[]; validators: Validators }
  | { kind: "not_modified" }
  | { kind: "error"; reason: string };

/** Dekoduje ciało wg charsetu z nagłówka lub deklaracji XML (część polskich serwisów używa ISO-8859-2). */
export function decodeBody(buf: ArrayBuffer, contentType: string | null): string {
  const fromHeader = /charset=["']?([\w-]+)/i.exec(contentType ?? "")?.[1];
  let label = fromHeader;
  if (!label) {
    const head = new TextDecoder("latin1").decode(buf.slice(0, 200));
    label = /<\?xml[^>]*encoding=["']([\w-]+)["']/i.exec(head)?.[1];
  }
  try {
    return new TextDecoder(label ?? "utf-8").decode(buf);
  } catch {
    return new TextDecoder("utf-8").decode(buf);
  }
}

export interface FetchOptions {
  fetchImpl?: typeof fetch;
  now?: number;
  etag?: string | null;
  lastModified?: string | null;
}

/**
 * Pobiera i parsuje jeden feed. Bez zapisu do bazy – czysta funkcja względem `fetchImpl`, więc łatwa do testów.
 * Obsługuje warunkowe GET (ETag / Last-Modified), limit rozmiaru i limit czasu.
 */
export async function fetchFeed(
  source: Pick<Source, "id" | "feedUrl" | "defaultTopic" | "weight" | "lang" | "name">,
  opts: FetchOptions = {},
): Promise<FetchResult> {
  const doFetch = opts.fetchImpl ?? fetch;
  const headers: Record<string, string> = {
    "User-Agent": USER_AGENT,
    Accept: "application/rss+xml, application/atom+xml, application/xml;q=0.9, text/xml;q=0.8",
  };
  if (opts.etag) headers["If-None-Match"] = opts.etag;
  if (opts.lastModified) headers["If-Modified-Since"] = opts.lastModified;

  let res: Response;
  try {
    res = await doFetch(source.feedUrl, { headers, signal: AbortSignal.timeout(FETCH_TIMEOUT_MS), redirect: "follow" });
  } catch (e) {
    return { kind: "error", reason: e instanceof Error ? e.name : "fetch_failed" };
  }

  if (res.status === 304) return { kind: "not_modified" };
  if (!res.ok) return { kind: "error", reason: `http_${res.status}` };

  const declared = Number(res.headers.get("content-length") ?? 0);
  if (declared > MAX_BODY_BYTES) return { kind: "error", reason: "too_large" };

  const buf = await res.arrayBuffer();
  if (buf.byteLength > MAX_BODY_BYTES) return { kind: "error", reason: "too_large" };

  const xml = decodeBody(buf, res.headers.get("content-type"));
  if (!/<(rss|feed|rdf:RDF)\b/i.test(xml)) return { kind: "error", reason: "not_a_feed" };

  const articles = parseFeed(xml, source as Source, opts.now ?? Date.now());
  return {
    kind: "ok",
    articles,
    validators: { etag: res.headers.get("etag"), lastModified: res.headers.get("last-modified") },
  };
}

/** Wykładniczy backoff po błędach: 15 min × 2^n, maks. 6 h. */
export function nextFetchDelayMs(failCount: number): number {
  const base = 15 * 60_000;
  return Math.min(base * 2 ** Math.max(0, failCount), 6 * 3_600_000);
}
