export function isActiveStatus(status?: string) {
  return status === "PENDING" || status === "UPLOADED" || status === "PROCESSING";
}

export function pollingInterval(status: string | undefined, dataUpdatedAt: number, now = Date.now()) {
  if (!isActiveStatus(status)) return false;
  return dataUpdatedAt > 0 && now - dataUpdatedAt >= 60_000 ? 10_000 : 3_000;
}
