"use client";
import { useEffect, useRef } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { fetchSourceProcessing } from "@/service/ingestion.service";
import { pollingInterval } from "../polling";

export const sourceProcessingKey = (workspaceId: string, sourceId: string, versionId?: string) =>
  ["source-processing", workspaceId, sourceId, versionId] as const;

export function useSourceProcessing(workspaceId: string, sourceId: string, versionId?: string) {
  const client = useQueryClient();
  const previous = useRef<string | undefined>(undefined);
  const query = useQuery({
    queryKey: sourceProcessingKey(workspaceId, sourceId, versionId),
    queryFn: () => fetchSourceProcessing(workspaceId, sourceId, versionId),
    enabled: !!workspaceId && !!sourceId,
    refetchIntervalInBackground: false,
    refetchInterval: (q) => pollingInterval(q.state.data?.version.status, q.state.dataUpdatedAt),
  });
  const status = query.data?.version.status;
  useEffect(() => {
    if (previous.current !== "READY" && status === "READY") {
      void client.invalidateQueries({ queryKey: ["source-chunks", workspaceId, sourceId] });
      void client.invalidateQueries({ queryKey: ["source-knowledge", workspaceId, sourceId] });
      void client.invalidateQueries({ queryKey: ["workspace-insights", workspaceId] });
      void client.invalidateQueries({ queryKey: ["sources", workspaceId] });
    }
    previous.current = status;
  }, [client, sourceId, status, workspaceId]);
  return query;
}
