import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { sessionKeys } from "@/features/events/api/query-keys";
import {
  useSendToRoom,
  useSessionRooms,
} from "@/features/events/api/use-session-rooms";
import type { SessionRoom } from "@/features/events/domain/session-room";
import { ApiError } from "@/lib/api-client";

vi.mock("@/features/events/adapters/http-events-gateway", () => ({
  httpEventsGateway: { listSessionRooms: vi.fn(), sendToRoom: vi.fn() },
}));

const gateway = vi.mocked(httpEventsGateway);

const SEND_NOW: SessionRoom = {
  id: 5,
  name: "Design guild",
  state: "SEND_NOW",
  sentAt: null,
};
const SENDING: SessionRoom = { ...SEND_NOW, state: "SENDING" };

let client: QueryClient;

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  vi.clearAllMocks();
  client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
});

describe("useSessionRooms", () => {
  it("doesNotFetchWhileDisabled", () => {
    renderHook(() => useSessionRooms("guild", 10, "session_wrap_up", false), {
      wrapper,
    });
    expect(gateway.listSessionRooms).not.toHaveBeenCalled();
  });

  it("reads the rooms once enabled", async () => {
    gateway.listSessionRooms.mockResolvedValue([SEND_NOW]);
    const { result } = renderHook(
      () => useSessionRooms("guild", 10, "session_wrap_up", true),
      { wrapper },
    );
    await waitFor(() => expect(result.current.data).toEqual([SEND_NOW]));
    expect(gateway.listSessionRooms).toHaveBeenCalledWith(
      "guild",
      10,
      "session_wrap_up",
    );
  });
});

describe("useSendToRoom", () => {
  it("sendWritesTheReturnedRooms", async () => {
    gateway.sendToRoom.mockResolvedValue([SENDING]);
    const { result } = renderHook(
      () => useSendToRoom("guild", 10, "session_wrap_up"),
      { wrapper },
    );
    await act(() => result.current.mutateAsync(5));
    expect(gateway.sendToRoom).toHaveBeenCalledWith(
      "guild",
      10,
      "session_wrap_up",
      5,
    );
    expect(
      client.getQueryData(sessionKeys.rooms(10, "session_wrap_up")),
    ).toEqual([SENDING]);
  });

  it("conflictRefetchesInsteadOfThrowing", async () => {
    gateway.sendToRoom.mockRejectedValue(
      new ApiError(409, "Conflict", "ALREADY_SENT"),
    );
    const invalidate = vi.spyOn(client, "invalidateQueries");
    const { result } = renderHook(
      () => useSendToRoom("guild", 10, "session_wrap_up"),
      { wrapper },
    );
    await act(() => result.current.mutateAsync(5));
    expect(invalidate).toHaveBeenCalledWith({
      queryKey: sessionKeys.rooms(10, "session_wrap_up"),
    });
    expect(result.current.isError).toBe(false);
  });

  it("refreshes the rooms and still raises a 404", async () => {
    gateway.sendToRoom.mockRejectedValue(new ApiError(404, "Not found"));
    const invalidate = vi.spyOn(client, "invalidateQueries");
    const { result } = renderHook(
      () => useSendToRoom("guild", 10, "session_wrap_up"),
      { wrapper },
    );
    await act(async () => {
      await expect(result.current.mutateAsync(5)).rejects.toThrow("Not found");
    });
    expect(invalidate).toHaveBeenCalledWith({
      queryKey: sessionKeys.rooms(10, "session_wrap_up"),
    });
  });

  it("raises any other failure", async () => {
    gateway.sendToRoom.mockRejectedValue(new ApiError(500, "Boom"));
    const { result } = renderHook(
      () => useSendToRoom("guild", 10, "session_wrap_up"),
      { wrapper },
    );
    await act(async () => {
      await expect(result.current.mutateAsync(5)).rejects.toThrow("Boom");
    });
  });
});
