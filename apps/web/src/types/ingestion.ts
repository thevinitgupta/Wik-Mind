export type ProcessingStageName = "EXTRACTION" | "CHUNKING" | "EMBEDDING" | "KNOWLEDGE_GRAPH" | "INDEXING";
export type ProcessingStageState = "DONE" | "ACTIVE" | "PENDING" | "FAILED";

export interface ProcessingVersion { id: string; number: number; status: string }
export interface ProcessingJob {
  status: string; stage: ProcessingStageName | null; attempt: number; maxAttempts: number;
  startedAt: string | null; completedAt: string | null; failedAt: string | null;
  nextAttemptAt: string | null; errorCode: string | null; errorMessage: string | null;
}
export interface ProcessingStage { stage: ProcessingStageName; state: ProcessingStageState }
export interface IngestionCounts {
  chunks: number; enrichedChunks: number; embeddedChunks: number; entities: number;
  concepts: number; claims: number; relationships: number;
}
export interface IngestionDocument { title: string; pageCount: number | null; charCount: number; parser: string }
export interface SourceProcessing {
  version: ProcessingVersion; job: ProcessingJob | null; stages: ProcessingStage[];
  counts: IngestionCounts; document: IngestionDocument | null;
}
export interface SourceChunk {
  id: string; index: number; type: string; sectionPath: string[]; pageStart: number | null;
  pageEnd: number | null; tokenCount: number; text: string; summary: string | null;
  keywords: string[]; questions: string[] | { questions?: string[] } | string | null;
  enrichmentStatus: string;
}
export interface SourceChunkPage {
  content: SourceChunk[]; page: number; size: number; totalElements: number; totalPages: number;
}
export interface KnowledgeEntity { id: string; name: string; type: string; description: string | null; confidence: number }
export interface KnowledgeConcept { id: string; name: string; description: string | null; confidence: number }
export interface KnowledgeClaim { text: string; evidenceQuote: string; chunkIndex: number; page: number | null; confidence: number }
export interface KnowledgeRelationship {
  subject: string; predicate: string; object: string; evidenceQuote: string; chunkIndex: number; confidence: number;
}
export interface SourceKnowledge {
  entities: KnowledgeEntity[]; concepts: KnowledgeConcept[]; claims: KnowledgeClaim[];
  relationships: KnowledgeRelationship[]; truncated: boolean;
}
export interface WorkspaceInsightsData {
  sources: number; readySources: number; concepts: number; entities: number;
  claims: number; relationships: number; chunks: number;
}
