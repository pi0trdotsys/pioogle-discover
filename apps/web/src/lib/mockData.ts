import type { Source, Topic } from "./types";

export const MOCK_SOURCES: Source[] = [
  { id: "spidersweb", name: "Spider's Web", feedUrl: "https://spidersweb.pl/feed", defaultTopic: "tech", weight: 1, lang: "pl" },
  { id: "antyweb", name: "Antyweb", feedUrl: "https://antyweb.pl/feed", defaultTopic: "tech", weight: 1, lang: "pl" },
  { id: "benchmark", name: "Benchmark", feedUrl: "https://benchmark.pl/rss", defaultTopic: "tech", weight: 1, lang: "pl" },
  { id: "gryonline", name: "Gry-Online", feedUrl: "https://gry-online.pl/rss", defaultTopic: "gaming", weight: 1, lang: "pl" },
  { id: "ppe", name: "PPE.pl", feedUrl: "https://ppe.pl/rss", defaultTopic: "gaming", weight: 1, lang: "pl" },
  { id: "eurogamer", name: "Eurogamer.pl", feedUrl: "https://eurogamer.pl/feed", defaultTopic: "gaming", weight: 1, lang: "pl" },
  { id: "pulsnauki", name: "Puls Nauki", feedUrl: "https://pulsnauki.pl/feed", defaultTopic: "science", weight: 1, lang: "pl" },
  { id: "crazynauka", name: "Crazy Nauka", feedUrl: "https://crazynauka.pl/feed", defaultTopic: "science", weight: 1, lang: "pl" },
  { id: "wiadomosci24", name: "Wiadomości 24", feedUrl: "https://wiadomosci24.example/rss", defaultTopic: "world", weight: 1, lang: "pl" },
  { id: "kurier", name: "Kurier Światowy", feedUrl: "https://kurier.example/rss", defaultTopic: "world", weight: 1, lang: "pl" },
  { id: "sportpl", name: "Sport Dziś", feedUrl: "https://sportdzis.example/rss", defaultTopic: "sport", weight: 1, lang: "pl" },
  { id: "przeglad", name: "Przegląd Areny", feedUrl: "https://arena.example/rss", defaultTopic: "sport", weight: 1, lang: "pl" },
  { id: "verge", name: "The Verge", feedUrl: "https://www.theverge.com/rss/index.xml", defaultTopic: "tech", weight: 0.9, lang: "en" },
];

const img = (id: string) => `https://images.unsplash.com/photo-${id}?w=900&q=70&auto=format&fit=crop`;

export interface MockArticleSeed {
  id: string;
  sourceId: string;
  title: string;
  summary: string;
  topic: Topic;
  minutesAgo: number;
  image: string;
  /** Articles sharing a cluster describe the same story. */
  cluster?: string;
}

