import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { detectLang, getLang, setLang, subscribeLang, t } from "../lib/i18n";
import { relativeTimePl, sourcesPl } from "../lib/topics";

const NOW = Date.UTC(2026, 11, 9, 12, 0, 0);

beforeEach(() => {
  localStorage.clear();
  window.history.pushState({}, "", "/");
});

afterEach(() => {
  setLang("pl");
  localStorage.clear();
  window.history.pushState({}, "", "/");
});

describe("i18n: t() and language switching", () => {
  it("in Polish the key itself is the text", () => {
    expect(getLang()).toBe("pl");
    expect(t("Ustawienia")).toBe("Ustawienia");
    expect(t("Brak wpisów w tym temacie.")).toBe("Brak wpisów w tym temacie.");
  });

  it("in English known keys translate, unknown keys fall back to Polish", () => {
    setLang("en");
    expect(t("Ustawienia")).toBe("Settings");
    expect(t("Wyciszone słowa")).toBe("Muted words");
    expect(t("Nieistniejący klucz")).toBe("Nieistniejący klucz");
  });

  it("t() substitutes {vars} and keeps unknown placeholders", () => {
    setLang("en");
    expect(t("Wybierz jeszcze {n}", { n: 2 })).toBe("Pick 2 more");
    expect(t("Wyciszono: {w}", { w: "plotki" })).toBe("Muted: plotki");
    expect(t("Wybierz jeszcze {n}")).toBe("Pick {n} more");
  });

  it("setLang notifies subscribers and unsubscribing stops it", () => {
    const fn = vi.fn();
    const unsub = subscribeLang(fn);
    setLang("en");
    expect(fn).toHaveBeenCalledTimes(1);
    unsub();
    setLang("pl");
    expect(fn).toHaveBeenCalledTimes(1);
  });

  it("setLang persists the choice in localStorage", () => {
    setLang("en");
    expect(localStorage.getItem("pioogle.lang")).toBe("en");
  });
});

describe("i18n: detectLang (?lang= > localStorage > Polish)", () => {
  it("?lang=en in the URL wins and is persisted", () => {
    window.history.pushState({}, "", "/?lang=en");
    expect(detectLang()).toBe("en");
    expect(localStorage.getItem("pioogle.lang")).toBe("en");
  });

  it("?lang=pl in the URL wins over a stored English choice", () => {
    localStorage.setItem("pioogle.lang", "en");
    window.history.pushState({}, "", "/?lang=pl");
    expect(detectLang()).toBe("pl");
  });

  it("an unknown ?lang= falls back to the stored language", () => {
    localStorage.setItem("pioogle.lang", "en");
    window.history.pushState({}, "", "/?lang=de");
    expect(detectLang()).toBe("en");
  });

  it("without URL or storage the language is Polish", () => {
    expect(detectLang()).toBe("pl");
  });

  it("a stored language is used when the URL has none", () => {
    localStorage.setItem("pioogle.lang", "en");
    expect(detectLang()).toBe("en");
  });
});

describe("topics: relativeTimePl and sourcesPl", () => {
  it("relativeTimePl uses minutes, hours and days in Polish", () => {
    expect(relativeTimePl(NOW - 5 * 60000, NOW)).toBe("5 min temu");
    expect(relativeTimePl(NOW - 90 * 60000, NOW)).toBe("2 godz. temu");
    expect(relativeTimePl(NOW - 24 * 3600000, NOW)).toBe("wczoraj");
    expect(relativeTimePl(NOW - 3 * 24 * 3600000, NOW)).toBe("3 dni temu");
  });

  it("relativeTimePl switches to English with the language", () => {
    setLang("en");
    expect(relativeTimePl(NOW - 5 * 60000, NOW)).toBe("5 min ago");
    expect(relativeTimePl(NOW - 24 * 3600000, NOW)).toBe("yesterday");
    expect(relativeTimePl(NOW - 3 * 24 * 3600000, NOW)).toBe("3 days ago");
  });

  it("sourcesPl declines 'źródło' in Polish and 'source' in English", () => {
    expect(sourcesPl(1)).toBe("źródło");
    expect(sourcesPl(2)).toBe("źródła");
    expect(sourcesPl(5)).toBe("źródeł");
    expect(sourcesPl(12)).toBe("źródeł");
    expect(sourcesPl(22)).toBe("źródła");
    expect(sourcesPl(25)).toBe("źródeł");
    setLang("en");
    expect(sourcesPl(1)).toBe("source");
    expect(sourcesPl(2)).toBe("sources");
  });
});
