import { useQuery } from "@tanstack/react-query";

import { fetchWorkspaceSources } from "@/service/source.service";
import { SourceSort } from "@/types/source";
import { isActiveStatus } from "../polling";

interface UseFetchSourcesProps {
  workspaceId: string;
  page: number;
  size: number;
  sort: SourceSort;
}

export function useFetchSources({
  workspaceId,
  page,
  size,
  sort,
}: UseFetchSourcesProps) {
  return useQuery({
    queryKey: [
      "sources",
      workspaceId,
      page,
      size,
      sort,
    ],

    queryFn: () =>
      fetchWorkspaceSources(
        workspaceId,
        page,
        size,
        sort
      ),

    enabled: !!workspaceId,

    placeholderData: (previousData) => previousData,
    refetchIntervalInBackground: false,
    refetchInterval: (query) => {
      const data = query.state.data as Awaited<ReturnType<typeof fetchWorkspaceSources>> | undefined;
      if (!data?.content.some((source) => isActiveStatus(source.latestVersion?.status))) return false;
      return data.content.length && Date.now() - query.state.dataUpdatedAt >= 60_000 ? 10_000 : 3_000;
    },
  });
}