export const MOCK_ARTICLES: MockArticleSeed[] = [
  { id: "a1", sourceId: "spidersweb", cluster: "ai-model", topic: "tech", minutesAgo: 35, image: img("1677442136019-21780ecad995"), title: "Nowy model AI rozumie polski lepiej niż kiedykolwiek. Testujemy go w praktyce", summary: "Sprawdziliśmy, jak radzi sobie z idiomami, gwarą i urzędowymi pismami." },
  { id: "a2", sourceId: "antyweb", cluster: "ai-model", topic: "tech", minutesAgo: 70, image: img("1677442136019-21780ecad995"), title: "Premiera nowego modelu językowego: co zmienia dla polskich użytkowników?", summary: "Krótko o nowościach i ograniczeniach." },
  { id: "a3", sourceId: "verge", cluster: "ai-model", topic: "tech", minutesAgo: 95, image: img("1677442136019-21780ecad995"), title: "Nowy model językowy z lepszą obsługą języków europejskich", summary: "Anglojęzyczne omówienie premiery." },
  { id: "a4", sourceId: "gryonline", cluster: "gta", topic: "gaming", minutesAgo: 50, image: img("1542751371-adc38448a05e"), title: "Nowy zwiastun długo wyczekiwanej gry akcji pobił rekord wyświetleń w 24 godziny", summary: "Fani analizują każdą klatkę w poszukiwaniu detali o mapie." },
  { id: "a5", sourceId: "ppe", cluster: "gta", topic: "gaming", minutesAgo: 80, image: img("1542751371-adc38448a05e"), title: "Zwiastun hitu z otwartym światem: 10 rzeczy, które mogłeś przegapić", summary: "Lista easter eggów i nawiązań." },
  { id: "a6", sourceId: "eurogamer", cluster: "gta", topic: "gaming", minutesAgo: 140, image: img("1542751371-adc38448a05e"), title: "Twórcy potwierdzają okno premiery. Gra trafi najpierw na konsole", summary: "Wersja PC pojawi się później." },
  { id: "a7", sourceId: "pulsnauki", cluster: "mars", topic: "science", minutesAgo: 120, image: img("1446776811953-b23d57bd21aa"), title: "Łazik odkrył na Marsie skały, które mogły powstać w obecności wody", summary: "Naukowcy mówią o najciekawszej próbce od lat." },
  { id: "a8", sourceId: "crazynauka", cluster: "mars", topic: "science", minutesAgo: 200, image: img("1446776811953-b23d57bd21aa"), title: "Woda na Marsie? Nowe dane z łazika rozpalają wyobraźnię", summary: "Co naprawdę wiemy, a co to spekulacje." },
  { id: "a9", sourceId: "wiadomosci24", cluster: "climate", topic: "world", minutesAgo: 90, image: img("1451187580459-43490279c0fa"), title: "Szczyt klimatyczny kończy się porozumieniem w sprawie finansowania transformacji", summary: "Kraje rozwinięte zobowiązały się do nowych wpłat." },
  { id: "a10", sourceId: "kurier", cluster: "climate", topic: "world", minutesAgo: 150, image: img("1451187580459-43490279c0fa"), title: "Porozumienie klimatyczne przyjęte w ostatniej chwili. Co zawiera?", summary: "Najważniejsze punkty dokumentu w pigułce." },
  { id: "a11", sourceId: "sportpl", cluster: "football", topic: "sport", minutesAgo: 60, image: img("1574629810360-7efbbe195018"), title: "Reprezentacja wygrywa w doliczonym czasie i awansuje z pierwszego miejsca", summary: "Bramka w 93. minucie dała zwycięstwo." },
  { id: "a12", sourceId: "przeglad", cluster: "football", topic: "sport", minutesAgo: 75, image: img("1574629810360-7efbbe195018"), title: "Dramat do ostatniej sekundy! Oceny piłkarzy po meczu kadry", summary: "Kto zagrał najlepiej, a kto zawiódł." },
  { id: "a13", sourceId: "benchmark", topic: "tech", minutesAgo: 180, image: img("1518770660439-4636190af475"), title: "Test nowych procesorów do laptopów: bateria trzyma nawet 20 godzin", summary: "Zmierzyliśmy wydajność i czas pracy." },
  { id: "a14", sourceId: "spidersweb", topic: "tech", minutesAgo: 240, image: img("1488229297570-58520851e868"), title: "Aktualizacja Androida wprowadza nowe gesty i lepszą prywatność", summary: "Sprawdź, czy twój telefon ją dostanie." },
  { id: "a15", sourceId: "gryonline", topic: "gaming", minutesAgo: 300, image: img("1606144042614-b2417e99c4e3"), title: "Polskie studio zapowiada RPG w klimacie słowiańskiego folkloru", summary: "Pierwsze grafiki koncepcyjne robią wrażenie." },
  { id: "a16", sourceId: "eurogamer", topic: "gaming", minutesAgo: 420, image: img("1550745165-9bc0b252726f"), title: "Retro wraca do łask: kolekcjonerzy płacą fortunę za stare kartridże", summary: "Rynek gier retro rośnie z roku na rok." },
  { id: "a17", sourceId: "pulsnauki", topic: "science", minutesAgo: 360, image: img("1532094349884-543bc11b234d"), title: "Polscy chemicy opracowali tańszą metodę recyklingu baterii", summary: "Technologia może trafić do przemysłu za trzy lata." },
  { id: "a18", sourceId: "crazynauka", topic: "science", minutesAgo: 500, image: img("1446776811953-b23d57bd21aa"), title: "Teleskop uchwycił galaktykę sprzed 13 miliardów lat", summary: "To jedno z najstarszych znanych obiektów." },
  { id: "a19", sourceId: "kurier", topic: "world", minutesAgo: 220, image: img("1529107386315-e1a2ed48a620"), title: "Wybory w kraju sąsiedzkim: frekwencja najwyższa od dekady", summary: "Wyniki poznamy jutro rano." },
  { id: "a20", sourceId: "wiadomosci24", topic: "world", minutesAgo: 600, image: img("1504711434969-e33886168f5c"), title: "Unia Europejska przyjmuje nowe przepisy o ochronie danych dzieci", summary: "Platformy będą miały rok na dostosowanie." },
  { id: "a21", sourceId: "przeglad", topic: "sport", minutesAgo: 260, image: img("1517649763962-0c623066013b"), title: "Polski kolarz na podium klasyku. Najlepszy wynik od lat", summary: "Finisz rozstrzygnął się na ostatnich metrach." },
  { id: "a22", sourceId: "sportpl", topic: "sport", minutesAgo: 700, image: img("1461896836934-ffe607ba8211"), title: "Maraton w stolicy z rekordem frekwencji. 15 tysięcy biegaczy na trasie", summary: "Zwycięzca pobił rekord trasy." },
  { id: "a23", sourceId: "antyweb", topic: "tech", minutesAgo: 820, image: img("1519389950473-47ba0277781c"), title: "Polskie startupy pozyskały rekordowe finansowanie w tym kwartale", summary: "Najwięcej pieniędzy trafiło do firm AI." },
  { id: "a24", sourceId: "ppe", topic: "gaming", minutesAgo: 900, image: img("1511512578047-dfb367046420"), title: "Promocja tygodnia: kultowe gry indie nawet 80% taniej", summary: "Wybraliśmy dziesięć tytułów wartych uwagi." },
  { id: "a25", sourceId: "verge", topic: "tech", minutesAgo: 1000, image: img("1519389950473-47ba0277781c"), title: "Media społecznościowe testują chronologiczny feed jako domyślny", summary: "Użytkownicy od dawna o to prosili." },
];
