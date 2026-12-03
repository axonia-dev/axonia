import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useCommunity } from "@/features/community/api/use-communities";
import { useAttendedSessions } from "@/features/events/api/use-attended-sessions";
import { useMe } from "@/features/identity/api/use-me";
import { useMyWords } from "@/features/mentoring/api/use-mentoring";
import {
  useMarkImpactSeen,
  useNewLoves,
} from "@/features/recognition/api/use-new-loves";
import { useMyContributions } from "@/features/recognition/api/use-recognition";
import { MyImpactView } from "@/features/recognition/ui/MyImpactView";

vi.mock("@/features/recognition/api/use-recognition", () => ({
  useMyContributions: vi.fn(),
}));
vi.mock("@/features/recognition/api/use-new-loves", () => ({
  useNewLoves: vi.fn(),
  useMarkImpactSeen: vi.fn(),
}));
vi.mock("@/features/events/api/use-attended-sessions", () => ({
  useAttendedSessions: vi.fn(),
}));
vi.mock("@/features/mentoring/api/use-mentoring", () => ({
  useMyWords: vi.fn(),
  useOpenWords: vi.fn(() => ({ mutate: vi.fn() })),
}));
vi.mock("@/features/identity/api/use-me", () => ({ useMe: vi.fn() }));
vi.mock("@/features/community/api/use-communities", () => ({
  useCommunity: vi.fn(),
}));

function failed(refetch: () => Promise<unknown>) {
  return {
    data: undefined,
    isLoading: false,
    isError: true,
    errorUpdateCount: 1,
    isFetching: false,
    refetch,
  } as never;
}

function view() {
  render(
    <MemoryRouter>
      <MyImpactView />
    </MemoryRouter>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(useMe).mockReturnValue({
    data: { id: "u1", displayName: "Gabriel Dinant" },
  } as never);
  vi.mocked(useNewLoves).mockReturnValue({ data: undefined } as never);
  vi.mocked(useMarkImpactSeen).mockReturnValue({ mutate: vi.fn() } as never);
  vi.mocked(useCommunity).mockReturnValue({ data: undefined } as never);
  vi.mocked(useMyWords).mockReturnValue({ data: [] } as never);
});

describe("MyImpactView when its reads fail", () => {
  it("offers one Try again that asks again for every failed read", async () => {
    // given
    const user = userEvent.setup();
    const contributions = vi.fn(() => Promise.resolve());
    const attended = vi.fn(() => Promise.resolve());
    vi.mocked(useMyContributions).mockReturnValue(failed(contributions));
    vi.mocked(useAttendedSessions).mockReturnValue(failed(attended));
    view();

    // when
    const retries = screen.getAllByRole("button", { name: "Try again" });
    await user.click(retries[0] as HTMLElement);

    // then
    expect(retries).toHaveLength(1);
    expect(
      screen.getByText("Could not load the sessions attended."),
    ).toBeInTheDocument();
    expect(contributions).toHaveBeenCalledOnce();
    expect(attended).toHaveBeenCalledOnce();
  });
});
