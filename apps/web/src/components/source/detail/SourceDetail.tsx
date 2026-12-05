"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import type { ProcessingStage, SourceChunk } from "@/types/ingestion";
import { useSourceProcessing } from "@/lib/hooks/source/useSourceProcessing";
import { useSourceChunks } from "@/lib/hooks/source/useSourceChunks";
import { useSourceKnowledge } from "@/lib/hooks/source/useSourceKnowledge";

type Tab = "overview" | "document" | "chunks" | "knowledge";
const tabs: { id: Tab; label: string }[] = [
  { id: "overview", label: "Overview" }, { id: "document", label: "Document" },
  { id: "chunks", label: "Chunks" }, { id: "knowledge", label: "Knowledge" },
];

export function SourceStatus({ status }: { status: string }) {
  return <span className={`rounded-full px-3 py-1 text-xs font-semibold status-${status.toLowerCase()}`}>{status}</span>;
}

export function ProcessingTimeline({ stages }: { stages: ProcessingStage[] }) {
  return <ol aria-label="Processing timeline" className="grid gap-3 md:grid-cols-5">
    {stages.map((item) => <li className={`rounded-xl border p-3 stage-${item.state.toLowerCase()}`} key={item.stage}>
      <span className="block text-xs text-muted-foreground">{item.state}</span>
      <span className="text-sm font-medium">{item.stage.replaceAll("_", " ")}</span>
    </li>)}
  </ol>;
}

const errorMessages: Record<string, string> = {
  SOURCE_OBJECT_MISSING: "The uploaded file could not be found in storage.",
  EXTRACTION_FAILED: "The document could not be converted to readable text.",
  ENRICHMENT_FAILED: "AI enrichment could not complete for this document.",
  EMBEDDING_FAILED: "Semantic indexing could not complete.",
  KNOWLEDGE_EXTRACTION_FAILED: "Knowledge extraction could not complete.",
};

export function ErrorPanel({ errorCode, errorMessage }: { errorCode: string | null; errorMessage: string | null }) {
  return <aside className="rounded-xl border border-red-500/30 bg-red-500/10 p-4" role="alert">
    <h2 className="font-semibold text-red-500">Processing failed</h2>
    <p className="mt-1 text-sm">{errorMessages[errorCode ?? ""] ?? "This source could not be processed. Review the details below."}</p>
    {errorMessage && <details className="mt-3 text-sm"><summary className="cursor-pointer">Technical details</summary><pre className="mt-2 whitespace-pre-wrap">{errorMessage}</pre></details>}
  </aside>;
}

export function RetryPanel({ nextAttemptAt }: { nextAttemptAt: string }) {
  const target = new Date(nextAttemptAt).getTime();
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => { const timer = window.setInterval(() => setNow(Date.now()), 1000); return () => window.clearInterval(timer); }, []);
  const seconds = Math.max(0, Math.ceil((target - now) / 1000));
  return <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-4 text-sm" role="status">
    Retrying in {seconds}s…
  </div>;
}

export function chunkQuestions(chunk: SourceChunk) {
  if (Array.isArray(chunk.questions)) return chunk.questions;
  if (typeof chunk.questions === "string") return [chunk.questions];
  return chunk.questions?.questions ?? [];
}

function ChunkCard({ chunk, highlighted }: { chunk: SourceChunk; highlighted: boolean }) {
  const section = chunk.sectionPath.join(" › ");
  return <article id={`chunk-${chunk.id}`} tabIndex={-1} className={`rounded-xl border bg-card p-4 ${highlighted ? "ring-2 ring-primary" : ""}`}>
    <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
      <span className="font-semibold text-foreground">Chunk {chunk.index}</span><span>{chunk.type}</span>
      <span>{chunk.tokenCount} tokens</span><span>{chunk.pageStart ? `p.${chunk.pageStart}${chunk.pageEnd && chunk.pageEnd !== chunk.pageStart ? `–${chunk.pageEnd}` : ""}` : "No page"}</span>
      <span>{chunk.enrichmentStatus}</span>
    </div>
    {section && <h3 className="mt-3 font-medium">{section}</h3>}
    <p className="mt-3 whitespace-pre-wrap text-sm leading-6">{chunk.text}</p>
    {chunk.summary && <p className="mt-3 border-l-2 pl-3 text-sm text-muted-foreground">{chunk.summary}</p>}
    {chunk.keywords.length > 0 && <div className="mt-3 flex flex-wrap gap-2">{chunk.keywords.map((word) => <span className="rounded bg-muted px-2 py-1 text-xs" key={word}>{word}</span>)}</div>}
    {chunkQuestions(chunk).length > 0 && <ul className="mt-3 list-disc pl-5 text-sm text-muted-foreground">{chunkQuestions(chunk).map((question) => <li key={question}>{question}</li>)}</ul>}
  </article>;
}

