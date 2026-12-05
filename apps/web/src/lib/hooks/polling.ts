import type { Query } from "@tanstack/react-query";

export function isActiveStatus(status?: string) {
  return status === "PENDING" || status === "UPLOADED" || status === "PROCESSING";
}

export function adaptivePolling(query: Query<unknown, Error, unknown, readonly unknown[]>, status: (data: unknown) => string | undefined) {
  if (!isActiveStatus(status(query.state.data))) return false;
  return query.state.dataUpdatedAt > 0 && Date.now() - query.state.dataUpdatedAt >= 60_000 ? 10_000 : 3_000;
}
