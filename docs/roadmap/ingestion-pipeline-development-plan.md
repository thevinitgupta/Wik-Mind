# WikMind Ingestion & Knowledge Extraction Pipeline — Development Plan

> Scope: take WikMind from the existing `Source → SourceVersion → ProcessingJob → Outbox → Kafka`
> foundation to a complete, versioned ingestion pipeline persisted in PostgreSQL (pgvector + FTS).
>
> Out of scope: multi-agent frameworks, a separate vector DB, Neo4j, one microservice per stage,
> OCR, retrieval/search APIs (only the indexes that enable them).

---

## 1. Guiding decisions

| # | Decision | Rationale |
|---|----------|-----------|
| D1 | **PostgreSQL is the authority for job state.** Kafka is only a wake-up signal (at-least-once). | Duplicate or lost messages can never corrupt state; recovery is a DB query. |
| D2 | **The service owns the schema.** All Flyway migrations live in `backend/service`; the worker runs with `spring.flyway.enabled=false` and `ddl-auto=validate` (or none). | Two apps migrating one schema causes races and checksum drift. |
| D3 | **A shared library module (`backend/common`)** holds the event contract, topic names, status/stage enums, and the storage abstraction. | Required so the worker reuses `ObjectStorageService` and doesn't build a second storage abstraction (spec Phase 3). |
| D4 | **The worker uses `JdbcClient` / batch JDBC, not JPA**, for job lifecycle and derived-data writes. | Conditional updates and bulk inserts are explicit and fast, with no duplicate entity mappings of service tables and lower startup and memory cost. |
| D5 | **Stage checkpointing by "missing work" queries.** Each stage processes only rows not yet done (for example, chunks without an embedding for the active model). | Retries resume instead of redoing expensive LLM work, and idempotency comes for free. |
| D6 | **Retries are re-published through the existing outbox**, using `outbox_events.next_attempt_at` for delay. | Reuses a tested mechanism. Requeue and outbox insert happen in one transaction, so no new scheduler or producer is needed in the worker. |
| D7 | **Runtime stage order follows the existing `ProcessingStage` enum:** `EXTRACTION → CHUNKING → EMBEDDING → KNOWLEDGE_GRAPH → INDEXING`. | The enum is preserved. Embedding doesn't depend on knowledge extraction, so it's safe for it to run first. |
| D8 | **Own pgvector tables instead of Spring AI `PgVectorStore`.** | `PgVectorStore` uses one fixed-dimension table with untyped metadata, which can't express version, model, or provenance invariants. |
| D9 | **Lightweight parsers:** Apache PDFBox 3 (PDF) and commonmark-java + GFM tables (Markdown). No Tika. | Smaller image and faster startup. Tika's value lies in formats out of scope for v1. |
| D10 | **Docker is unavailable locally**, so every phase ships unit tests that run without Docker. Integration tests use Testcontainers with `disabledWithoutDocker = true` and run in GitHub Actions. | Local runs stay green and meaningful, and real infrastructure is still exercised on every PR. |

---

## 2. Phase 0 — Implementation inventory (completed during planning)

### 2.1 Complete and reusable

| Area | Artifact | Notes |
|------|----------|-------|
| Source model | `Source`, `SourceVersion` (V3, V4) | Unique `(source_id, version_number)` and `(source_id, checksum)`. `SourceVersion` has `markProcessing/markReady/markFailed`. |
| Job model | `ProcessingJob` (V5), `ProcessingStatus`, `ProcessingStage` | Unique per `source_version_id`. Has `attempt_count`, `started_at`, `completed_at`, `error_message`. |
| Outbox | `OutboxEvent` (V6, V7), `OutboxService`, `OutboxStateService`, `OutboxPublisher` | `FOR UPDATE SKIP LOCKED` claiming, `locked_until` lease, `next_attempt_at` delay, expired-lease recovery. |
| Kafka producer | `KafkaProducerConfig`, `ProcessingJobEventProducer`, `KafkaTopics.PROCESSING_JOBS` | Key = `processingJobId`. `acks=all` and idempotent producer. |
| Event contract | `ProcessingJobQueuedEvent(eventId, processingJobId, sourceVersionId, sourceId, workspaceId, attempt)` | `attempt` = `attempt_count` at queue time. |
| Storage | `ObjectStorageService`, `S3ObjectService`, `StorageDownload`, `StorageMetadata`, `StorageObject`, `StoragePathGeneratorService`, `StorageInitializer` | `download()` already returns a streaming `ResponseInputStream`. |
| Reconciliation | `ProcessingJobReconciliationScheduler` | Queues jobs for `UPLOADED` versions that have no job. |
| Upload validation | `FileValidator` | Allows `application/pdf`, `text/plain`, `text/markdown`; max 20 MB. |
| Worker skeleton | `WorkerApplication`, `AiProperties`, `application.yaml` | Boot 4.1.1, Spring AI 2.0.1, Kafka/JPA/Flyway/Ollama/pgvector starters. Per-task AI config (`extraction`, `enrichment`, `relationship`, `embedding`). |
| Infra | `compose.yaml` (Postgres 17), `compose.kafka.yaml` (Kafka 4 KRaft), `compose.storage.yaml` (SeaweedFS S3) | Persistent volumes exist for all three. |

### 2.2 Defects and gaps in existing code (fix in Phase 0.5, before worker work)

