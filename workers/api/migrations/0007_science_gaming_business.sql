-- Zrodla spoza tech: nauka, gry, biznes. Domykaja puste nisze (business mial 0 zrodel,
-- gaming 2, science 4). Sprawdzone 2026-12-09 (HTTP 200, poprawny RSS, >= 3 wpisy mlodsze
-- niz 14 dni) zgodnie z parserem @pioogle/core.
INSERT OR IGNORE INTO sources (id, name, feed_url, default_topic, weight, lang) VALUES
  ('quanta', 'Quanta Magazine', 'https://api.quantamagazine.org/feed/', 'science', 1.1, 'en'),
  ('physorg', 'Phys.org', 'https://phys.org/rss-feed/', 'science', 0.9, 'en'),
  ('sciencedaily', 'ScienceDaily', 'https://www.sciencedaily.com/rss/all.xml', 'science', 0.8, 'en'),
  ('pcgamer', 'PC Gamer', 'https://www.pcgamer.com/rss/', 'gaming', 0.9, 'en'),
  ('rps', 'Rock Paper Shotgun', 'https://www.rockpapershotgun.com/feed', 'gaming', 0.9, 'en'),
  ('cdaction', 'CD Action', 'https://www.cdaction.pl/rss.xml', 'gaming', 0.9, 'pl'),
  ('moneypl', 'Money.pl', 'https://www.money.pl/rss/', 'business', 0.8, 'pl');
