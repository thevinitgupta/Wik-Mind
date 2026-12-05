# Search performance notes

The indexed-search targets for 50,000 chunks are:

- Full-text keyword search: p95 below 300 ms.
- Hybrid search: p95 below 600 ms.

Backend integration tests should record `EXPLAIN (ANALYZE, BUFFERS)` for both the
`idx_chunks_search_vector` GIN path and the partial
`idx_chunk_emb_hnsw_nomic768` vector path. CI runs those checks when Docker is
available; local Docker-free validation can only verify the frontend against
mocked API responses. Re-measure after significant corpus, index, or ranking
changes and attach the plan, row count, execution time, and environment.