| # | Issue | Location | Impact | Fix |
|---|-------|----------|--------|-----|
| G1 | `ProcessingJobService.queue()` isn't `@Transactional`. On the scheduler path, the job and the outbox row commit separately, and the lazy `sourceVersion.getSource().getWorkspace()` in `ProcessingJobQueuedEvent.from` may throw `LazyInitializationException`. | [ProcessingJobService.java](../../backend/service/src/main/java/com/wikmind/service/source/service/ProcessingJobService.java), [ProcessingJobReconcilliationService.java](../../backend/service/src/main/java/com/wikmind/service/source/service/ProcessingJobReconcilliationService.java) | Breaks the transactional-outbox guarantee. | Annotate `queue()` with `@Transactional` (it joins the existing transaction on the upload path). |
| G2 | Worker has `spring.flyway.enabled: true` but no migrations. | [worker application.yaml](../../backend/worker/src/main/resources/application.yaml) | Second migrator on the shared schema. | Disable Flyway in the worker (D2). |
| G3 | Topic `wikmind.processing.jobs` is never created, and the broker has `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`. | [compose.kafka.yaml](../../infrastructure/docker/compose.kafka.yaml) | Publishing fails on a fresh broker. | `NewTopic` bean in the service (3 partitions, plus `.DLT` topic). |
| G4 | `JacksonJsonSerializer` adds `__TypeId__` headers with the service's class name. | [KafkaProducerConfig.java](../../backend/service/src/main/java/com/wikmind/service/common/config/KafkaProducerConfig.java) | Worker deserialization couples to service package names. | Producer: `ADD_TYPE_INFO_HEADERS=false`. Consumer: `USE_TYPE_INFO_HEADERS=false` + `VALUE_DEFAULT_TYPE`. |
| G5 | `OutboxPublisher` polls every **10 min**, and the publish-retry backoff is a fixed 1000 s (TODO). | [OutboxPublisher.java](../../backend/service/src/main/java/com/wikmind/service/common/service/publisher/OutboxPublisher.java), [OutboxStateService.java](../../backend/service/src/main/java/com/wikmind/service/common/service/OutboxStateService.java) | Up to 10 min of ingestion latency. Retry delays (D6) become coarse. | Configurable `fixedDelay` (default 2 s; the indexed query is cheap). Exponential backoff with cap. |
| G6 | `StoragePathGeneratorService.source(ws, svId, filename)` receives `file.getContentType()` as the filename, so keys never get an extension. | [FileUploadStrategy.java](../../backend/service/src/main/java/com/wikmind/service/source/service/upload/FileUploadStrategy.java) | Cosmetic, but the worker must not infer format from the key. | Pass `getOriginalFilename()`. The worker always routes by `source_versions.mime_type`. |
| G7 | `postgres:17` image doesn't include pgvector. | [compose.yaml](../../infrastructure/docker/compose.yaml) | `CREATE EXTENSION vector` fails. | Use `pgvector/pgvector:pg17` (same data dir, compatible volume). |
| G8 | Boot / Spring AI versions differ: service 4.1.0 / 2.0.0, worker 4.1.1 / 2.0.1. | Both `pom.xml` | Shared module dependency drift. | One aggregator parent POM pins both. |
| G9 | Storage classes, event record, topic constants, and enums live only in the service. | `service.storage.*`, `service.common.*` | The worker can't reuse them. | Move to `backend/common` (D3). |
| G10 | `processing_jobs` has no retry scheduling, lease, or error classification columns. | V5 | Can't implement stuck-job recovery or backoff. | V8 migration (Phase 2). |
| G11 | No ingestion tests exist. Only `contextLoads()`, which needs a live DB and Kafka. | Both apps | `mvn test` fails without Docker. | Add a test profile; real-infra tests become Testcontainers ITs. |
| G12 | The service declares Ollama and pgvector-store starters but uses neither, and its embedding model is set to `text-embedding-3-large` under Ollama. | Service `pom.xml` / yaml | Slower startup; misleading config. | Optional cleanup. Keep only if query-time embedding is planned soon. |

### 2.3 Missing (built by this plan)

Kafka consumer, atomic claim, lifecycle and retry handling, extraction, normalization and structure detection, chunking, enrichment, knowledge extraction, embeddings, derived-knowledge schema, FTS and vector indexes, observability, worker Dockerfiles and compose wiring, Testcontainers ITs, and CI.

---

## 3. Target architecture

### 3.1 Module layout

```text
backend/
├── pom.xml                      # NEW aggregator + parent: Boot 4.1.x, Spring AI 2.0.x, Java 21, shared plugin config
├── common/                      # NEW  artifactId: wikmind-common (plain jar, no Boot main)
│   └── com/wikmind/common/
│       ├── event/ProcessingJobQueuedEvent.java      # moved; static factory stays in service mapper
│       ├── kafka/KafkaTopics.java                   # moved; + PROCESSING_JOBS_DLT
│       ├── processing/ProcessingStatus.java, ProcessingStage.java   # moved
│       ├── outbox/OutboxEventType.java, OutboxAggregateType.java, OutboxStatus.java  # moved
│       └── storage/ ObjectStorageService, S3ObjectService, StorageProperties,
│                    S3ClientConfiguration, dto/*, exception/*       # moved (StorageInitializer stays in service)
├── service/                     # depends on wikmind-common; owns ALL Flyway migrations
└── worker/                      # depends on wikmind-common
    └── com/wikmind/worker/
        ├── WorkerApplication.java
        ├── config/      KafkaConsumerConfig, ProcessingProperties, AiProperties (existing), AiClientConfig
        ├── kafka/consumer/ProcessingJobConsumer.java
        ├── processing/  ProcessingJobProcessor, ProcessingContext, ProcessingJobClaimService,
        │                ProcessingJobLifecycleRepository, RetryPolicy, StageExecutor (interface),
        │                failure/ ProcessingFailure, RetryableProcessingException, NonRetryableProcessingException
        ├── storage/     SourceDocumentFetcher (temp-file spooling over ObjectStorageService)
        ├── extraction/  DocumentExtractor, DocumentExtractorRegistry, ExtractedDocument,
        │                PdfDocumentExtractor, TextDocumentExtractor, MarkdownDocumentExtractor
        ├── normalization/ DocumentNormalizer, DocumentStructureDetector, model/ (StructuredDocument, Section, Block…)
        ├── chunking/    SemanticChunker, ChunkingProperties, TokenCounter, DocumentChunk
        ├── enrichment/  ChunkEnrichmentService, ChunkEnrichment (structured output), prompts
        ├── knowledge/   KnowledgeExtractionService, ExtractedKnowledge, KnowledgeValidator
        ├── embedding/   EmbeddingService, SpringAiEmbeddingService, EmbeddingModelRegistry
        ├── ai/          AiTaskClient (per-task ChatClient factory), AiResultCache, PromptTemplates
        └── persistence/ DocumentRepository, ChunkRepository, EmbeddingRepository, KnowledgeRepository (JdbcClient)
```

The migration is a **move, not a recreation**. The service updates its imports, and behavior is unchanged.
`ProcessingJobQueuedEvent.from(UUID, ProcessingJob)` moves into the service (for example, a `ProcessingJobEventMapper`)
so that `common` has no dependency on JPA entities.

### 3.2 Runtime flow

