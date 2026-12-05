export type SearchMode = "hybrid" | "fts" | "vector";
export interface SearchFragment { text: string; match: boolean }
export interface SearchResult {
  chunkId: string; sourceId: string; sourceName: string; versionId: string; versionNumber: number;
  chunkIndex: number; sectionPath: string[]; pageStart: number | null; pageEnd: number | null;
  summary: string | null; snippet: SearchFragment[]; score: number; ftsRank: number | null;
  vectorRank: number | null; matchedBy: string;
}
export interface SearchResponse { results: SearchResult[]; mode: SearchMode; degraded: boolean; tookMs: number }
