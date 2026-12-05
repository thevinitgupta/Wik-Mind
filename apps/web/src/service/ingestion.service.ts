import { backendClient } from "@/lib/httpClient";
import type { SourceChunkPage, SourceKnowledge, SourceProcessing, WorkspaceInsightsData } from "@/types/ingestion";

const base = (workspaceId: string) => `/api/workspaces/${workspaceId}`;

export async function fetchSourceProcessing(workspaceId: string, sourceId: string, versionId?: string) {
  const { data } = await backendClient.get<SourceProcessing>(`${base(workspaceId)}/sources/${sourceId}/processing`, { params: { versionId } });
  return data;
}
export async function fetchSourceChunks(workspaceId: string, sourceId: string, page: number, size: number, versionId?: string) {
  const { data } = await backendClient.get<SourceChunkPage>(`${base(workspaceId)}/sources/${sourceId}/chunks`, { params: { versionId, page, size } });
  return data;
}
export async function fetchSourceKnowledge(workspaceId: string, sourceId: string, versionId?: string) {
  const { data } = await backendClient.get<SourceKnowledge>(`${base(workspaceId)}/sources/${sourceId}/knowledge`, { params: { versionId } });
  return data;
}
export async function fetchWorkspaceInsights(workspaceId: string) {
  const { data } = await backendClient.get<WorkspaceInsightsData>(`${base(workspaceId)}/insights`);
  return data;
}