export default function SourceDetail({ workspaceId, sourceId, highlightedChunk }: { workspaceId: string; sourceId: string; highlightedChunk?: string }) {
  const [tab, setTab] = useState<Tab>("chunks");
  const [page, setPage] = useState(0);
  const processing = useSourceProcessing(workspaceId, sourceId);
  const ready = processing.data?.version.status === "READY";
  const chunks = useSourceChunks(workspaceId, sourceId, page, processing.data?.version.id);
  const knowledge = useSourceKnowledge(workspaceId, sourceId, ready && tab === "knowledge", processing.data?.version.id);
  const [filter, setFilter] = useState("");

  useEffect(() => {
    if (!highlightedChunk || !chunks.data) return;
    const found = chunks.data.content.find((chunk) => chunk.id === highlightedChunk);
    if (found) window.requestAnimationFrame(() => document.getElementById(`chunk-${found.id}`)?.scrollIntoView({ block: "center" }));
  }, [chunks.data, highlightedChunk]);

  if (processing.isLoading) return <div className="p-6" role="status">Loading source…</div>;
  if (processing.isError || !processing.data) return <div className="p-6 text-red-500" role="alert">Could not load this source.</div>;
  const data = processing.data;
  const tabDisabled = (id: Tab) => id !== "overview" && !ready;
  const entities = (knowledge.data?.entities ?? []).filter((item) => `${item.name} ${item.type}`.toLowerCase().includes(filter.toLowerCase()));
  const concepts = (knowledge.data?.concepts ?? []).filter((item) => item.name.toLowerCase().includes(filter.toLowerCase()));
  const counts = Object.entries(data.counts);

  return <main className="space-y-6 p-6">
    <header className="flex flex-wrap items-start justify-between gap-4">
      <div><Link className="text-sm text-muted-foreground hover:underline" href={`/dashboard/workspaces/${workspaceId}`}>← Back to sources</Link>
        <h1 className="mt-2 text-2xl font-semibold">{data.document?.title ?? "Source"}</h1>
        <p className="mt-1 text-sm text-muted-foreground">Version {data.version.number}{data.document ? ` · ${data.document.pageCount ?? "?"} pages · ${data.document.charCount} characters · ${data.document.parser}` : ""}</p></div>
      <div className="flex items-center gap-3"><label className="text-sm text-muted-foreground">Version <select aria-label="Source version" className="ml-2 rounded border bg-background px-2 py-1" disabled><option>v{data.version.number}</option></select></label><SourceStatus status={data.version.status} /></div>
    </header>
    <nav aria-label="Source detail tabs" role="tablist" className="flex gap-2 border-b">
      {tabs.map((item) => <button aria-controls={`panel-${item.id}`} aria-selected={tab === item.id} disabled={tabDisabled(item.id)} key={item.id} role="tab" type="button" className="border-b-2 border-transparent px-3 py-2 text-sm disabled:opacity-40 aria-selected:border-primary" onClick={() => setTab(item.id)}>{item.label}</button>)}
    </nav>
    <section id={`panel-${tab}`} role="tabpanel" className="space-y-6">
      {tab === "overview" && <>
        {data.version.status === "FAILED" && <ErrorPanel errorCode={data.job?.errorCode ?? null} errorMessage={data.job?.errorMessage ?? null} />}
        {data.job?.status === "QUEUED" && data.job.nextAttemptAt && <RetryPanel nextAttemptAt={data.job.nextAttemptAt} />}
        <div><h2 className="mb-3 font-semibold">Processing timeline</h2><ProcessingTimeline stages={data.stages} /></div>
        <p className="text-sm text-muted-foreground">Attempt {data.job?.attempt ?? 0} of {data.job?.maxAttempts ?? "—"} · Started {data.job?.startedAt ? new Date(data.job.startedAt).toLocaleString() : "—"} · Completed {data.job?.completedAt ? new Date(data.job.completedAt).toLocaleString() : "—"}</p>
        <div className="grid grid-cols-2 gap-3 md:grid-cols-4">{counts.map(([key, value]) => <div className="rounded-xl border bg-card p-4" key={key}><span className="block text-2xl font-semibold">{value}</span><span className="text-sm capitalize text-muted-foreground">{key.replace(/([A-Z])/g, " $1")}</span></div>)}</div>
      </>}
      {!ready && tab !== "overview" && <div className="rounded-xl border border-dashed p-10 text-center"><h2 className="font-medium">Source is not ready</h2><p className="mt-1 text-sm text-muted-foreground">Results will appear here after processing completes.</p></div>}
      {ready && tab === "document" && <>
        {chunks.isLoading ? <p>Loading document…</p> : chunks.data?.content.map((chunk, index) => <section className="prose max-w-none dark:prose-invert" key={chunk.id}>
          {(index === 0 || chunk.sectionPath.join("/") !== chunks.data?.content[index - 1]?.sectionPath.join("/")) && <h2>{chunk.sectionPath.join(" › ") || `Chunk ${chunk.index}`}</h2>}
          {chunk.pageStart && (index === 0 || chunks.data?.content[index - 1]?.pageStart !== chunk.pageStart) && <p className="text-xs text-muted-foreground">Page {chunk.pageStart}</p>}
          <p className="whitespace-pre-wrap">{chunk.text}</p>
        </section>)}
      </>}
      {ready && tab === "chunks" && <>
        <div className="space-y-4">{chunks.data?.content.map((chunk) => <ChunkCard highlighted={chunk.id === highlightedChunk} chunk={chunk} key={chunk.id} />)}</div>
        {chunks.data?.content.length === 0 && <p className="text-muted-foreground">No chunks were produced for this version.</p>}
      </>}
      {ready && tab === "knowledge" && <>
        <label className="block text-sm">Filter knowledge<input className="ml-3 rounded border bg-background px-3 py-2" value={filter} onChange={(event) => setFilter(event.target.value)} /></label>
        {knowledge.isLoading ? <p>Loading knowledge…</p> : <>
          {knowledge.data?.truncated && <p className="rounded border border-amber-500/30 bg-amber-500/10 p-3 text-sm">Results were capped at 500 items per type.</p>}
          <KnowledgeGroup title="Entities" items={entities.map((item) => ({ id: item.id, title: `${item.name} · ${item.type}`, description: item.description }))} />
          <KnowledgeGroup title="Concepts" items={concepts.map((item) => ({ id: item.id, title: item.name, description: item.description }))} />
          <h2 className="font-semibold">Claims</h2><div className="space-y-3">{knowledge.data?.claims.map((item, index) => <article className="rounded border p-4" key={`${item.chunkIndex}-${index}`}><p>{item.text}</p><blockquote className="mt-2 border-l-2 pl-3 text-sm text-muted-foreground">{item.evidenceQuote}</blockquote><Link className="mt-2 block text-sm text-primary hover:underline" href={`?chunk=${item.chunkIndex}#chunk-${item.chunkIndex}`}>Open evidence chunk {item.chunkIndex}</Link></article>)}</div>
          <h2 className="font-semibold">Relationships</h2><div className="space-y-3">{knowledge.data?.relationships.map((item, index) => <article className="rounded border p-4 text-sm" key={`${item.subject}-${index}`}><span className="font-medium">{item.subject}</span> — {item.predicate} → <span className="font-medium">{item.object}</span><p className="mt-2 text-muted-foreground">{item.evidenceQuote}</p></article>)}</div>
        </>}
      </>}
      {ready && (tab === "document" || tab === "chunks") && chunks.data && chunks.data.totalPages > 1 && <div className="flex items-center justify-center gap-3"><button className="rounded border px-3 py-1 disabled:opacity-40" disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Previous</button><span className="text-sm">Page {page + 1} of {chunks.data.totalPages}</span><button className="rounded border px-3 py-1 disabled:opacity-40" disabled={page + 1 >= chunks.data.totalPages} onClick={() => setPage((value) => value + 1)}>Next</button></div>}
    </section>
  </main>;
}

function KnowledgeGroup({ title, items }: { title: string; items: { id: string; title: string; description: string | null }[] }) {
  return <section><h2 className="mb-3 font-semibold">{title}</h2><div className="grid gap-3 md:grid-cols-2">{items.map((item) => <article className="rounded border p-3" key={item.id}><h3 className="font-medium">{item.title}</h3>{item.description && <p className="mt-1 text-sm text-muted-foreground">{item.description}</p>}</article>)}</div>{items.length === 0 && <p className="text-sm text-muted-foreground">No {title.toLowerCase()} found.</p>}</section>;
}
