# Pioogle Discover

Zbuduj mobilną makietę (PWA, React + TypeScript + Tailwind + shadcn/ui) aplikacji newsowej „Pioogle Discover” – lepszej wersji feedu Google Discover. Język interfejsu: polski. Viewport priorytetowo 390×844, dark mode domyślnie.

STYL
- Estetyka „aesthetic”: duże zaokrąglenia (24–28px), miękkie cienie, szkło (backdrop-blur), dużo oddechu.
- Wordmark „Pioogle” wielokolorowy (własna paleta: indygo #5B5BF0, koral #FF6B6B, mięta #2DD4A8, słońce #FFC247), obok mniejszy „Discover”.
- Typografia: Inter / Plus Jakarta Sans; nagłówki kart 18–20px, semibold.
- Płynne animacje: sprężyste wejście kart, parallax miniatur.

EKRANY
1. Feed (/): pionowa lista kart: obraz 16:9, tytuł, źródło + favicon, „2 godz. temu”, chip tematu. Pod tytułem chipy `reasons` („Świeże”, „Lubisz: gaming”, „Opisuje 3 źródeł”). Pod kartą „Opisuje też: Źródło B, Źródło C”. Menu ⋯: „Mniej takich”, „Ukryj źródło”, „Wycisz słowo”, „Dlaczego widzę ten wpis?” (bottom sheet z reasons). Pasek tematów u góry (przewijany poziomo), pull-to-refresh.
2. Overlay-demo (/overlay): symulacja ekranu głównego Androida (launcher Lawnchair) z tapetą i ikonami; przeciągnięcie w prawo od lewej krawędzi wysuwa feed (gest śledzi palec, progres 0..1), puszczenie powyżej 0.4 domyka otwarcie, poniżej cofa. Pokazuje docelowe zachowanie „przesuń w prawo na skraju”.
3. Widżet-podgląd (/widget): galeria widżetów 2×2, 4×2, 4×4 (Material You, dynamiczne kolory z wybranej tapety, szklany, estetyczny wygląd).
4. Źródła (/sources): lista źródeł z przełącznikiem, suwakiem wagi, dodawanie własnego RSS, import OPML.
5. Ustawienia (/settings): wyciszone słowa, motyw, „Profil zostaje na tym urządzeniu” z przyciskiem „Wyczyść profil”.
6. Onboarding: wybór min. 3 tematów (ustawia startowy topicAffinity), bez konta.

WARSTWA DANYCH (ważne)
Całą logikę wydziel za interfejsem, żeby później podmienić na prawdziwy pakiet @pioogle/core:

// src/lib/feedService.ts
export interface FeedService {
  getFeed(opts?: { limit?: number }): Promise<FeedItem[]>;
  record(event: FeedEvent): Promise<void>;
  getProfile(): Promise<UserProfile>;
  setSourceHidden(sourceId: string, hidden: boolean): Promise<void>;
  addMutedKeyword(k: string): Promise<void>;
}

Zrób mockFeedService z ok. 25 realistycznymi polskimi artykułami (tech, gaming, nauka, świat, sport), z częścią duplikatów tematów z różnych źródeł (żeby pokazać alsoCoveredBy). Zdjęcia: Unsplash. Stan profilu trzymaj w localStorage. Nie wołaj zewnętrznych API.

TYPY – umieść w src/lib/types.ts dokładnie tak:

export type Topic = "tech" | "world" | "poland" | "business" | "science" | "sport" | "culture" | "gaming" | "health" | "other";
export interface Source { id: string; name: string; feedUrl: string; defaultTopic: Topic; weight: number; lang: "pl" | "en"; }
export interface Article { id: string; sourceId: string; title: string; url: string; summary: string; imageUrl?: string; publishedAt: number; topic: Topic; }
export interface UserProfile { topicAffinity: Partial<Record<Topic, number>>; sourceBias: Record<string, number>; hiddenSources: string[]; mutedKeywords: string[]; updatedAt: number; }
export type EventType = "view" | "click" | "dwell" | "like" | "hide" | "mute_source";
export interface FeedEvent { type: EventType; article: Pick<Article, "topic" | "sourceId">; seconds?: number; at: number; }
export interface FeedItem { article: Article; score: number; reasons: string[]; alsoCoveredBy: string[]; }

CZEGO NIE ROBIĆ
- Bez logowania, bez backendu, bez Supabase na tym etapie.
- Nie kopiuj dokładnie logotypu ani kolorów Google.

This project was built with [Lovable](https://lovable.dev).

## Build with Lovable

Continue developing this project in the [Lovable editor](https://lovable.dev/projects/747523cc-17a7-4d78-812a-696341156e72).

- **Ship faster**: describe what you want to build and Lovable handles the code.
- **Stay in sync**: every change made in Lovable is committed straight to this repository.
- **Full ownership**: this code is yours. Push to `main` on GitHub and your changes sync back into Lovable, ready for your next prompt.

## Development

Prefer working locally? You need Node.js and npm — [install with nvm](https://github.com/nvm-sh/nvm#installing-and-updating).

```sh
git clone <this-repository-url>
cd <repository-name>
npm i
npm run dev
```
