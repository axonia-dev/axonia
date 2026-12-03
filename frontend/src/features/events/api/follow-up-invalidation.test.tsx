import { QueryClient } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { attendedKeys } from "@/features/events/api/query-keys";
import { useRecordFollowUp } from "@/features/events/api/use-session";
import { healthKeys } from "@/features/health/api/query-keys";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/events/adapters/http-events-gateway", () => ({
  httpEventsGateway: { recordFollowUp: vi.fn() },
}));

describe("useRecordFollowUp and the audience it may carry", () => {
  it("invalidates the attended sessions and the community's health", async () => {
    // given
    vi.mocked(httpEventsGateway.recordFollowUp).mockResolvedValue({
      id: 7,
    } as never);
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const invalidateSpy = vi.spyOn(client, "invalidateQueries");
    const { result } = renderHook(
      () => useRecordFollowUp("guild", 7),
      inQueryClient(client),
    );

    // when
    result.current.mutate({
      notes: "",
      recordingUrl: "",
      audience: { people: ["ada"], guests: 0 },
    });

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(invalidateSpy).toHaveBeenCalledWith({
      queryKey: attendedKeys.all,
    });
    expect(invalidateSpy).toHaveBeenCalledWith({
      queryKey: [...healthKeys.all, "guild"],
    });
  });
});
