import { act, render, screen } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { ErrorPanel, ProcessingTimeline, RetryPanel } from "./SourceDetail";

afterEach(() => vi.useRealTimers());

test("renders each processing timeline state", () => {
  render(<ProcessingTimeline stages={[
    { stage: "EXTRACTION", state: "DONE" }, { stage: "CHUNKING", state: "ACTIVE" },
    { stage: "EMBEDDING", state: "FAILED" }, { stage: "KNOWLEDGE_GRAPH", state: "PENDING" },
    { stage: "INDEXING", state: "PENDING" },
  ]} />);
  expect(screen.getByLabelText("Processing timeline")).toHaveTextContent("DONE");
  expect(screen.getByText("EMBEDDING").parentElement).toHaveClass("stage-failed");
});

test("explains a failed job and exposes technical details", () => {
  render(<ErrorPanel errorCode="EXTRACTION_FAILED" errorMessage="parser failed" />);
  expect(screen.getByRole("alert")).toHaveTextContent("converted to readable text");
  expect(screen.getByText("Technical details")).toBeInTheDocument();
});

test("counts down to a queued retry", () => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date("2026-01-01T00:00:00Z"));
  render(<RetryPanel nextAttemptAt="2026-01-01T00:00:05Z" />);
  expect(screen.getByRole("status")).toHaveTextContent("5s");
  act(() => vi.advanceTimersByTime(2000));
  expect(screen.getByRole("status")).toHaveTextContent("3s");
});
