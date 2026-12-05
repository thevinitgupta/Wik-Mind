import SourceDetail from "@/components/source/detail/SourceDetail";

export default async function SourceDetailPage({
  params, searchParams,
}: {
  params: Promise<{ workspaceId: string; sourceId: string }>;
  searchParams: Promise<{ chunk?: string }>;
}) {
  const { workspaceId, sourceId } = await params;
  const { chunk } = await searchParams;
  return <SourceDetail workspaceId={workspaceId} sourceId={sourceId} highlightedChunk={chunk} />;
}
