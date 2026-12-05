"use client";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useState } from "react";
import { MagnifyingGlassIcon, WarningIcon } from "@phosphor-icons/react";
import { useWorkspaceSearch } from "@/lib/hooks/workspace/useWorkspaceSearch";
import type { SearchMode, SearchResult } from "@/types/search";
import { useFetchSources } from "@/lib/hooks/source/useFetchSources";
import { SourceSort } from "@/types/source";

export function SearchSnippet({ result }: { result: SearchResult }) {
  return <p className="mt-2 text-sm leading-6">{result.snippet.map((fragment, index) => fragment.match
    ? <mark className="rounded bg-primary/25 px-0.5 text-foreground" key={index}>{fragment.text}</mark>
    : <span key={index}>{fragment.text}</span>)}</p>;
}

export function formatCitation(result: SearchResult) {
  const parts = [result.sourceName, `v${result.versionNumber}`];
  if (result.pageStart) parts.push(`p.${result.pageStart}${result.pageEnd && result.pageEnd !== result.pageStart ? `–${result.pageEnd}` : ""}`);
  if (result.sectionPath.length) parts.push(`§ ${result.sectionPath.join(" › ")}`);
  return parts.join(" · ");
}

export default function WorkspaceSearch({ workspaceId }: { workspaceId: string }) {
  const router = useRouter();
  const params = useSearchParams();
  const query = params.get("q") ?? "";
  const mode = (params.get("mode") as SearchMode) || "hybrid";
  const source = params.get("source") ?? "";
  const [input, setInput] = useState(query);
  const search = useWorkspaceSearch(workspaceId, query, mode, source || undefined);
  const sources = useFetchSources({ workspaceId, page: 0, size: 100, sort: SourceSort.ALPHABETICAL });
  const update = (values: Record<string, string>) => {
    const next = new URLSearchParams(params.toString());
    Object.entries(values).forEach(([key, value]) => value ? next.set(key, value) : next.delete(key));
    router.replace(`/dashboard/workspaces/${workspaceId}/search?${next}`);
  };
  return <main className="space-y-6 p-6">
    <div><h1 className="text-2xl font-semibold">Search</h1><p className="mt-1 text-sm text-muted-foreground">Find evidence across ready sources in this workspace.</p></div>
    <form className="flex flex-wrap gap-3" onSubmit={(event) => { event.preventDefault(); update({ q: input.trim() }); }}>
      <label className="relative min-w-64 flex-1"><span className="sr-only">Search query</span><MagnifyingGlassIcon className="absolute left-3 top-3" /><input autoFocus className="w-full rounded-xl border bg-background py-2 pl-10 pr-3" value={input} onChange={(event) => setInput(event.target.value)} placeholder="Search phrases or concepts" /></label>
      <select aria-label="Search mode" className="rounded-xl border bg-background px-3" value={mode} onChange={(event) => update({ mode: event.target.value })}><option value="hybrid">Hybrid</option><option value="fts">Keyword</option><option value="vector">Semantic</option></select>
      <select aria-label="Source filter" className="rounded-xl border bg-background px-3" value={source} onChange={(event) => update({ source: event.target.value })}><option value="">All sources</option>{sources.data?.content.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select>
      <button className="rounded-xl bg-primary px-5 py-2 font-medium text-primary-foreground">Search</button>
    </form>
    {search.data?.degraded && <div className="flex gap-2 rounded-xl border border-amber-500/30 bg-amber-500/10 p-4 text-sm" role="status"><WarningIcon className="shrink-0" />Semantic search is temporarily unavailable. Showing keyword matches.</div>}
    {search.isFetching && <p role="status">Searching…</p>}
    {search.isError && <div className="rounded-xl border border-red-500/30 p-5 text-red-500" role="alert">Search failed. Please try again.</div>}
    {!search.isFetching && !search.isError && search.data?.results.length === 0 && <div className="rounded-xl border border-dashed p-10 text-center"><h2 className="font-medium">No results</h2><p className="mt-1 text-sm text-muted-foreground">Try different words or another search mode.</p></div>}
    <section aria-label="Search results" className="space-y-4">
      {search.data?.results.map((result) => <Link className="block rounded-xl border bg-card p-5 transition hover:border-primary/40 focus-visible:outline-2 focus-visible:outline-primary" href={`/dashboard/workspaces/${workspaceId}/sources/${result.sourceId}?chunk=${result.chunkId}`} key={result.chunkId}>
        <div className="flex flex-wrap items-center justify-between gap-2"><p className="text-xs text-muted-foreground">{formatCitation(result)}</p><div className="flex gap-2">{result.matchedBy === "FTS" ? <span className="rounded-full bg-muted px-2 py-1 text-xs">Keyword</span> : result.matchedBy === "VECTOR" ? <span className="rounded-full bg-muted px-2 py-1 text-xs">Semantic</span> : <><span className="rounded-full bg-muted px-2 py-1 text-xs">Keyword</span><span className="rounded-full bg-muted px-2 py-1 text-xs">Semantic</span></>}</div></div>
        <h2 className="mt-2 font-semibold">{result.summary ?? `Chunk ${result.chunkIndex}`}</h2>
        <SearchSnippet result={result} />
      </Link>)}
    </section>
    {search.data && <p className="text-xs text-muted-foreground">{search.data.results.length} results in {search.data.tookMs} ms</p>}
  </main>;
}
