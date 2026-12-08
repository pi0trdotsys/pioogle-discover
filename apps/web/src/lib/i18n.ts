/**
 * Minimalne i18n (PL/EN) dla makiety. Polski tekst jest kluczem, więc brak wpisu = pokaż po polsku.
 * Język: ?lang=en|pl w URL > localStorage > polski.
 * Zmiana języka przemontowuje drzewo (key w __root), więc t() może czytać zmienną modułową.
 */
export type Lang = "pl" | "en";

const KEY = "pioogle.lang";
let current: Lang = "pl";
const listeners = new Set<() => void>();

export const getLang = (): Lang => current;

export function subscribeLang(fn: () => void): () => void {
  listeners.add(fn);
  return () => {
    listeners.delete(fn);
  };
}

export function setLang(l: Lang, persist = true): void {
  if (persist) {
    try {
      localStorage.setItem(KEY, l);
    } catch {
      /* tryb prywatny */
    }
  }
  if (l === current) return;
  current = l;
  if (typeof document !== "undefined") document.documentElement.lang = l;
  listeners.forEach((f) => f());
}

/** Wykrywa język po stronie klienta (wołać z efektu, nie podczas SSR). */
export function detectLang(): Lang {
  try {
    const q = new URLSearchParams(window.location.search).get("lang");
    if (q === "en" || q === "pl") {
      localStorage.setItem(KEY, q);
      return q;
    }
    const s = localStorage.getItem(KEY);
    if (s === "en" || s === "pl") return s;
  } catch {
    /* ignore */
  }
  return "pl";
}

export function t(s: string, vars?: Record<string, string | number>): string {
  let out = current === "en" ? (EN[s] ?? s) : s;
  if (vars) out = out.replace(/\{(\w+)\}/g, (_, k: string) => String(vars[k] ?? `{${k}}`));
  return out;
}

export const EN: Record<string, string> = {
  // nawigacja
  Feed: "Feed",
  "Nakładka": "Overlay",
  "Widżety": "Widgets",
  "Źródła": "Sources",
  Ustawienia: "Settings",
  // onboarding
  "Co cię ciekawi?": "What interests you?",
  "Wybierz co najmniej 3 tematy. Bez konta — profil zostaje na tym urządzeniu.":
    "Pick at least 3 topics. No account — your profile stays on this device.",
  Zaczynamy: "Let's go",
  "Wybierz jeszcze {n}": "Pick {n} more",
  // feed
  "Dla Ciebie": "For you",
  Tematy: "Topics",
  "Odświeżono": "Refreshed",
  "Puść, aby odświeżyć": "Release to refresh",
  "Pociągnij, aby odświeżyć": "Pull to refresh",
  "Brak wpisów w tym temacie.": "No stories in this topic.",
  "Pokażemy mniej takich": "We'll show fewer like this",
  "Źródło ukryte": "Source hidden",
  "Wyciszono: {w}": "Muted: {w}",
  "Dlaczego widzę ten wpis?": "Why am I seeing this?",
  "Popularne w Twoich źródłach": "Popular in your sources",
  "Ranking liczymy na tym urządzeniu. Nic nie wysyłamy na serwer.":
    "Ranking is computed on this device. Nothing is sent to a server.",
  "wynik rankingu": "ranking score",
  "Wycisz słowo": "Mute a word",
  "Wpisy z tym słowem znikną z feedu. Zmienisz to w Ustawieniach.":
    "Stories with this word will disappear from your feed. You can change this in Settings.",
  "np. plotki": "e.g. gossip",
  Anuluj: "Cancel",
  Wycisz: "Mute",
  // karta
  "Opisuje też:": "Also covered by:",
  "Mniej takich": "Show less like this",
  "Ukryj źródło": "Hide source",
  "Lubię to": "Like",
  "Więcej opcji": "More options",
  // powody rankingu
  "Świeże": "Fresh",
  "Lubisz: {t}": "You like: {t}",
  "Opisuje {n} {s}": "Covered by {n} {s}",
  "Zaufane źródło": "Trusted source",
  // overlay
  "Przeciągnij od lewej krawędzi ekranu, jak w Lawnchair.": "Drag from the left edge of the screen, like in Lawnchair.",
  "wtorek, 8 grudnia": "Tuesday, December 8",
  Szukaj: "Search",
  Zamknij: "Close",
  progres: "progress",
  "Puszczenie powyżej {n} otwiera feed, poniżej cofa. Możesz też przeciągnąć nagłówek panelu w lewo.":
    "Releasing past {n} opens the feed, below that it snaps back. You can also drag the panel header to the left.",
  Telefon: "Phone",
  "Wiadomości": "Messages",
  Aparat: "Camera",
  "Przeglądarka": "Browser",
  Mapy: "Maps",
  Muzyka: "Music",
  Galeria: "Gallery",
  Poczta: "Mail",
  Kalendarz: "Calendar",
  // widżety
  "Android App Widget (Glance), kolory dynamiczne z tapety.": "Android App Widget (Glance), dynamic colours from the wallpaper.",
  Tapeta: "Wallpaper",
  Zmierzch: "Dusk",
  "Mięta": "Mint",
  Koral: "Coral",
  teraz: "now",
  "4×4 · karuzela": "4×4 · carousel",
  "Widżet działa w każdym launcherze, także tam, gdzie nie ma przesuwanego feedu.":
    "The widget works in every launcher, including those without a swipe-in feed.",
  // źródła
  "Wybierz, skąd czytasz i jak bardzo im ufasz.": "Choose where you read from and how much you trust them.",
  "Dodaj własny RSS": "Add your own RSS",
  "Nazwa (opcjonalnie)": "Name (optional)",
  Dodaj: "Add",
  Waga: "Weight",
  "Podaj poprawny adres http(s) kanału RSS": "Enter a valid http(s) RSS feed URL",
  "Dodano: {x}": "Added: {x}",
  "W pliku nie znaleziono żadnych kanałów": "No feeds found in the file",
  "Zaimportowano {n} źródeł": "Imported {n} sources",
  "Nie udało się odczytać pliku OPML": "Could not read the OPML file",
  "Włącz źródło {x}": "Enable source {x}",
  "Waga źródła {x}": "Source weight {x}",
  // ustawienia
  "Wyciszone słowa": "Muted words",
  "Wpisy zawierające te słowa nie pojawią się w feedzie.": "Stories containing these words won't appear in your feed.",
  "Brak wyciszonych słów.": "No muted words.",
  "Usuń {w}": "Remove {w}",
  Motyw: "Theme",
  Ciemny: "Dark",
  Jasny: "Light",
  "Język": "Language",
  "Profil zostaje na tym urządzeniu": "Your profile stays on this device",
  "Twoje zainteresowania liczymy lokalnie. Nie ma konta, śledzenia ani wysyłania historii na serwer.":
    "Your interests are computed locally. No account, no tracking, no history sent to a server.",
  "Wyczyść profil": "Clear profile",
  "Wyczyścić profil?": "Clear profile?",
  "Usuniemy zainteresowania, wyciszone słowa, własne źródła i wagi. Tej operacji nie można cofnąć.":
    "We'll remove your interests, muted words, custom sources and weights. This can't be undone.",
  "Wyczyść": "Clear",
  "Profil wyczyszczony": "Profile cleared",
};

/** Krótszy alias – w kodzie UI są zmienne lokalne o nazwie `t` (tematy). */
export const tr = t;
