import { renderHook, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { useAttendedSessions } from "@/features/events/api/use-attended-sessions";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/events/adapters/http-events-gateway", () => ({
  httpEventsGateway: { listAttendedSessions: vi.fn() },
}));

const gateway = vi.mocked(httpEventsGateway);

function pageOf(totalElements: number) {
  return { content: [], totalElements, totalPages: 1, number: 0, size: 20 };
}

beforeEach(() => vi.clearAllMocks());

describe("useAttendedSessions", () => {
  it("reads one community's attended sessions from the first page", async () => {
    // given
    gateway.listAttendedSessions.mockResolvedValue(pageOf(0));

    // when
    const { result } = renderHook(
      () => useAttendedSessions("rust-guild"),
      inQueryClient(),
    );

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.listAttendedSessions).toHaveBeenCalledWith({
      community: "rust-guild",
      page: 0,
      size: 20,
    });
  });

  it("reads across the Organization without a community", async () => {
    // given
    gateway.listAttendedSessions.mockResolvedValue(pageOf(0));

    // when
    const { result } = renderHook(
      () => useAttendedSessions(undefined),
      inQueryClient(),
    );

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.listAttendedSessions).toHaveBeenCalledWith({
      page: 0,
      size: 20,
    });
  });

  it("offers a next page while more sessions remain", async () => {
    // given
    gateway.listAttendedSessions.mockResolvedValue(pageOf(21));

    // when
    const { result } = renderHook(
      () => useAttendedSessions(undefined),
      inQueryClient(),
    );

    // then
    await waitFor(() => expect(result.current.hasNextPage).toBe(true));
  });
});