```text
Kafka record ──► ProcessingJobConsumer (thin: deserialize, MDC, delegate)
                   │
                   ▼
            ProcessingJobProcessor
              1. claim (conditional UPDATE)  ──0 rows──► ack & skip (duplicate/stale)
              2. load ProcessingContext (job, source version, mime, storage key, workspace)
              3. for stage in [current_stage .. INDEXING]:
                     update processing_stage + extend lease (heartbeat)
                     StageExecutor.execute(ctx)            # each stage is idempotent / resumable
              4. complete: job COMPLETED, source_version READY       (one TX)
              on RetryableProcessingException  & attempts left  → requeue + outbox row (one TX)
              on NonRetryable / attempts exhausted              → job FAILED, source_version FAILED (one TX)
                   │
                   ▼
            listener returns → offset committed (AckMode.RECORD)
```

| `ProcessingStage` | Work performed | Durable checkpoint |
|---|---|---|
| `EXTRACTION` | fetch → extract → normalize → detect structure | `documents` row + structured JSON artifact in object storage (`…/derived/structured-v1.json`) |
| `CHUNKING` | semantic chunking → per-chunk enrichment | `document_chunks` rows. Enrichment columns are filled per chunk, so a retry enriches only `enriched_at IS NULL`. |
| `EMBEDDING` | batch embed chunks with no embedding for the active model | `chunk_embeddings` rows |
| `KNOWLEDGE_GRAPH` | claims / concepts / entities / relationships per chunk | knowledge tables + `document_chunks.knowledge_extracted_at` |
| `INDEXING` | compute `search_vector`, final consistency checks | `document_chunks.search_vector`. Job is then marked `COMPLETED`. |

Retries resume at the persisted `processing_stage`. Because the structured artifact is persisted, a retry of
`CHUNKING` or later never downloads or parses the source again.

---

## 4. Phase-by-phase plan

Each phase is one feature branch and PR, following the repository's existing convention
(`feature/<name>`, commits `feat(scope): …`). Each phase must build and pass `mvn test` without Docker
before merge.

### Phase 0.5 — Foundation fixes and shared module  *(prerequisite for everything)*

**Branch:** `feature/ingestion-foundation`

1. Create `backend/pom.xml` as the aggregator/parent. Pin Boot 4.1.1 and Spring AI 2.0.1, and import the
   Spring AI BOM once. Add `maven-failsafe-plugin` (runs `*IT.java`) and Testcontainers BOM to
   `dependencyManagement`. Keep a single Maven wrapper at `backend/`.
2. Create `backend/common` and move the classes listed in §3.1 (G9). Service compiles against it
   unchanged in behavior.
3. Fix G1 (`@Transactional` on `queue`), G3 (`NewTopic` beans: `wikmind.processing.jobs` 3 partitions,
   `wikmind.processing.jobs.DLT` 1 partition), G4 (disable type headers), and G5 (configurable publisher
   delay `wikmind.outbox.publish-interval` default `2s`, exponential backoff
   `min(base * 2^attempt, cap)` with jitter), and G6.
4. Worker: `spring.flyway.enabled=false` (G2). Add a test profile so `contextLoads` doesn't need live
   infra (or convert it to an IT).
5. Compose: switch to `pgvector/pgvector:pg17` (G7).

**Tests (local):** unit tests for the outbox backoff calculation and the storage-key generator.
**Acceptance:** `mvnw -f backend/pom.xml test` passes locally. Service behavior is unchanged.

---

### Phase 1 — Worker Kafka consumption

**Branch:** `feature/worker-kafka-consumer`

- `KafkaConsumerConfig`:
  - `ErrorHandlingDeserializer` wrapping `JacksonJsonDeserializer<ProcessingJobQueuedEvent>`
    (`USE_TYPE_INFO_HEADERS=false`, `VALUE_DEFAULT_TYPE` = the common record).
  - `enable.auto.commit=false`, `AckMode.RECORD`, `max.poll.records=1`.
  - `max.poll.interval.ms` from config (default 30 min). It must exceed worst-case job time; see risk R1.
  - `concurrency` = `wikmind.processing.consumer-concurrency` (default 3 = partitions).
  - `DefaultErrorHandler` with `DeadLetterPublishingRecoverer` → `.DLT`. Deserialization failures are
    `notRetryable`, so poison messages go straight to the DLT. Infrastructure exceptions (DB down) get a
    short fixed backoff (3 × 5 s) and then the DLT. The DB state remains recoverable by Phase 2's
    recovery scheduler.
  - Needs a small `KafkaTemplate<String, byte[]>` producer only for the DLT recoverer.
- `ProcessingJobConsumer`: `@KafkaListener(topics = KafkaTopics.PROCESSING_JOBS, groupId = "${spring.kafka.consumer.group-id}")`.
  It validates non-null IDs, puts `eventId/jobId/sourceVersionId/workspaceId` into MDC, and calls
  `processor.process(event)`. It contains **no business logic**.
- Enable `spring.threads.virtual.enabled=true` (Java 21) for cheap blocking I/O in stage executors.

**Tests (local):** consumer unit test with a mocked processor (delegation and MDC); deserializer config
test for an invalid payload going to the error handler.
**Tests (CI IT):** `KafkaContainer` publishes a record with the service's serializer config and asserts
that the processor is invoked once. A malformed payload lands on the DLT.
**Acceptance:** as in the spec. Duplicate delivery is handled in Phase 2.

---

### Phase 2 — Lifecycle, idempotency and retries

**Branch:** `feature/worker-job-lifecycle`

**Migration `V8__processing_job_lifecycle.sql` (service):**

```sql
ALTER TABLE processing_jobs
    ADD COLUMN next_attempt_at  TIMESTAMPTZ,
    ADD COLUMN locked_until     TIMESTAMPTZ,          -- processing lease / heartbeat
    ADD COLUMN worker_id        VARCHAR(100),
    ADD COLUMN last_error_code  VARCHAR(100),
    ADD COLUMN failed_at        TIMESTAMPTZ;
UPDATE processing_jobs SET created_at = COALESCE(created_at, now()), updated_at = COALESCE(updated_at, now());
ALTER TABLE processing_jobs ALTER COLUMN created_at SET NOT NULL, ALTER COLUMN updated_at SET NOT NULL;
CREATE INDEX idx_processing_jobs_status_lease ON processing_jobs (processing_status, locked_until);
```

Update `ProcessingJob` entity fields accordingly (the service runs `ddl-auto: validate`).

**Atomic claim (`ProcessingJobClaimService`):**

```sql
UPDATE processing_jobs
SET processing_status = 'PROCESSING',
    attempt_count     = attempt_count + 1,
    started_at        = COALESCE(started_at, now()),
    locked_until      = now() + :lease,
    worker_id         = :workerId,
    updated_at        = now()
WHERE id = :jobId
  AND processing_status = 'QUEUED'
  AND attempt_count = :eventAttempt          -- stale/duplicate events for older attempts are ignored
  AND (next_attempt_at IS NULL OR next_attempt_at <= now());
```

