-- Źródła sprawdzone 2026-12-08 (HTTP 200, poprawny RSS/Atom). Wagi to punkt wyjścia, użytkownik może je zmienić.
INSERT OR IGNORE INTO sources (id, name, feed_url, default_topic, weight, lang) VALUES
  ('spidersweb',    'Spider''s Web',     'https://spidersweb.pl/feed',                              'tech',    1.0, 'pl'),
  ('antyweb',       'Antyweb',           'https://antyweb.pl/feed',                                 'tech',    1.0, 'pl'),
  ('benchmark',     'Benchmark',         'https://www.benchmark.pl/rss/aktualnosci-pliki.xml',      'tech',    1.0, 'pl'),
  ('chip',          'Chip',              'https://www.chip.pl/feed',                                'tech',    0.9, 'pl'),
  ('niebezpiecznik','Niebezpiecznik',    'https://niebezpiecznik.pl/feed/',                         'tech',    1.1, 'pl'),
  ('gryonline',     'Gry-Online',        'https://www.gry-online.pl/rss/news.xml',                  'gaming',  1.0, 'pl'),
  ('eurogamer',     'Eurogamer.pl',      'https://www.eurogamer.pl/feed',                           'gaming',  1.0, 'pl'),
  ('naukawpolsce',  'Nauka w Polsce',    'https://naukawpolsce.pl/rss.xml',                         'science', 1.1, 'pl'),
  ('polsatnews',    'Polsat News',       'https://www.polsatnews.pl/rss/wszystkie.xml',             'poland',  0.9, 'pl'),
  ('verge',         'The Verge',         'https://www.theverge.com/rss/index.xml',                  'tech',    0.9, 'en'),
  ('nasa',          'NASA',              'https://www.nasa.gov/feed/',                              'science', 1.1, 'en'),
  ('bbcworld',      'BBC News World',    'https://feeds.bbci.co.uk/news/world/rss.xml',             'world',   1.0, 'en');
