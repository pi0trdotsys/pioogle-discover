import { QueryClient } from "@tanstack/react-query";
import { createMemoryHistory, createRouter, RouterProvider } from "@tanstack/react-router";
import { afterEach, beforeEach, describe, expect, it } from "vitest";

import { routeTree } from "@/routeTree.gen";
import { getLang, setLang } from "@/lib/i18n";
import { changeInput, click, getByRole, getByText, renderUi, submitForm, textOf, waitFor } from "./test-utils";

async function renderSettings() {
  const router = createRouter({
    routeTree,
    history: createMemoryHistory({ initialEntries: ["/settings"] }),
    context: { queryClient: new QueryClient() },
  });
  await router.load();
  return renderUi(<RouterProvider router={router} />);
}

beforeEach(() => {
  localStorage.clear();
  setLang("pl");
  document.documentElement.classList.remove("dark");
});

afterEach(() => {
  setLang("pl");
  localStorage.clear();
  document.documentElement.classList.remove("dark");
});

describe("Settings page", () => {
  it("shows the empty muted-words state, then adds a word from the form", async () => {
    const { container, cleanup } = await renderSettings();
    try {
      await waitFor(() => {
        expect(getByText(container, "Brak wyciszonych słów.")).toBeTruthy();
      });
      const input = container.querySelector('input[placeholder="np. plotki"]') as HTMLInputElement;
      changeInput(input, "plotki");
      submitForm(input.closest("form")!);
      await waitFor(() => {
        expect(getByText(container, "plotki")).toBeTruthy();
      });
      const profile = JSON.parse(localStorage.getItem("pioogle.profile.v1") ?? "{}") as {
        mutedKeywords?: string[];
      };
      expect(profile.mutedKeywords).toContain("plotki");
    } finally {
      cleanup();
    }
  });

  it("ignores an empty word in the form", async () => {
    const { container, cleanup } = await renderSettings();
    try {
      await waitFor(() => {
        expect(getByText(container, "Brak wyciszonych słów.")).toBeTruthy();
      });
      const input = container.querySelector('input[placeholder="np. plotki"]') as HTMLInputElement;
      submitForm(input.closest("form")!);
      await waitFor(() => {
        expect(getByText(container, "Brak wyciszonych słów.")).toBeTruthy();
      });
    } finally {
      cleanup();
    }
  });

  it("switching the language to English remounts the page in English", async () => {
    const { container, cleanup } = await renderSettings();
    try {
      await waitFor(() => {
        expect(getByText(container, "Wyciszone słowa")).toBeTruthy();
      });
      click(getByRole(container, "radio", "English"));
      expect(getLang()).toBe("en");
      await waitFor(() => {
        expect(getByText(container, "Muted words")).toBeTruthy();
        expect(textOf(container, "Wyciszone słowa")).toBeNull();
      });
    } finally {
      cleanup();
    }
  });

  it("the theme radio toggles the dark class on the document", async () => {
    const { container, cleanup } = await renderSettings();
    try {
      await waitFor(() => {
        expect(getByText(container, "Motyw")).toBeTruthy();
      });
      click(getByRole(container, "radio", "Ciemny"));
      expect(document.documentElement.classList.contains("dark")).toBe(true);
      expect(localStorage.getItem("pioogle.theme")).toBe("dark");
      click(getByRole(container, "radio", "Jasny"));
      expect(document.documentElement.classList.contains("dark")).toBe(false);
      expect(localStorage.getItem("pioogle.theme")).toBe("light");
    } finally {
      cleanup();
    }
  });
});
