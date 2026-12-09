import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useTagLookup } from "@/features/expertise/api/use-tag-lookup";

vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: { tagLookup: vi.fn() },
}));

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";

const gateway = vi.mocked(httpExpertiseGateway);

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

describe("useTagLookup", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("never calls the gateway for blank text", async () => {
    // when
    const { result } = renderHook(() => useTagLookup("eng", "   "), {
      wrapper,
    });
    await new Promise((resolve) => setTimeout(resolve, 300));

    // then
    expect(gateway.tagLookup).not.toHaveBeenCalled();
    expect(result.current.matches).toEqual([]);
  });

  it("looks up typed text once after the debounce", async () => {
    // given
    gateway.tagLookup.mockResolvedValue({ matches: ["kafka"], exists: false });

    // when
    const { result } = renderHook(() => useTagLookup("eng", "kaf"), {
      wrapper,
    });

    // then
    await waitFor(() => expect(result.current.matches).toEqual(["kafka"]));
    expect(gateway.tagLookup).toHaveBeenCalledTimes(1);
    expect(gateway.tagLookup).toHaveBeenCalledWith("eng", "kaf");
  });

  it("shows no rows of the previous text while the new text is unanswered", async () => {
    // given
    gateway.tagLookup.mockImplementation((_slug, q) =>
      q === "kaf"
        ? Promise.resolve({ matches: ["kafka"], exists: false })
        : new Promise(() => undefined),
    );
    const { result, rerender } = renderHook(
      ({ text }) => useTagLookup("eng", text),
      { wrapper, initialProps: { text: "kaf" } },
    );
    await waitFor(() => expect(result.current.matches).toEqual(["kafka"]));

    // when
    rerender({ text: "rus" });

    // then
    await waitFor(() =>
      expect(gateway.tagLookup).toHaveBeenCalledWith("eng", "rus"),
    );
    expect(result.current.matches).toEqual([]);
  });
  it("keeps the previous rows that still match while the new text is unanswered", async () => {
    // given
    gateway.tagLookup.mockImplementation((_slug, q) =>
      q === "kaf"
        ? Promise.resolve({
            matches: ["kafka", "kafka-streams", "akka"],
            exists: false,
          })
        : new Promise(() => undefined),
    );
    const { result, rerender } = renderHook(
      ({ text }) => useTagLookup("eng", text),
      { wrapper, initialProps: { text: "kaf" } },
    );
    await waitFor(() => expect(result.current.matches).toHaveLength(3));

    // when
    rerender({ text: "Kafka S" });

    // then
    expect(result.current.matches).toEqual(["kafka-streams"]);
    await waitFor(() =>
      expect(gateway.tagLookup).toHaveBeenCalledWith("eng", "Kafka S"),
    );
    expect(result.current.matches).toEqual(["kafka-streams"]);
  });
});
