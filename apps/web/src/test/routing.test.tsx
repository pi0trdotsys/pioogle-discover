import { QueryClient } from "@tanstack/react-query";
import { createMemoryHistory, createRouter, rootRouteId, RouterProvider } from "@tanstack/react-router";
import { describe, expect, it } from "vitest";

import { routeTree } from "@/routeTree.gen";
import { getByRole, getByText, renderUi, waitFor } from "./test-utils";

function makeRouter(initialEntries: string[]) {
  return createRouter({
    routeTree,
    history: createMemoryHistory({ initialEntries }),
    context: { queryClient: new QueryClient() },
  });
}

describe("App routing: matchRoutes", () => {
  it.each(["/", "/overlay", "/settings", "/sources", "/widget"])(
    "matches a page for %s instead of falling back to not found",
    (path) => {
      const router = makeRouter([path]);
      const matches = router.matchRoutes(path);
      expect(matches.length).toBeGreaterThan(0);
      expect(matches.at(-1)?.routeId).not.toBe(rootRouteId);
    },
  );

  it("an unknown path falls back to the root (not found) route", () => {
    const router = makeRouter(["/nie-ma-takiej-strony"]);
    const matches = router.matchRoutes("/nie-ma-takiej-strony");
    expect(matches.at(-1)?.routeId).toBe(rootRouteId);
  });
});

describe("App routing: not found page", () => {
  it("renders the 404 page with a way back home for an unknown path", async () => {
    const router = makeRouter(["/nie-ma-takiej-strony"]);
    await router.load();
    const { container, cleanup } = await renderUi(<RouterProvider router={router} />);
    try {
      await waitFor(() => {
        expect(getByText(container, "404")).toBeTruthy();
        expect(getByText(container, "Page not found")).toBeTruthy();
      });
      const home = getByRole(container, "link", "Go home");
      expect(home.getAttribute("href")).toBe("/");
    } finally {
      cleanup();
    }
  });
});
