# ADR-009: Shared backend contracts in common

Accepted.

Events, topic names, processing enums, and object-storage contracts live in `backend/common`.
Service and worker depend on the same artifacts, preventing independent wire-contract drift while
keeping application-specific persistence in each deployable.
