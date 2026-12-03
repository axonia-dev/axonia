import { renderHook, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { useGoing } from "@/features/events/api/use-going";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/events/adapters/http-events-gateway", () => ({
  httpEventsGateway: { listAttendance: vi.fn() },
}));

const gateway = vi.mocked(httpEventsGateway);

beforeEach(() => vi.clearAllMocks());

describe("useGoing", () => {
  it("reads the ids of the people who said they would go", async () => {
    // given
    gateway.listAttendance.mockResolvedValue({
      content: [
        { id: 1, sessionId: 10, userId: "ada", createdAt: "x" },
        { id: 2, sessionId: 10, userId: "cy", createdAt: "x" },
      ],
      totalElements: 2,
      totalPages: 1,
      number: 0,
      size: 100,
    });

    // when
    const { result } = renderHook(() => useGoing(10), inQueryClient());

    // then
    await waitFor(() => expect(result.current.data).toEqual(["ada", "cy"]));
    expect(gateway.listAttendance).toHaveBeenCalledWith(10, {
      page: 0,
      size: 100,
    });
  });

  it("reads every page of a long list", async () => {
    // given
    gateway.listAttendance.mockImplementation((_, { page = 0 }) =>
      Promise.resolve({
        content: [
          { id: page, sessionId: 10, userId: `person-${page}`, createdAt: "x" },
        ],
        totalElements: 3,
        totalPages: 3,
        number: page,
        size: 100,
      }),
    );

    // when
    const { result } = renderHook(() => useGoing(10), inQueryClient());

    // then
    await waitFor(() =>
      expect(result.current.data).toEqual(["person-0", "person-1", "person-2"]),
    );
    expect(gateway.listAttendance).toHaveBeenCalledTimes(3);
  });
});
