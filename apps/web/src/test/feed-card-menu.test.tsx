import { describe, expect, it, vi } from "vitest";

import { FeedCard } from "@/components/pioogle/FeedCard";
import type { FeedItem, Source } from "@/lib/types";
import { click, getByRole, renderUi, textOf, waitFor } from "./test-utils";

/**
 * Osobny plik celowo: menu Radix (portal + focus management) zostawia stan,
 * który w tym samym workerze wieszał późniejsze testy renderujące RouterProvider.
 * Vitest uruchamia każdy plik testów w osobnym workerze, więc izolacja tu działa.
 */
describe("FeedCard options menu", () => {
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

  it("the options menu fires 'less' for 'Mniej takich'", async () => {
    const onAction = vi.fn();
    const { container, cleanup } = await renderUi(
      <FeedCard item={item} source={source} index={0} onAction={onAction} />,
    );
    try {
      const trigger = getByRole(container, "button", "Więcej opcji");
      trigger.dispatchEvent(new MouseEvent("pointerdown", { bubbles: true, cancelable: true }));
      click(trigger);
      await waitFor(() => {
        expect(textOf(document.body, "Mniej takich")).toBeTruthy();
      });
      const less = textOf(document.body, "Mniej takich")!;
      less.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true }));
      await waitFor(() => {
        expect(onAction).toHaveBeenCalledWith("less");
      });
    } finally {
      cleanup();
    }
  });

  it("the options menu fires 'why' for 'Dlaczego widzę ten wpis?'", async () => {
    const onAction = vi.fn();
    const { container, cleanup } = await renderUi(
      <FeedCard item={item} source={source} index={0} onAction={onAction} />,
    );
    try {
      const trigger = getByRole(container, "button", "Więcej opcji");
      trigger.dispatchEvent(new MouseEvent("pointerdown", { bubbles: true, cancelable: true }));
      click(trigger);
      await waitFor(() => {
        expect(textOf(document.body, "Dlaczego widzę ten wpis?")).toBeTruthy();
      });
      const why = textOf(document.body, "Dlaczego widzę ten wpis?")!;
      why.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true }));
      await waitFor(() => {
        expect(onAction).toHaveBeenCalledWith("why");
      });
    } finally {
      cleanup();
    }
  });
});
