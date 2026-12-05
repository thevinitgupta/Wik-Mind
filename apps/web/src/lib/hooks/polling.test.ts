import { describe, expect, test } from "vitest";
import { pollingInterval } from "./polling";

describe("pollingInterval", () => {
  test("starts at three seconds for active ingestion states", () => {
    expect(pollingInterval("UPLOADED", 0, 1_000)).toBe(3_000);
    expect(pollingInterval("PROCESSING", 0, 61_000)).toBe(3_000);
  });
  test("backs off after a minute and stops on terminal states", () => {
    expect(pollingInterval("PROCESSING", 1_000, 61_000)).toBe(10_000);
    expect(pollingInterval("READY", 1_000, 61_000)).toBe(false);
    expect(pollingInterval("FAILED", 1_000, 61_000)).toBe(false);
  });
});
