// Minimalne typy dla `node:sqlite` (runtime: Node 24, testy odpalane na Node 24).
// Repo ma przypięte @types/node 18 (zależność przechodnia), które nie zna
// `node:sqlite` — bez tego pliku `tsc --noEmit` zgłasza TS2307.
// Usunąć, gdy repo przejdzie na @types/node >= 22.
declare module "node:sqlite" {
  export interface StatementSync {
    all(...params: unknown[]): Record<string, unknown>[];
    get(...params: unknown[]): Record<string, unknown> | undefined;
    run(...params: unknown[]): { changes: number; lastInsertRowid: number | bigint };
  }

  export class DatabaseSync {
    constructor(path: string);
    exec(sql: string): void;
    prepare(sql: string): StatementSync;
    close(): void;
  }
}
