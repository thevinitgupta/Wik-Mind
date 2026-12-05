import { useQuery } from "@tanstack/react-query";
import { fetchSourceChunks } from "@/service/ingestion.service";

export function useSourceChunks(workspaceId: string, sourceId: string, page: number, versionId?: string) {
  return useQuery({
    queryKey: ["source-chunks", workspaceId, sourceId, versionId, page],
    queryFn: () => fetchSourceChunks(workspaceId, sourceId, page, 20, versionId),
    placeholderData: (previous) => previous,
    enabled: !!workspaceId && !!sourceId,
  });
}
