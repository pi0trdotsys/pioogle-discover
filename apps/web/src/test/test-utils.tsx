/**
 * Minimalny helper renderowania bez @testing-library/react.
 * Repo ma w devDependencies @testing-library/react, ale brakuje jego peera
 * @testing-library/dom, więc renderowanie odbywa się przez react-dom/client
 * (zwykła zależność) i natywne zdarzenia DOM.
 */
import { act, type ReactElement } from "react";
import { createRoot } from "react-dom/client";

(globalThis as unknown as { IS_REACT_ACT_ENVIRONMENT: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

export interface Rendered {
  container: HTMLDivElement;
  cleanup: () => void;
}

export async function renderUi(ui: ReactElement): Promise<Rendered> {
  const container = document.createElement("div");
  document.body.appendChild(container);
  const root = createRoot(container);
  await act(async () => {
    root.render(ui);
  });
  return {
    container,
    cleanup: () => {
      act(() => {
        root.unmount();
      });
      container.remove();
    },
  };
}

/** Kliknięcie jak od użytkownika: React słucha zdarzeń na kontenerze roota. */
export function click(el: Element): void {
  act(() => {
    el.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true }));
  });
}

/** Zmiana wartości kontrolowanego inputa (native setter + zdarzenie input). */
export function changeInput(input: HTMLInputElement, value: string): void {
  const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value")!.set!;
  act(() => {
    setter.call(input, value);
    input.dispatchEvent(new Event("input", { bubbles: true }));
  });
}

/** Wysyłka formularza (submit bąbelkuje do onSubmit Reacta). */
export function submitForm(form: HTMLFormElement): void {
  act(() => {
    form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
  });
}

export function textOf(container: Element, text: string | RegExp): Element | null {
  const all = Array.from(container.querySelectorAll("*"));
  return all.find((el) => {
    const own = Array.from(el.childNodes)
      .filter((n) => n.nodeType === Node.TEXT_NODE)
      .map((n) => n.textContent ?? "")
      .join("");
    return typeof text === "string" ? own.includes(text) : text.test(own);
  }) ?? null;
}

export function getByText(container: Element, text: string | RegExp): Element {
  const el = textOf(container, text);
  if (!el) throw new Error(`Nie znaleziono tekstu: ${String(text)}`);
  return el;
}

export function getByRole(container: Element, role: string, name?: string | RegExp): Element {
  // jsdom nie wylicza ról implicytnych (np. <button> nie ma atrybutu role),
  // więc do elementów z jawną rolą dokładamy odpowiedniki po tagu.
  const found = new Map<Element, true>();
  const add = (els: Iterable<Element>) => {
    for (const el of els) found.set(el, true);
  };
  add(container.querySelectorAll(`[role="${role}"]`));
  if (role === "button") add(container.querySelectorAll("button"));
  if (role === "link") add(container.querySelectorAll("a[href]"));
  if (role === "textbox") {
    add(container.querySelectorAll("input[type='text'], input:not([type]), textarea"));
  }
  const els = [...found.keys()];
  const match = els.find((el) => {
    if (name === undefined) return true;
    const label = el.getAttribute("aria-label") ?? el.textContent ?? "";
    return typeof name === "string" ? label.includes(name) : name.test(label);
  });
  if (!match) throw new Error(`Nie znaleziono roli ${role} ${String(name ?? "")}`);
  return match;
}

export async function waitFor(fn: () => void, timeout = 3000): Promise<void> {
  const start = Date.now();
  for (;;) {
    try {
      fn();
      return;
    } catch (e) {
      if (Date.now() - start > timeout) throw e;
      await act(async () => {
        await new Promise((r) => setTimeout(r, 25));
      });
    }
  }
}
