"use client";
import { useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { searchWorkspace } from "@/service/search.service";
import type { SearchMode } from "@/types/search";

export function useWorkspaceSearch(workspaceId: string, query: string, mode: SearchMode, sourceId?: string) {
  const [debounced, setDebounced] = useState(query);
  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(query), 300);
    return () => window.clearTimeout(timer);
  }, [query]);
  return useQuery({
    queryKey: ["workspace-search", workspaceId, debounced, mode, sourceId],
    queryFn: () => searchWorkspace(workspaceId, debounced, mode, 20, sourceId),
    enabled: !!workspaceId && debounced.trim().length > 0,
  });
}
