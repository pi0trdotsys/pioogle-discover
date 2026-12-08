-- Wiecej polskich zrodel technologicznych, o elektronice, AI i bezpieczenstwie.
-- Sprawdzone 2026-12-08 (HTTP 200, poprawny RSS/Atom ze swiezymi datami).
INSERT OR IGNORE INTO sources (id, name, feed_url, default_topic, weight, lang) VALUES
  ('telepolis', 'Telepolis', 'https://www.telepolis.pl/rss', 'tech', 1.0, 'pl'),
  ('ithardware', 'IThardware', 'https://ithardware.pl/feed', 'tech', 0.9, 'pl'),
  ('mobirank', 'Mobirank', 'https://mobirank.pl/feed/', 'tech', 1.0, 'pl'),
  ('itwiz', 'ITwiz', 'https://itwiz.pl/feed/', 'tech', 0.9, 'pl'),
  ('sekurak', 'Sekurak', 'https://sekurak.pl/feed/', 'tech', 1.0, 'pl'),
  ('zaufanatrzeciastrona', 'Zaufana Trzecia Strona', 'https://zaufanatrzeciastrona.pl/feed.xml', 'tech', 1.0, 'pl'),
  ('dziennikinternautow', 'Dziennik Internautów', 'https://di.com.pl/feed', 'tech', 0.9, 'pl'),
  ('wptech', 'WP Tech', 'https://tech.wp.pl/rss/aktualnosci', 'tech', 0.9, 'pl'),
  ('optyczne', 'Optyczne.pl', 'https://www.optyczne.pl/rss.xml', 'tech', 0.9, 'pl'),
  ('interiatech', 'Interia Technologie', 'https://geekweek.interia.pl/feed', 'tech', 0.9, 'pl'),
  ('rmfnauka', 'RMF24 Nauka', 'https://www.rmf24.pl/nauka/feed', 'science', 0.8, 'pl');

-- Czesc angielskich zrodel z migracji 0003 jest usuwana (wraz z artykulami), zeby polskie dominowaly.
-- Pozostale angielskie dostaja nizsza wage.
DELETE FROM articles WHERE source_id IN ('9to5mac', 'androidpolice', 'xda', 'theregister', 'marktechpost', 'hackernews', 'techmeme', 'gizmodo', 'cnet', 'digitaltrends');
DELETE FROM sources WHERE id IN ('9to5mac', 'androidpolice', 'xda', 'theregister', 'marktechpost', 'hackernews', 'techmeme', 'gizmodo', 'cnet', 'digitaltrends');
UPDATE sources SET weight = 0.7 WHERE lang = 'en' AND id IN ('techcrunch', 'wired', 'engadget', 'tomshardware', 'androidauthority', '9to5google', 'gsmarena', 'techreview');
