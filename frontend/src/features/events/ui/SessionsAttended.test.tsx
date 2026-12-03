import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useAttendedSessions } from "@/features/events/api/use-attended-sessions";
import type { AttendedSession } from "@/features/events/domain/attended-session";
import { SessionsAttended } from "@/features/events/ui/SessionsAttended";

vi.mock("@/features/events/api/use-attended-sessions");

const RUST: AttendedSession = {
  sessionId: 41,
  communitySlug: "rust-guild",
  communityName: "Rust Guild",
  title: "Ownership in practice",
  scheduledAt: "2026-09-15T12:00:00Z",
};

const fetchNextPage = vi.fn();

function attended(
  content: AttendedSession[],
  rest: Record<string, unknown> = {},
) {
  vi.mocked(useAttendedSessions).mockReturnValue({
    data: { pages: [{ content, totalElements: content.length }] },
    errorUpdateCount: 0,
    hasNextPage: false,
    isFetchingNextPage: false,
    fetchNextPage,
    ...rest,
  } as never);
}

function Host({
  retryShownElsewhere,
}: Readonly<{ retryShownElsewhere: boolean }>) {
  return (
    <SessionsAttended
      attended={useAttendedSessions(useParams().slug)}
      retryShownElsewhere={retryShownElsewhere}
    />
  );
}

function renderAt(path: string, retryShownElsewhere = false) {
  const host = <Host retryShownElsewhere={retryShownElsewhere} />;
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/me/impact" element={host} />
        <Route path="/communities/:slug/me/impact" element={host} />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(() => vi.clearAllMocks());

describe("SessionsAttended", () => {
  it("lists every attended session with its community on the global page", () => {
    // given
    attended([RUST]);

    // when
    renderAt("/me/impact");

    // then
    expect(
      screen.getByRole("heading", { name: /^Sessions attended\s*1$/ }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "Ownership in practice" }),
    ).toHaveAttribute("href", "/communities/rust-guild/sessions/41");
    expect(screen.getByText("Rust Guild · 15 Sep 2026")).toBeInTheDocument();
  });

  it("reads the page's own community and leaves its name off", () => {
    // given
    attended([RUST]);

    // when
    renderAt("/communities/rust-guild/me/impact");

    // then
    expect(useAttendedSessions).toHaveBeenCalledWith("rust-guild");
    expect(screen.getByText("15 Sep 2026")).toBeInTheDocument();
  });

  it("shows nothing when no session was attended", () => {
    // given
    attended([]);

    // when
    renderAt("/me/impact");

    // then
    expect(screen.queryByRole("heading")).toBeNull();
  });

  it("says the read failed rather than showing nothing", () => {
    // given
    attended([], {
      data: undefined,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
    });

    // when
    renderAt("/me/impact");

    // then
    expect(
      screen.getByText("Could not load the sessions attended."),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Try again" })).toBeVisible();
  });

  it("offers no second Try again when the screen already shows one", () => {
    // given
    attended([], {
      data: undefined,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
    });

    // when
    renderAt("/me/impact", true);

    // then
    expect(
      screen.getByText("Could not load the sessions attended."),
    ).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Try again" })).toBeNull();
  });

  it("loads the next page on Show more", async () => {
    // given
    const user = userEvent.setup();
    attended([RUST], { hasNextPage: true });
    renderAt("/me/impact");

    // when
    await user.click(screen.getByRole("button", { name: "Show more" }));

    // then
    expect(fetchNextPage).toHaveBeenCalledOnce();
  });
});
