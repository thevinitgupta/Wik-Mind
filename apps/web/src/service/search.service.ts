import { backendClient } from "@/lib/httpClient";
import type { SearchMode, SearchResponse } from "@/types/search";

export async function searchWorkspace(workspaceId: string, q: string, mode: SearchMode, limit = 20, sourceId?: string) {
  const { data } = await backendClient.get<SearchResponse>(`/api/workspaces/${workspaceId}/search`, {
    params: { q, mode, limit, sourceId },
  });
  return data;
}
