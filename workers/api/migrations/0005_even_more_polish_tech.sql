-- Kolejne polskie zrodla technologiczne (bezpieczenstwo, sprzet, telefony, biznes).
-- Sprawdzone 2026-12-08 (HTTP 200, poprawny RSS z swiezymi datami).
INSERT OR IGNORE INTO sources (id, name, feed_url, default_topic, weight, lang) VALUES
  ('computerworld', 'Computerworld', 'https://www.computerworld.pl/rss', 'tech', 0.9, 'pl'),
  ('gsmmaniak', 'GSMManiak', 'https://gsmmaniak.pl/feed/', 'tech', 0.9, 'pl'),
  ('komputerswiat', 'Komputer Świat', 'https://www.komputerswiat.pl/.feed', 'tech', 1.0, 'pl'),
  ('cyberdefence24', 'CyberDefence24', 'https://cyberdefence24.pl/feed', 'tech', 0.9, 'pl'),
  ('techradarpl', 'TechRadar Polska', 'https://www.techradar.com/pl/rss', 'tech', 0.8, 'pl');
