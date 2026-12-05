import WorkspaceSearch from "@/components/search/WorkspaceSearch";
export default async function SearchPage({ params }: { params: Promise<{ workspaceId: string }> }) {
  const { workspaceId } = await params;
  return <WorkspaceSearch workspaceId={workspaceId} />;
}
