-- Polskie zrodla spoza technologii: obronnosc/przemysl, media, gry.
-- Sprawdzone 2026-12-09 (HTTP 200, poprawny RSS, >= 3 wpisy z ostatnich 7 dni)
-- zgodnie z parserem @pioogle/core. Reszta kandydatow z tej rundy juz jest w bazie
-- albo nie udostepnia dzialajacego RSS (m.in. dobreprogramy, PPE, Komorkomania, Onet).
INSERT OR IGNORE INTO sources (id, name, feed_url, default_topic, weight, lang) VALUES
  ('defence24', 'Defence24', 'https://www.defence24.pl/feed', 'tech', 0.9, 'pl'),
  ('presspl', 'Press.pl', 'https://press.pl/rss', 'business', 0.7, 'pl'),
  ('lowcygier', 'Łowcy Gier', 'https://lowcygier.pl/feed/', 'gaming', 0.8, 'pl');
