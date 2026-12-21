import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";

import { httpInstallationVersionGateway } from "@/selfhosted/features/installation-version/adapters/http-installation-version-gateway";
import {
  useInstallationVersion,
  useServedBuild,
} from "@/selfhosted/features/installation-version/api/use-installation-version";
import { CURRENT } from "@/selfhosted/features/installation-version/domain/installation-version.test-helpers";

vi.mock(
  "@/selfhosted/features/installation-version/adapters/http-installation-version-gateway",
  () => ({
    httpInstallationVersionGateway: {
      read: vi.fn(),
      servedBuild: vi.fn(),
    },
  }),
);

const gateway = vi.mocked(httpInstallationVersionGateway);

const HOUR_MS = 60 * 60 * 1000;

function harness() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  function wrapper({ children }: Readonly<{ children: ReactNode }>) {
    return (
      <QueryClientProvider client={client}>{children}</QueryClientProvider>
    );
  }
  return { wrapper };
}

describe("useInstallationVersion", () => {
  it("stays fresh for an hour", async () => {
    // given
    vi.useFakeTimers({ toFake: ["Date"] });
    gateway.read.mockResolvedValue(CURRENT);
    const { wrapper } = harness();
    const first = renderHook(() => useInstallationVersion(), { wrapper });
    await waitFor(() => expect(first.result.current.data).toEqual(CURRENT));
    first.unmount();

    // when
    vi.setSystemTime(Date.now() + HOUR_MS - 1000);
    renderHook(() => useInstallationVersion(), { wrapper }).unmount();
    const readsWithinTheHour = gateway.read.mock.calls.length;
    vi.setSystemTime(Date.now() + 2000);
    renderHook(() => useInstallationVersion(), { wrapper });

    // then
    expect(readsWithinTheHour).toBe(1);
    await waitFor(() => expect(gateway.read).toHaveBeenCalledTimes(2));
    vi.useRealTimers();
  });
});

describe("useServedBuild", () => {
  it("asks the edge only once enabled", async () => {
    // given
    gateway.servedBuild.mockResolvedValue({ version: "0.9.1" });
    const { wrapper } = harness();

    // when
    const { result, rerender } = renderHook(
      ({ enabled }) => useServedBuild(enabled),
      { wrapper, initialProps: { enabled: false } },
    );
    const askedWhileDisabled = gateway.servedBuild.mock.calls.length;
    rerender({ enabled: true });

    // then
    expect(askedWhileDisabled).toBe(0);
    await waitFor(() =>
      expect(result.current.data).toEqual({ version: "0.9.1" }),
    );
  });
});
