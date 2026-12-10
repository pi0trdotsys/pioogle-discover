-- Wersja klasyfikatora tematów, którym oznaczono artykuł. Istniejące wiersze dostają 1 (stary klasyfikator),
-- a cron przeklasyfikowuje je partiami do aktualnego TOPIC_VERSION z @pioogle/core (patrz reclassifyTopics).
ALTER TABLE articles ADD COLUMN topic_v INTEGER NOT NULL DEFAULT 1;
CREATE INDEX idx_articles_topic_v ON articles (topic_v);
