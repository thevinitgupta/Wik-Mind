import { useQuery } from "@tanstack/react-query";
import { fetchWorkspaceInsights } from "@/service/ingestion.service";

export function useWorkspaceInsights(workspaceId: string) {
  return useQuery({
    queryKey: ["workspace-insights", workspaceId],
    queryFn: () => fetchWorkspaceInsights(workspaceId),
    enabled: !!workspaceId,
  });
}
