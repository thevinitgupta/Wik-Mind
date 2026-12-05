"use client";

import {
  FileTextIcon,
  BrainIcon,
  ChatCircleTextIcon,
  StackIcon,
} from "@phosphor-icons/react";

import { WorkspaceInsightCard } from "./insight-card";
import { useWorkspaceInsights } from "@/lib/hooks/workspace/useWorkspaceInsights";

interface WorkspaceInsightsProps {
  workspaceId: string;
}

export function WorkspaceInsights({
  workspaceId,
}: WorkspaceInsightsProps) {
  const { data } = useWorkspaceInsights(workspaceId);
  return (
    <section className="workspace-insights-grid">
      <WorkspaceInsightCard
        title="Sources"
        value={data?.sources ?? 0}
        subtitle="PDFs • URLs • Text"
        accentClass="bg-emerald-500/15 text-emerald-400"
        icon={
          <FileTextIcon
            size={24}
            weight="duotone"
          />
        }
      />

      <WorkspaceInsightCard
        title="Concepts"
        value={data?.concepts ?? 0}
        subtitle="Knowledge Concepts"
        accentClass="bg-violet-500/15 text-violet-400"
        icon={
          <BrainIcon
            size={24}
            weight="duotone"
          />
        }
      />

      <WorkspaceInsightCard
        title="Claims"
        value={data?.claims ?? 0}
        subtitle="Knowledge Units"
        accentClass="bg-amber-500/15 text-amber-400"
        icon={
          <ChatCircleTextIcon
            size={24}
            weight="duotone"
          />
        }
      />

      <WorkspaceInsightCard
        title="Chunks"
        value={data?.chunks ?? 0}
        subtitle="Searchable chunks"
        accentClass="bg-sky-500/15 text-sky-400"
        icon={
          <StackIcon
            size={24}
            weight="duotone"
          />
        }
      />
    </section>
  );
}