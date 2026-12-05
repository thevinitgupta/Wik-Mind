import { expect, test, type Page, type Route } from "@playwright/test";
import AxeBuilder from "@axe-core/playwright";

const headers = {
  "Access-Control-Allow-Origin": "http://127.0.0.1:3000",
  "Access-Control-Allow-Credentials": "true",
};
async function json(route: Route, body: unknown, status = 200) {
  await route.fulfill({ status, contentType: "application/json", headers, body: JSON.stringify(body) });
}

const source = {
  id: "source-1", workspaceId: "ws-1", name: "Roadmap", type: "FILE",
  latestVersion: { id: "version-1", versionNumber: 1, name: "roadmap.md", status: "PROCESSING", createdAt: "2026-01-01T00:00:00Z", mimeType: "text/markdown", size: 128, stage: "CHUNKING", attempt: 1, maxAttempts: 3 },
  createdAt: "2026-01-01T00:00:00Z",
};
const chunks = {
  content: [{ id: "chunk-1", index: 0, type: "MARKDOWN", sectionPath: ["Search"], pageStart: 1, pageEnd: 1, tokenCount: 20, text: "Hybrid search combines keyword and semantic ranking.", summary: "Hybrid search overview.", keywords: ["hybrid", "search"], questions: ["How is search ranked?"], enrichmentStatus: "ENRICHED" }],
  page: 0, size: 20, totalElements: 1, totalPages: 1,
};

async function mockApi(page: Page) {
  let uploaded = false;
  let sourcePolls = 0;
  await page.route("http://localhost:8080/api/**", async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    if (request.method() === "OPTIONS") return route.fulfill({ status: 204, headers });
    if (url.pathname === "/api/user") return json(route, { id: "user", displayName: "Test User", avatarUrl: "" });
    if (url.pathname === "/api/workspaces/ws-1") return json(route, { id: "ws-1", name: "Research" });
    if (url.pathname === "/api/workspaces/ws-1/insights") return json(route, { sources: 1, readySources: 1, concepts: 4, entities: 6, claims: 3, relationships: 2, chunks: 1 });
    if (url.pathname === "/api/workspaces/ws-1/sources" && request.method() === "POST") { uploaded = true; return json(route, source, 201); }
    if (url.pathname === "/api/workspaces/ws-1/sources" && request.method() === "GET") {
      if (!uploaded) return json(route, { content: [], page: 0, size: 5, totalElements: 0, totalPages: 0 });
      sourcePolls += 1;
      const status = sourcePolls > 1 ? "READY" : "PROCESSING";
      return json(route, { content: [{ ...source, latestVersion: { ...source.latestVersion, status, stage: status === "READY" ? "INDEXING" : "CHUNKING" } }], page: 0, size: 5, totalElements: 1, totalPages: 1 });
    }
    if (url.pathname.endsWith("/processing")) return json(route, {
      version: { id: "version-1", number: 1, status: "READY" },
      job: { status: "COMPLETED", stage: "INDEXING", attempt: 1, maxAttempts: 3, startedAt: "2026-01-01T00:00:00Z", completedAt: "2026-01-01T00:01:00Z", failedAt: null, nextAttemptAt: null, errorCode: null, errorMessage: null },
      stages: ["EXTRACTION", "CHUNKING", "EMBEDDING", "KNOWLEDGE_GRAPH", "INDEXING"].map((stage) => ({ stage, state: "DONE" })),
      counts: { chunks: 1, enrichedChunks: 1, embeddedChunks: 1, entities: 6, concepts: 4, claims: 3, relationships: 2 },
      document: { title: "Roadmap", pageCount: 1, charCount: 58, parser: "markdown" },
    });
    if (url.pathname.endsWith("/chunks")) return json(route, chunks);
    if (url.pathname.endsWith("/knowledge")) return json(route, { entities: [], concepts: [], claims: [], relationships: [], truncated: false });
    if (url.pathname.endsWith("/search")) return json(route, {
      results: [{ chunkId: "chunk-1", sourceId: "source-1", sourceName: "Roadmap", versionId: "version-1", versionNumber: 1, chunkIndex: 0, sectionPath: ["Search"], pageStart: 1, pageEnd: 1, summary: "Hybrid search overview.", snippet: [{ text: "Hybrid search", match: true }, { text: " combines keyword and semantic ranking.", match: false }], score: 1, ftsRank: 1, vectorRank: 1, matchedBy: "HYBRID" }],
      mode: "hybrid", degraded: false, tookMs: 12,
    });
    return json(route, {}, 404);
  });
}

test("upload, poll, inspect, search, and land on cited chunk", async ({ page }) => {
  await mockApi(page);
  await page.goto("/dashboard/workspaces/ws-1");
  await page.getByRole("button", { name: "Add Source" }).click();
  await page.locator('input[type="file"]').setInputFiles({ name: "roadmap.md", mimeType: "text/markdown", buffer: Buffer.from("# Roadmap") });
  await page.getByRole("button", { name: "Upload Source" }).click();
  await expect(page.getByText("PROCESSING")).toBeVisible();
  await expect(page.getByText("READY")).toBeVisible({ timeout: 8_000 });
  await page.getByRole("link", { name: "Roadmap" }).click();
  await expect(page.getByRole("heading", { name: "Roadmap", exact: true })).toBeVisible();
  await expect(page.locator("#chunk-chunk-1")).toBeVisible();
  const workspaceA11y = await new AxeBuilder({ page }).analyze();
  expect(workspaceA11y.violations.filter((item) => item.impact === "critical" || item.impact === "serious")).toEqual([]);
  await page.getByLabel("Search workspace").fill("hybrid search");
  await page.getByLabel("Search workspace").press("Enter");
  await expect(page.getByRole("heading", { name: "Hybrid search overview." })).toBeVisible();
  const searchA11y = await new AxeBuilder({ page }).analyze();
  expect(searchA11y.violations.filter((item) => item.impact === "critical" || item.impact === "serious")).toEqual([]);
  await page.getByRole("link", { name: /Roadmap · v1/ }).click();
  await expect(page.locator("#chunk-chunk-1")).toHaveClass(/ring-2/);
});