`1` row means proceed. `0` rows means log at DEBUG, increment a `claim_rejected` counter, and ack. In the
same transaction, set `source_versions.status = 'PROCESSING'`.

**Outcome transitions** (each is one transaction and is always written **before** the listener returns):

| Outcome | `processing_jobs` | `source_versions` | Outbox |
|---|---|---|---|
| Completed | `COMPLETED`, `completed_at`, clear lease and error | `READY` | — |
| Retryable and `attempt_count < max-attempts` | `QUEUED`, `next_attempt_at = now()+backoff`, keep `processing_stage`, save error | stays `PROCESSING` | insert `PROCESSING_JOB_QUEUED` row with `attempt = attempt_count`, `next_attempt_at = same` (D6) |
| Non-retryable or exhausted | `FAILED`, `failed_at`, `last_error_code`, `error_message` (truncated 4 KB) | `FAILED` + `failure_reason` | — |

**Failure taxonomy:** `RetryableProcessingException` (S3 connectivity, DB transient, AI timeout, 5xx,
429) and `NonRetryableProcessingException` with a stable `errorCode` (`UNSUPPORTED_CONTENT_TYPE`,
`SOURCE_OBJECT_MISSING`, `CORRUPT_DOCUMENT`, `NO_EXTRACTABLE_TEXT`, `EMBEDDING_DIMENSION_MISMATCH`, …).
Unknown `RuntimeException` defaults to retryable, with the attempt cap as the safety net.

**Heartbeat:** extend `locked_until` at each stage transition and every N chunks inside long stages.
The update is conditional on `worker_id = :me AND processing_status='PROCESSING'`. If it affects 0 rows,
the lease was lost, so abort without writing an outcome.

**Stuck-job recovery** (service; extends `ProcessingJobReconciliationScheduler` and uses
`FOR UPDATE SKIP LOCKED`): `PROCESSING` jobs with `locked_until < now()` are requeued with an outbox row,
or failed if attempts are exhausted. Both cases use the same transition code as above. This lives in the
service because the service owns scheduling and the outbox.

**Config (`wikmind.processing.*`):** `max-attempts: 3`, `backoff.initial: 30s`, `backoff.multiplier: 4`,
`backoff.max: 30m`, `lease-duration: 10m`, `heartbeat-every-chunks: 20`.

**Tests (local):** `RetryPolicy` and backoff, exception classification, and processor outcome routing
with a mocked repository.
**Tests (CI IT):** two concurrent claims of the same job (exactly one wins), stale-attempt rejection,
requeue writes the job and outbox atomically, and recovery of an expired lease.
**Acceptance:** duplicate Kafka delivery never double-processes. The DB always shows a terminal or
requeued state before the offset is committed.

---

### Phase 3 — Object storage integration

**Branch:** `feature/worker-storage`

- Worker imports the common `S3ClientConfiguration` and `StorageProperties`, with the same `storage.*`
  properties. Bucket creation (`StorageInitializer`) stays service-only.
- `SourceDocumentFetcher`:
  - `exists`/`metadata` check, then `download`.
  - **Spool once** to a temp file (`Files.createTempFile`, `Files.copy` from the stream, in
    try-with-resources). Verify the downloaded byte count equals `source_versions.size`.
  - Return a `SourceDocument(Path file, StorageMetadata metadata, String mimeType, String originalName)`.
  - `ProcessingContext implements AutoCloseable` deletes the temp file in `finally`.
- Error mapping: `NoSuchKeyException`/404 → `NonRetryable(SOURCE_OBJECT_MISSING)`. `SdkClientException`
  and 5xx → `Retryable`.
- The `DocumentExtractor` contract takes `SourceDocument` instead of the spec's `StorageObject`, because
  the existing `StorageObject` is `(key, contentLength, eTag)` and carries no content.

**Tests (local):** fetcher with a mocked `ObjectStorageService` covers missing object, size mismatch,
and temp-file cleanup on exception.
**Tests (CI IT):** SeaweedFS via `GenericContainer("chrislusf/seaweedfs:4.05")` round-trips PDF, TXT, and MD.

---

### Phase 4 — Document extraction

**Branch:** `feature/worker-extraction`  ·  Dependencies: `org.apache.pdfbox:pdfbox:3.0.x`,
`org.commonmark:commonmark` + `commonmark-ext-gfm-tables` (+ `commonmark-ext-yaml-front-matter`).

```java
public interface DocumentExtractor {
    boolean supports(String contentType);
    ExtractedDocument extract(SourceDocument source);
}
public record ExtractedDocument(UUID sourceId, UUID sourceVersionId, String filename, String contentType,
        List<ExtractedPage> pages,      // PDF: one per page; TXT/MD: single logical page
        String text,                    // convenience join
        Integer pageCount,
        Object nativeStructure,         // e.g., commonmark Node for MD, PDF outline for PDF; not persisted
        Map<String, Object> metadata,   // parser, parserVersion, title, author, limitations[]
        List<String> warnings) {}
```

| Extractor | Approach |
|---|---|
| `PdfDocumentExtractor` | `Loader.loadPDF(file, IOUtils.createTempFileOnlyStreamCache())`, then `PDFTextStripper` page by page (`setStartPage/EndPage`, `setSortByPosition(true)`). Reads the document outline (bookmarks) for headings when present, plus PDF info title. Encrypted without permission → `CORRUPT_DOCUMENT`. Total text blank → `NO_EXTRACTABLE_TEXT` (scanned PDF; OCR is out of scope). `limitations: ["tables_not_detected","layout_not_preserved"]`. |
| `MarkdownDocumentExtractor` | Decode as UTF-8 and parse with commonmark (GFM tables, front matter). The AST is kept as `nativeStructure` so Markdown is never flattened. |
| `TextDocumentExtractor` | BOM-aware UTF-8 strict decode, falling back to `windows-1252` with a warning. |

`DocumentExtractorRegistry` routes by `mime_type`, normalized (lowercase, parameters stripped).
`text/x-markdown` is treated as `text/markdown`. An unsupported type → `UNSUPPORTED_CONTENT_TYPE`.
An empty document → `NO_EXTRACTABLE_TEXT`.

