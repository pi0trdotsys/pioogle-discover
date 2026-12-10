import { handle } from "./api.ts";
import type { Env } from "./db.ts";
import { runIngest } from "./ingest.ts";

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    try {
      return await handle(request, env);
    } catch (e) {
      console.error("api_error", e instanceof Error ? e.message : String(e));
      return new Response(JSON.stringify({ error: "internal_error" }), {
        status: 500,
        headers: { "content-type": "application/json; charset=utf-8" },
      });
    }
  },

  async scheduled(_event: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    ctx.waitUntil(
      runIngest(env, Date.now()).then((r) =>
        console.log(`ingest checked=${r.checked} inserted=${r.inserted} not_modified=${r.notModified} reclassified=${r.reclassified} failed=${r.failed.length}`, JSON.stringify(r.failed)),
      ),
    );
  },
} satisfies ExportedHandler<Env>;
