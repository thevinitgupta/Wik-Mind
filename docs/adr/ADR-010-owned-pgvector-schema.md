# ADR-010: Own the pgvector schema

Accepted.

WikMind owns model, dimensions, provenance, workspace, and source-version constraints in explicit
pgvector tables. This supports multiple embedding models, version coexistence, filtered retrieval, and
model-specific partial HNSW indexes; it avoids tying persistence invariants to a generic vector-store
adapter.
