import { QueryClient } from "@tanstack/react-query";
import { createMemoryHistory, createRouter, RouterProvider } from "@tanstack/react-router";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { routeTree } from "@/routeTree.gen";
import { FeedCard } from "@/components/pioogle/FeedCard";
import { Onboarding } from "@/components/pioogle/Onboarding";
import { setLang } from "@/lib/i18n";
import type { FeedItem, Source } from "@/lib/types";
import { click, getByRole, getByText, renderUi, textOf, waitFor } from "./test-utils";

const PROFILE_KEY = "pioogle.profile.v1";
const ALL_SOURCE_IDS = [
  "spidersweb", "antyweb", "benchmark", "gryonline", "ppe", "eurogamer",
  "pulsnauki", "crazynauka", "wiadomosci24", "kurier", "sportpl", "przeglad", "verge",
];

function onboardedProfile(hidden: string[] = []) {
  return {
    topicAffinity: { tech: 0.9, gaming: 0.9, science: 0.9 },
    sourceBias: {},
    hiddenSources: hidden,
    mutedKeywords: [],
    updatedAt: Date.now(),
  };
}

async function renderAt(path: string) {
  const router = createRouter({
    routeTree,
    history: createMemoryHistory({ initialEntries: [path] }),
    context: { queryClient: new QueryClient() },
  });
  await router.load();
  return renderUi(<RouterProvider router={router} />);
}

beforeEach(() => {
  localStorage.clear();
  setLang("pl");
});

afterEach(() => {
  setLang("pl");
  localStorage.clear();
});

describe("Onboarding flow", () => {
  it("requires 3 topics, then calls onDone with the picked ones", async () => {
    const onDone = vi.fn();
    const { container, cleanup } = await renderUi(<Onboarding onDone={onDone} />);
    try {
      const button = getByRole(container, "button", /Wybierz jeszcze 3/);
      expect((button as HTMLButtonElement).disabled).toBe(true);

      click(getByRole(container, "button", "Technologia"));
      click(getByRole(container, "button", "Nauka"));
      expect(getByRole(container, "button", /Wybierz jeszcze 1/)).toBeTruthy();

      click(getByRole(container, "button", "Gaming"));
      const go = getByRole(container, "button", "Zaczynamy");
      expect((go as HTMLButtonElement).disabled).toBe(false);
      click(go);
      expect(onDone).toHaveBeenCalledWith(["tech", "science", "gaming"]);
    } finally {
      cleanup();
    }
  });

  it("unpicking a topic disables the button again", async () => {
    const { container, cleanup } = await renderUi(<Onboarding onDone={vi.fn()} />);
    try {
      const tech = getByRole(container, "button", "Technologia");
      click(tech);
      click(getByRole(container, "button", "Nauka"));
      click(getByRole(container, "button", "Gaming"));
      expect(getByRole(container, "button", "Zaczynamy")).toBeTruthy();
      click(tech);
      expect(getByRole(container, "button", /Wybierz jeszcze 1/)).toBeTruthy();
    } finally {
      cleanup();
    }
  });
});

describe("FeedCard", () => {
  const item: FeedItem = {
    article: {
      id: "a1",
      sourceId: "spidersweb",
      title: "Nowy model AI rozumie polski lepiej niż kiedykolwiek",
      url: "https://pioogle.example/a/a1",
      summary: "Test",
      imageUrl: "https://images.example/a1.jpg",
      publishedAt: Date.now() - 35 * 60000,
      topic: "tech",
    },
    score: 0.9,
    reasons: ["Świeże"],
    alsoCoveredBy: ["Antyweb", "The Verge"],
  };
  const source: Source = {
    id: "spidersweb", name: "Spider's Web",
    feedUrl: "https://spidersweb.pl/feed", defaultTopic: "tech", weight: 1, lang: "pl",
  };

  it("renders title, topic, source, reasons and also-covered-by", async () => {
    const { container, cleanup } = await renderUi(
      <FeedCard item={item} source={source} index={0} onAction={vi.fn()} />,
    );
    try {
      expect(getByText(container, "Nowy model AI rozumie polski lepiej niż kiedykolwiek")).toBeTruthy();
      expect(getByText(container, "Technologia")).toBeTruthy();
      expect(getByText(container, "Spider's Web")).toBeTruthy();
      expect(getByText(container, "Świeże")).toBeTruthy();
      expect(getByText(container, /Opisuje też:/)).toBeTruthy();
      expect(getByText(container, /Antyweb, The Verge/)).toBeTruthy();
    } finally {
      cleanup();
    }
  });

  it("like fires once, title click opens the article", async () => {
    const onAction = vi.fn();
    const { container, cleanup } = await renderUi(
      <FeedCard item={item} source={source} index={0} onAction={onAction} />,
    );
    try {
      const like = getByRole(container, "button", "Lubię to");
      click(like);
      click(like);
      expect(onAction).toHaveBeenCalledTimes(1);
      expect(onAction).toHaveBeenCalledWith("like");
      click(getByRole(container, "button", "Nowy model AI rozumie polski lepiej niż kiedykolwiek"));
      expect(onAction).toHaveBeenCalledWith("open");
    } finally {
      cleanup();
    }
  });

});

describe("Index page (feed)", () => {
  it("shows onboarding when the profile is empty", async () => {
    const { container, cleanup } = await renderAt("/");
    try {
      await waitFor(() => {
        expect(getByText(container, "Co cię ciekawi?")).toBeTruthy();
      });
    } finally {
      cleanup();
    }
  });

  it("topic tabs filter the feed, 'Dla Ciebie' shows everything again", async () => {
    localStorage.setItem(PROFILE_KEY, JSON.stringify(onboardedProfile()));
    const { container, cleanup } = await renderAt("/");
    try {
      await waitFor(() => {
        expect(getByText(container, /Nowy model AI rozumie polski/)).toBeTruthy();
      });
      click(getByRole(container, "tab", "Gaming"));
      await waitFor(() => {
        expect(textOf(container, /Nowy model AI rozumie polski/)).toBeNull();
        expect(getByText(container, /Nowy zwiastun długo wyczekiwanej gry/)).toBeTruthy();
      });
      click(getByRole(container, "tab", "Dla Ciebie"));
      await waitFor(() => {
        expect(getByText(container, /Nowy model AI rozumie polski/)).toBeTruthy();
      });
    } finally {
      cleanup();
    }
  });

  it("shows the empty state when every source is hidden", async () => {
    localStorage.setItem(PROFILE_KEY, JSON.stringify(onboardedProfile(ALL_SOURCE_IDS)));
    const { container, cleanup } = await renderAt("/");
    try {
      await waitFor(() => {
        expect(getByText(container, "Brak wpisów w tym temacie.")).toBeTruthy();
      });
    } finally {
      cleanup();
    }
  });
});
