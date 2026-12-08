# Prompt do Lovable – makiety Pioogle Discover

Wklej całość jako pierwszą wiadomość w nowym projekcie Lovable (lub przekaż przez MCP Lovable).

---

Zbuduj mobilną makietę (PWA, React + TypeScript + Tailwind + shadcn/ui) aplikacji newsowej **„Pioogle Discover”** –
lepszej wersji feedu Google Discover. Język interfejsu: polski. Viewport priorytetowo 390×844, dark mode domyślnie.

## Styl
- Estetyka „aesthetic”: duże zaokrąglenia (24–28px), miękkie cienie, szkło (backdrop-blur), dużo oddechu.
- Wordmark „Pioogle” wielokolorowy (własna paleta: indygo #5B5BF0, koral #FF6B6B, mięta #2DD4A8, słońce #FFC247), obok mniejszy „Discover”.
- Typografia: Inter / Plus Jakarta Sans; nagłówki kart 18–20px, semibold.
- Płynne animacje: sprężyste wejście kart, parallax miniatur.

## Ekrany
1. **Feed** (`/`): pionowa lista kart: obraz 16:9, tytuł, źródło + favicon, „2 godz. temu”, chip tematu.
   - Pod tytułem chipy `reasons` („Świeże”, „Lubisz: gaming”, „Opisuje 3 źródeł”).
   - Pod kartą „Opisuje też: Źródło B, Źródło C”.
   - Menu ⋯: „Mniej takich”, „Ukryj źródło”, „Wycisz słowo”, „Dlaczego widzę ten wpis?” (bottom sheet z `reasons`).
   - Pasek tematów na górze (przewijany poziomo), pull-to-refresh.
2. **Overlay-demo** (`/overlay`): symulacja ekranu głównego Androida z tapetą i ikonami; przeciągnięcie w prawo od lewej krawędzi
   wysuwa feed (gest śledzi palec, 0..1 progres), puszczenie > 0.4 domyka otwarcie. To pokazuje docelowe zachowanie w Lawnchair.
3. **Widżet-podgląd** (`/widget`): galeria widżetów 2×2, 4×2, 4×4 (Material You, dynamiczne kolory z wybranej tapety).
4. **Źródła** (`/sources`): lista źródeł z przełącznikiem, suwakiem wagi, dodawanie własnego RSS, import OPML.
5. **Ustawienia** (`/settings`): wyciszone słowa, motyw, „Profil zostaje na tym urządzeniu” z przyciskiem „Wyczyść profil”.
6. **Onboarding**: wybór 3+ tematów (ustawia startowy `topicAffinity`), bez konta.

## Warstwa danych (ważne)
Całą logikę wydziel za interfejsem, żeby ją podmienić na prawdziwy `@pioogle/core`:

```ts
// src/lib/feedService.ts
export interface FeedService {
  getFeed(opts?: { limit?: number }): Promise<FeedItem[]>;
  record(event: FeedEvent): Promise<void>;
  getProfile(): Promise<UserProfile>;
  setSourceHidden(sourceId: string, hidden: boolean): Promise<void>;
  addMutedKeyword(k: string): Promise<void>;
}
```
Typy `Article`, `Source`, `Topic`, `UserProfile`, `FeedEvent`, `FeedItem` skopiuj 1:1 z `core/src/types.ts`
(dołączone poniżej). Zrób `mockFeedService` z ~25 realistycznymi polskimi artykułami (tech, gaming, nauka, świat, sport),
częścią duplikatów tematów z różnych źródeł (żeby pokazać `alsoCoveredBy`). Zdjęcia: Unsplash.
Nie wołaj żadnych zewnętrznych API w makiecie.

## Czego NIE robić
- Bez logowania, bez backendu, bez Supabase na tym etapie.
- Nie kopiuj dokładnie logotypu ani kolorów Google.

## Typy do wklejenia
Wklej zawartość `core/src/types.ts` w `src/lib/types.ts`.