**Tests (local):** PDFs are **generated in-test with PDFBox** (multi-page, with an outline) so there are
no binary fixtures. Small `.md`/`.txt` fixtures cover headings, lists, tables, code, BOM, and
Windows-1252. Also covers empty, encrypted, and unsupported inputs.

---

### Phase 5 — Normalization and structure detection

**Branch:** `feature/worker-normalization`

```text
ExtractedDocument → DocumentNormalizer → NormalizedDocument → DocumentStructureDetector → StructuredDocument
StructuredDocument(title, List<Section>, metadata)
Section(headingPath: List<String>, level, List<Block>)
Block = Heading | Paragraph | ListBlock | Table | CodeBlock   (sealed interface; each has pageStart/pageEnd, charStart/charEnd)
```

**Normalizer (pure functions, ordered):** Unicode NFC; CRLF→LF; strip control characters except
`\n\t`; ligature map (ﬁ, ﬂ, …); PDF line-break de-hyphenation `(\p{L})-\n(\p{Ll})`; collapse runs of
spaces; collapse 3+ newlines to 2. For PDFs, remove repeated page headers and footers (a line that
appears in the first or last 2 lines of more than 50% of pages). Code blocks are **never** whitespace
normalized.

**Structure detection, by source:**

- **Markdown:** walk the commonmark AST. Headings build `headingPath`; lists, tables, and fenced code map
  to blocks. Title comes from front matter, then the first H1, then the filename.
- **PDF:** sections come from the outline mapped to page ranges. Otherwise there's one section per
  document with page-tagged paragraphs. Font-size heading heuristics aren't used in v1; record
  `structure_source: "outline" | "none"`.
- **TXT:** paragraphs split on blank lines. Optional detection of setext/ALL-CAPS headings is flagged
  `heuristic`.

The `StructuredDocument` is serialized to JSON (Jackson) and stored at
`workspaces/{ws}/sources/{sv}/derived/structured-v1.json` as the EXTRACTION checkpoint. A `documents`
row is written (see §5).

**Tests (local):** table-driven normalizer tests, plus structure tests per format asserting section
paths, block types, and page spans.

---

### Phase 6 — Semantic chunking

**Branch:** `feature/worker-chunking`  ·  Dependency: `com.knuddels:jtokkit` (fast local token counting).

**Algorithm (`SemanticChunker`, strategy id `semantic-v1`):**

1. Iterate sections in order. Never pack across a top-level (H1/H2) section boundary.
2. Greedily pack consecutive blocks while `tokens ≤ maxTokens` (default **512**). Merge trailing
   fragments smaller than `minTokens` (default **64**) into the previous chunk of the same section.
3. Tables and code blocks are atomic. If one alone exceeds `maxTokens`, split on row or line boundaries,
   repeat the table header row in each part, and set `chunkType=TABLE|CODE`.
4. An oversized paragraph is split on sentence boundaries (`BreakIterator`), with `overlapTokens`
   (default **64**) applied **only** to intra-paragraph splits.
5. Each chunk carries `sectionPath`, `chunkType` (`PARAGRAPH|LIST|TABLE|CODE|MIXED`), `pageStart/End`,
   `charStart/End`, `tokenCount`, and `contentHash = sha256(normalizedText)`.
6. A deterministic id `UUID.nameUUIDFromBytes(sourceVersionId|strategy|chunkIndex)` is combined with the
   unique key `(source_version_id, chunking_strategy, chunk_index)`.

**Persistence:** in one transaction, `DELETE … WHERE source_version_id=? AND chunking_strategy=?` and
then batch-insert. This is safe because only the lease holder writes. On resume, if chunks already exist
for the strategy, chunking is skipped.

**Tests (local):** ordering, section-boundary respect, atomic table/code, oversized splits, overlap only
where intended, determinism (same input gives identical ids and hashes), and config changes.

---

### Phase 7 — Chunk enrichment

**Branch:** `feature/worker-enrichment`

- `AiTaskClient`: builds a `ChatClient` per task from `AiProperties.tasks[task]` and sets the model via
  **portable** `ChatOptions.builder().model(...)`. Nothing in `enrichment/` or `knowledge/` imports
  Ollama classes; the provider is selected in config only.
- Structured output: `chatClient.prompt().system(…).user(…).call().entity(ChunkEnrichment.class)` with
  `record ChunkEnrichment(@NotBlank @Size(max=600) String summary, @Size(min=1,max=12) List<String> keywords, @Size(max=5) List<String> hypotheticalQuestions)`
  and Jakarta Bean Validation.
- Prompts are versioned classpath resources (`prompts/enrichment/v1.st`). `PROMPT_VERSION="enrichment-v1"`
  is stored with every result alongside `model`.
