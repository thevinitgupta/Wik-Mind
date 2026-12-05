import { render, screen } from "@testing-library/react";
import { expect, test } from "vitest";
import { formatCitation, SearchSnippet } from "./WorkspaceSearch";
import type { SearchResult } from "@/types/search";

const result: SearchResult = {
  chunkId: "chunk", sourceId: "source", sourceName: "Guide", versionId: "version", versionNumber: 2,
  chunkIndex: 1, sectionPath: ["Auth", "Tokens"], pageStart: 4, pageEnd: 4,
  summary: "Authentication", snippet: [{ text: "Use ", match: false }, { text: "<script>alert(1)</script>", match: true }],
  score: 1, ftsRank: 1, vectorRank: null, matchedBy: "fts",
};

test("formats a complete citation", () => {
  expect(formatCitation(result)).toBe("Guide · v2 · p.4 · § Auth › Tokens");
});

test("renders highlighted fragments as text, never raw HTML", () => {
  const { container } = render(<SearchSnippet result={result} />);
  expect(screen.getByText("<script>alert(1)</script>").tagName).toBe("MARK");
  expect(container.querySelector("script")).toBeNull();
});
