import { useQuery } from "@tanstack/react-query";
import { fetchSourceKnowledge } from "@/service/ingestion.service";

export function useSourceKnowledge(workspaceId: string, sourceId: string, ready: boolean, versionId?: string) {
  return useQuery({
    queryKey: ["source-knowledge", workspaceId, sourceId, versionId],
    queryFn: () => fetchSourceKnowledge(workspaceId, sourceId, versionId),
    enabled: ready,
  });
}
