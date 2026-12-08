CREATE TABLE sources (
  id             TEXT PRIMARY KEY,
  name           TEXT NOT NULL,
  feed_url       TEXT NOT NULL UNIQUE CHECK (feed_url LIKE 'https://%'),
  default_topic  TEXT NOT NULL,
  weight         REAL NOT NULL DEFAULT 1 CHECK (weight >= 0 AND weight <= 2),
  lang           TEXT NOT NULL CHECK (lang IN ('pl', 'en')),
  etag           TEXT,
  last_modified  TEXT,
  last_fetched_at INTEGER,
  fail_count     INTEGER NOT NULL DEFAULT 0,
  next_fetch_at  INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE articles (
  id           TEXT PRIMARY KEY,
  source_id    TEXT NOT NULL REFERENCES sources(id) ON DELETE CASCADE,
  title        TEXT NOT NULL,
  url          TEXT NOT NULL UNIQUE,
  summary      TEXT NOT NULL DEFAULT '',
  image_url    TEXT,
  published_at INTEGER NOT NULL,
  topic        TEXT NOT NULL,
  fetched_at   INTEGER NOT NULL
);

CREATE INDEX idx_articles_published ON articles (published_at DESC);
CREATE INDEX idx_articles_source    ON articles (source_id, published_at DESC);
CREATE INDEX idx_sources_due        ON sources (next_fetch_at);
