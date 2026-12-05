// @vitest-environment node

import { http, HttpResponse } from "msw";
import { server } from "@/test/server";
import { fetchSourceChunks, fetchWorkspaceInsights } from "./ingestion.service";
import { expect, test } from "vitest";

test("fetches chunks and insights through the backend contract", async () => {
  server.use(
    http.options("*", () => new HttpResponse(null, { status: 204, headers: { "Access-Control-Allow-Origin": "*" } })),
    http.get("http://localhost:8080/api/workspaces/ws/sources/src/chunks", ({ request }) => {
      expect(new URL(request.url).searchParams.get("page")).toBe("2");
      return HttpResponse.json({ content: [], page: 2, size: 20, totalElements: 0, totalPages: 0 });
    }),
    http.get("http://localhost:8080/api/workspaces/ws/insights", () =>
      HttpResponse.json({ sources: 1, readySources: 1, concepts: 2, entities: 3, claims: 4, relationships: 5, chunks: 6 })),
  );
  expect((await fetchSourceChunks("ws", "src", 2, 20)).page).toBe(2);
  expect((await fetchWorkspaceInsights("ws")).chunks).toBe(6);
});