- Resilience: Spring Retry (or Spring AI's retry template) handles transient errors with exponential
  backoff (3 tries). Malformed JSON gets **one** repair re-prompt. If it's still invalid, mark that chunk
  `enrichment_status='FAILED'` and continue (enrichment is non-fatal). The job fails as retryable only if
  more than `enrichment.max-failure-ratio` (default 0.2) of chunks fail.
- **Cost optimization — `ai_result_cache`:** the key is `sha256(task|model|promptVersion|contentHash)`.
  New versions of a source with unchanged chunks reuse results with zero LLM calls.
- Concurrency: a bounded `Semaphore` sized by `wikmind.ai.max-concurrency` (default 2; local Ollama is
  the bottleneck). Small adjacent chunks can be batched into one call (default off).
- Ollama tuning (config only): `num_ctx` ≥ 8192 and `keep_alive` so models stay resident.

**Tests (local):** a fake `ChatModel` returns canned JSON, malformed JSON, and empty output. Tests cover
validation, the repair path, the cache hit path, and failure-ratio logic.

---

### Phase 8 — Knowledge extraction

**Branch:** `feature/worker-knowledge`

- Call 1 (`extraction` task): per chunk, returns `{claims[], concepts[], entities[]}`. Every item needs an
  `evidenceQuote`.
- Call 2 (`relationship` task): per chunk, given the extracted entity and concept names, returns
  `relationships[] {subject, predicate, object, evidenceQuote, confidence}`. It's skipped when fewer than
  2 entities or concepts were found, which saves calls.
- `KnowledgeValidator` (deterministic, anti-hallucination):
  - `evidenceQuote` must be a whitespace-normalized, case-insensitive **substring of the chunk text**;
    otherwise the item is dropped.
  - Relationship endpoints must resolve to an entity or concept extracted from the same chunk.
  - `predicate` must be in a controlled vocabulary (`USES, PART_OF, DEPENDS_ON, IS_A, CREATED_BY,
    LOCATED_IN, RELATED_TO, …`) in UPPER_SNAKE_CASE; an unknown predicate maps to `RELATED_TO` with
    `raw_predicate` kept.
  - Confidence is clamped to [0,1], and entity types are limited to
    `PERSON|ORGANIZATION|PRODUCT|TECHNOLOGY|LOCATION|OTHER`.
  - Names are normalized (`lower`, trim, collapse whitespace) and deduplicated within the source version.
- Persist per chunk in one transaction with `ON CONFLICT DO NOTHING` on the natural keys, then set
  `document_chunks.knowledge_extracted_at`. A resume processes only chunks where that is `NULL`.
- Reuses `ai_result_cache`, the failure-ratio rule, and the model and prompt version tracking from
  Phase 7.
- Derived knowledge never touches `sources` or `source_versions` content (versioning invariant).

**Tests (local):** validator cases (fabricated quote rejected, dangling relationship rejected, predicate
mapping, dedup) and the service with a fake `ChatModel`.

---

### Phase 9 — Embedding generation

**Branch:** `feature/worker-embeddings`

```java
public interface EmbeddingService {
    List<EmbeddingResult> embed(List<String> texts);   // EmbeddingResult(float[] vector, String model, int dimensions)
}
```

- `SpringAiEmbeddingService` uses the Spring AI `EmbeddingModel` with
  `EmbeddingOptions.builder().model(cfg.model())`, batched by `embedding.batch-size` (default 32), with
  retry on transient errors.
- **Embedding input** is `sectionPath` + `summary` (if enriched) + chunk text, so the contextual header
  improves recall. Raw text is still stored separately. The `nomic-embed-text` model expects the
  `search_document:` prefix at ingest time (configurable `document-prefix`).
- `EmbeddingModelRegistry` upserts an `embedding_models(provider, model, dimensions)` row at startup.
  It **probes** dimensions with one embed call and fails fast if they differ from the configured
  `dimensions`. Every vector is checked again (`EMBEDDING_DIMENSION_MISMATCH`, non-retryable).
- **Skip unchanged:** embed only chunks with no row for the active model. Reuse vectors across versions
  by `content_hash` + model (copy rows from an earlier version instead of calling the model).
- Batch-insert with `com.pgvector:pgvector` (`PGvector`) through `JdbcTemplate.batchUpdate`, with
  `reWriteBatchedInserts=true` on the JDBC URL.
- Remove the unused `spring-ai-starter-vector-store-pgvector` from the worker (D8).

**Tests (local):** batching boundaries, dimension mismatch, skip-existing and reuse logic (fake
`EmbeddingModel`).

---

### Phase 10 — Knowledge persistence and indexing

**Branch:** `feature/knowledge-schema` (migrations; can be built in parallel with Phases 4–6 because the
other phases depend on it)

See §5 for the DDL. The `INDEXING` stage:

1. `UPDATE document_chunks SET search_vector = setweight(to_tsvector('english', array_to_string(section_path,' ')),'A') || setweight(to_tsvector('english', coalesce(summary,'') || ' ' || array_to_string(keywords,' ')),'B') || setweight(to_tsvector('english', content),'C') WHERE source_version_id = ?`.
   A stage-level update is used rather than a generated column because `array_to_string` isn't
   immutable, and it gives `INDEXING` a real, idempotent job.
2. Consistency checks: every chunk has an embedding for the active model, and knowledge was extracted or
   explicitly skipped. Then the job moves to `COMPLETED` and the source version to `READY`.

**Versioning invariant:** every derived table carries `source_version_id` (FK `ON DELETE CASCADE`
from `source_versions`) and `workspace_id` (denormalized for filtered retrieval). Version 2 output never
overwrites or deletes Version 1 rows. "Latest" is resolved at query time through
`sources.latest_version_id`.

**Tests (CI IT):** Flyway applies cleanly on `pgvector/pgvector:pg17`. Re-running a job twice leaves
identical row counts. Version 1 and Version 2 rows coexist. Sample FTS and vector queries return the
expected chunk.

---

### Phase 11 — End-to-end reliability and observability

**Branch:** `feature/pipeline-observability`

- **Metrics (Micrometer, via Actuator):**
  - `wikmind.jobs.claimed`, `.claim_rejected`, `.completed`, `.failed{errorCode}`, `.requeued`.
  - Timer `wikmind.stage.duration{stage}`; `wikmind.ai.calls{task,outcome}`; `wikmind.ai.cache.hits`.
  - `wikmind.embedding.batch.size`; consumer lag from Spring Kafka's built-in metrics.
- **Tracing:** `spring.kafka.template.observation-enabled=true` (service) and
  `spring.kafka.listener.observation-enabled=true` (worker) propagate trace context from upload to
  worker. The outbox payload doesn't carry headers, so add a `traceparent` field to the outbox row and
  set it as a Kafka header at publish time (optional; low cost).
- **Structured logs:** MDC keys `jobId, sourceVersionId, workspaceId, eventId, attempt, stage` on every
  log line. JSON console logging via Boot's structured logging (`logging.structured.format.console=ecs`).
- **Health:** Actuator `db`, `kafka`, and a custom `objectStorage` indicator, plus an AI readiness
  indicator (model reachable) excluded from liveness.
- **Operational SQL views** (optional migration): `v_processing_job_overview` lists counts by status and
  stage and the oldest queued job.
- **Chaos checks (CI IT):** the worker is killed mid-stage and the lease recovers, then the job completes.
  The broker restarts and a pending outbox row is delivered. An S3 outage is classified retryable and
  later completes.

---

### Phase 12 — Docker deployment and integration testing

**Branch:** `infra/dockerize-pipeline`

- **Dockerfiles** for `backend/service` and `backend/worker`, multi-stage:
  - Build stage: `eclipse-temurin:21-jdk`, Maven with a dependency-cache layer (`mvn -pl <module> -am`).
  - Runtime stage: `eclipse-temurin:21-jre`, Boot layered-jar extraction (`java -Djarmode=tools … extract --layers`),
    non-root user, `-XX:MaxRAMPercentage=75`, `HEALTHCHECK` on `/actuator/health/readiness`.
- **Compose** (`infrastructure/docker/compose.app.yaml`, included alongside the existing files):
  - `service`, `worker` (scalable: `deploy.replicas`), `ollama` (volume `ollama-models`), and a one-shot
    `ollama-init` that pulls `llama3.1` and `nomic-embed-text`.
  - Healthchecks on Postgres, Kafka, and SeaweedFS with `depends_on: condition: service_healthy`.
  - Services reach Kafka at `kafka:29092` (INTERNAL listener).
  - `.env.example` documents every variable; no secrets are committed.
- **Integration test suite** (`*IT.java`, failsafe, `@Testcontainers(disabledWithoutDocker = true)`):
  - Containers: `pgvector/pgvector:pg17`, `apache/kafka:4.0.0`, SeaweedFS `GenericContainer`.
  - **AI is replaced by deterministic fake `ChatModel`/`EmbeddingModel` beans** (test profile), so CI
    needs no Ollama and stays fast.
  - E2E: upload via the service API, wait for the outbox, worker consumption, and job `COMPLETED`, then
    assert documents, chunks, embeddings, knowledge, and `search_vector`. Duplicate publish of the same
    event leaves one processing run.
  - Optional nightly job with a real Ollama container (`ollama/ollama`) and small models.
- **CI** (`.github/workflows/backend.yml`, ubuntu runners have Docker): `mvn -B -f backend/pom.xml verify`
  with Maven cache, then build both images, then optionally a Trivy image scan.
- **Docs:** update [docker.md](../getting-started/docker.md), [backend.md](../getting-started/backend.md),
  the root README (Spring Boot 4.x, the worker, pgvector), and add ADRs for D1/D2/D3/D8.

---

## 5. Schema additions (service-owned Flyway)

| Migration | Contents |
|---|---|
| `V8__processing_job_lifecycle.sql` | Phase 2 (above) |
| `V9__documents_and_chunks.sql` | `CREATE EXTENSION IF NOT EXISTS vector;` plus the `documents` and `document_chunks` tables |
| `V10__embeddings.sql` | `embedding_models`, `chunk_embeddings`, and the HNSW index for the default model |
| `V11__knowledge.sql` | `knowledge_entities`, `knowledge_concepts`, `knowledge_claims`, `knowledge_mentions`, `knowledge_relationships` |
| `V12__ai_result_cache.sql` | `ai_result_cache` |

```sql
-- V9
CREATE TABLE documents (
    id                UUID PRIMARY KEY,
    source_version_id UUID NOT NULL UNIQUE REFERENCES source_versions(id) ON DELETE CASCADE,
    workspace_id      UUID NOT NULL,
    title             TEXT,
    content_type      VARCHAR(255) NOT NULL,
    page_count        INTEGER,
    char_count        INTEGER NOT NULL,
    structure_key     VARCHAR(1024) NOT NULL,          -- object-storage key of structured-v1.json
    parser            VARCHAR(100) NOT NULL,
    parser_version    VARCHAR(50)  NOT NULL,
    metadata          JSONB NOT NULL DEFAULT '{}',     -- limitations, warnings, structure_source
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE document_chunks (
    id                       UUID PRIMARY KEY,          -- deterministic
    document_id              UUID NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    source_version_id        UUID NOT NULL REFERENCES source_versions(id) ON DELETE CASCADE,
    workspace_id             UUID NOT NULL,
    chunking_strategy        VARCHAR(50) NOT NULL,
    chunk_index              INTEGER NOT NULL,
    chunk_type               VARCHAR(20) NOT NULL,
    section_path             TEXT[] NOT NULL DEFAULT '{}',
    content                  TEXT NOT NULL,
    content_hash             CHAR(64) NOT NULL,
    token_count              INTEGER NOT NULL,
    page_start               INTEGER, page_end INTEGER,
    char_start               INTEGER NOT NULL, char_end INTEGER NOT NULL,
    summary                  TEXT,
    keywords                 TEXT[],
    hypothetical_questions   JSONB,
    enrichment_status        VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    enrichment_model         VARCHAR(100),
    enrichment_prompt_version VARCHAR(50),
    enriched_at              TIMESTAMPTZ,
    knowledge_extracted_at   TIMESTAMPTZ,
    search_vector            TSVECTOR,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_chunk_version_strategy_index UNIQUE (source_version_id, chunking_strategy, chunk_index)
);
CREATE INDEX idx_chunks_workspace_version ON document_chunks (workspace_id, source_version_id);
CREATE INDEX idx_chunks_content_hash      ON document_chunks (content_hash);
CREATE INDEX idx_chunks_search_vector     ON document_chunks USING GIN (search_vector);

-- V10
CREATE TABLE embedding_models (
    id         UUID PRIMARY KEY,
    provider   VARCHAR(50)  NOT NULL,
    model      VARCHAR(200) NOT NULL,
    dimensions INTEGER      NOT NULL CHECK (dimensions > 0),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_embedding_model UNIQUE (provider, model, dimensions)
);
CREATE TABLE chunk_embeddings (
    chunk_id           UUID NOT NULL REFERENCES document_chunks(id) ON DELETE CASCADE,
    embedding_model_id UUID NOT NULL REFERENCES embedding_models(id),
    source_version_id  UUID NOT NULL REFERENCES source_versions(id) ON DELETE CASCADE,
    workspace_id       UUID NOT NULL,
    content_hash       CHAR(64) NOT NULL,
    embedding          VECTOR NOT NULL,                       -- untyped; dims enforced below
    dimensions         INTEGER NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (chunk_id, embedding_model_id),
    CONSTRAINT chk_embedding_dims CHECK (vector_dims(embedding) = dimensions)
);
CREATE INDEX idx_chunk_embeddings_ws_version ON chunk_embeddings (workspace_id, source_version_id);
-- One HNSW index PER embedding model (pgvector expression + partial index pattern).
-- Adding a new model = new migration with its own partial index; dims can never mix in one index.
-- CREATE INDEX idx_chunk_emb_hnsw_nomic768 ON chunk_embeddings
--   USING hnsw ((embedding::vector(768)) vector_cosine_ops) WHERE embedding_model_id = '<seeded uuid>';
```

`V10` seeds the default `embedding_models` row (`ollama`, `nomic-embed-text`, 768) with a fixed UUID so
the partial HNSW index can reference it.

`V11` (abbreviated) has these columns on every table: `id`, `source_version_id` (FK cascade),
`workspace_id`, `model`, `prompt_version`, `confidence NUMERIC(4,3)`, `created_at`.

- `knowledge_entities(name, normalized_name, entity_type, description)` with unique
  `(source_version_id, entity_type, normalized_name)`.
- `knowledge_concepts(name, normalized_name, description)` with unique
  `(source_version_id, normalized_name)`.
- `knowledge_claims(chunk_id FK, text, evidence_quote)`.
- `knowledge_mentions(chunk_id FK, subject_kind ENTITY|CONCEPT, subject_id, evidence_quote)` stores the
  supporting chunk references.
- `knowledge_relationships(subject_kind, subject_id, predicate, raw_predicate, object_kind, object_id,
  evidence_chunk_id FK, evidence_quote)` with indexes on `(workspace_id, source_version_id)` and
  `(subject_id)`, `(object_id)`.

`V12`: `ai_result_cache(cache_key CHAR(64) PK, task, model, prompt_version, result JSONB, created_at)`.

---

## 6. Worker configuration reference (additions)

```yaml
spring:
  flyway.enabled: false
  threads.virtual.enabled: true
  datasource.url: ${DB_URL}?reWriteBatchedInserts=true
  kafka:
    consumer:
      group-id: ${KAFKA_CONSUMER_GROUP:wikmind-worker}
      auto-offset-reset: earliest
      enable-auto-commit: false
      max-poll-records: 1
      properties.max.poll.interval.ms: ${WIKMIND_MAX_POLL_INTERVAL_MS:1800000}
    listener:
      ack-mode: record
      observation-enabled: true
storage: { endpoint: ${S3_ENDPOINT}, access-key: ${S3_ACCESS_KEY}, secret-key: ${S3_SECRET_KEY}, region: us-east-1, bucket: wikmind }
wikmind:
  processing:
    consumer-concurrency: 3
    max-attempts: 3
    backoff: { initial: 30s, multiplier: 4, max: 30m }
    lease-duration: 10m
    heartbeat-every-chunks: 20
    chunking: { strategy: semantic-v1, max-tokens: 512, min-tokens: 64, overlap-tokens: 64 }
    enrichment: { enabled: true, max-failure-ratio: 0.2 }
    knowledge:  { enabled: true, max-failure-ratio: 0.2 }
    embedding:  { batch-size: 32, dimensions: 768, document-prefix: "search_document: " }
  ai:
    max-concurrency: 2
    request-timeout: 120s
    tasks: …   # existing
```

---

## 7. Testing strategy (Docker not available locally)

| Layer | Runs | Tooling | Covers |
|---|---|---|---|
| Unit | **Locally** (`mvnw -f backend/pom.xml test`) and in CI | JUnit 5, AssertJ, Mockito, fake `ChatModel`/`EmbeddingModel` | Extractors (in-test generated PDFs), normalizer, structure, chunker, validators, retry policy, outcome routing |
| Slice | Locally | `@JsonTest`, plain Spring context without DataSource | Event (de)serialization compatibility between service producer and worker consumer |
| Integration | **CI only** (skipped locally via `disabledWithoutDocker`) | Testcontainers (`pgvector/pgvector:pg17`, `apache/kafka:4.0.0`, SeaweedFS), failsafe `*IT.java` | Claim races, migrations, JDBC SQL, pgvector/FTS, storage round-trip, E2E flow, recovery |
| Manual smoke | Any machine with Docker | `docker compose -f compose.yaml -f compose.kafka.yaml -f compose.storage.yaml -f compose.app.yaml up` | Real Ollama end-to-end |

Rule: SQL-heavy repositories get **at least one IT each**, because unit-mocking SQL gives false confidence.
Local verification for those PRs is compile + unit tests, and the PR is merged only when CI is green.

---

## 8. Delivery sequence and dependencies

```text
0.5 foundation ─┬─► 1 consumer ─► 2 lifecycle ─► 3 storage ─► 4 extraction ─► 5 normalization ─► 6 chunking ─┬─► 7 enrichment ─► 8 knowledge ─┐
                │                                                                                          └─► 9 embeddings ───────────────┤
                └─► 10 schema (V9–V12, parallel) ───────────────────────────────────────────────────────────────────────────────────────────┴─► 10 INDEXING stage ─► 11 observability ─► 12 docker/CI
```

Recommended: land the **CI workflow skeleton (from Phase 12) together with Phase 0.5**, so every
subsequent PR runs Testcontainers ITs even though Docker is unavailable locally.

| PR | Approx. size | Locally verifiable |
|---|---|---|
| 0.5 Foundation + CI skeleton | M | ✅ build + unit |
| 1 Consumer | S | ✅ unit; IT in CI |
| 2 Lifecycle | M | ✅ unit; claim race IT in CI |
| 3 Storage | S | ✅ unit; IT in CI |
| 4 Extraction | M | ✅ fully |
| 5 Normalization/structure | M | ✅ fully |
| 6 Chunking | M | ✅ fully |
| 10a Schema V9–V12 | S | ⚠️ CI only |
| 7 Enrichment | M | ✅ with fakes |
| 8 Knowledge | M | ✅ with fakes |
| 9 Embeddings | S | ✅ with fakes; pgvector IT in CI |
| 10b INDEXING stage | S | ⚠️ CI only |
| 11 Observability | S | ✅ unit; chaos ITs in CI |
| 12 Docker/compose/E2E | M | ⚠️ CI only |

---

## 9. Risks and mitigations

| # | Risk | Mitigation |
|---|------|-----------|
| R1 | Long LLM stages exceed `max.poll.interval.ms`, causing a rebalance and redelivery. | `max-poll-records=1` and a generous interval. The claim with `attempt_count` match plus lease makes redelivery harmless. If jobs routinely exceed about 20 min, switch to claim-then-ack with async execution. The lease and recovery scheduler already make that safe; it's a config-level change, not a redesign. |
| R2 | Local Ollama throughput makes per-chunk enrichment and extraction slow. | Content-hash cache, bounded concurrency, skip relationships when fewer than 2 nodes, optional batching of small chunks, and enable flags per stage. |
| R3 | An embedding model change mixes dimensions. | Untyped `vector` + `CHECK(vector_dims = dimensions)` + per-model partial HNSW index + startup probe. |
| R4 | LLM hallucinated knowledge. | Verbatim-evidence substring validation, controlled predicate vocabulary, confidence stored, and the source remains the evidence. |
| R5 | Moving classes to `common` breaks the service. | Pure move with import updates in a dedicated PR (0.5), and no behavior change. |
| R6 | ITs never run because Docker isn't available locally. | CI is mandatory from PR 0.5, and branch protection requires the `backend` check. |
| R7 | Scanned PDFs produce no text. | Explicit `NO_EXTRACTABLE_TEXT` failure code, visible in the UI; OCR is a future phase. |
