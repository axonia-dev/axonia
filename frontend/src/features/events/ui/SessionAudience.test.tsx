import { render, screen, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import type { SessionAudience as Audience } from "@/features/events/domain/audience";
import { SessionAudience } from "@/features/events/ui/SessionAudience";
import { aScheduledSession } from "@/test/session-fixture";

vi.mock("@/features/identity/api/use-users", () => ({
  useUsers: (ids: string[]) => ({
    data: Object.fromEntries(
      ids.map((id) => [
        id,
        { id, displayName: id, avatarUrl: `https://img/${id}.png` },
      ]),
    ),
  }),
}));

function heldWith(audience: Audience) {
  return aScheduledSession({ status: "HELD", audience });
}

const NAMED: Audience = {
  recorded: true,
  attendedCount: 4,
  selfAttended: false,
  people: [
    { userId: "ada", name: "Ada Lovelace" },
    { userId: "cy", name: "Cy Twombly" },
  ],
  guests: 2,
};

describe("SessionAudience", () => {
  it("names the people present and counts the guests", () => {
    // when
    render(<SessionAudience session={heldWith(NAMED)} />);

    // then
    const audience = within(screen.getByRole("region", { name: "Audience" }));
    expect(audience.getByText("Ada Lovelace")).toBeInTheDocument();
    expect(audience.getByText("Cy Twombly")).toBeInTheDocument();
    expect(audience.getByText("2 guests")).toBeInTheDocument();
  });

  it("shows each person's avatar from the directory", () => {
    // when
    const { container } = render(<SessionAudience session={heldWith(NAMED)} />);

    // then
    expect(
      container.querySelector('img[src="https://img/ada.png"]'),
    ).toBeInTheDocument();
  });

  it("names nobody to a reader the server gave the count alone", () => {
    // when
    render(
      <SessionAudience
        session={heldWith({ ...NAMED, people: null, guests: null })}
      />,
    );

    // then
    expect(screen.queryByRole("region", { name: "Audience" })).toBeNull();
  });

  it("says nothing before an audience is recorded", () => {
    // when
    render(
      <SessionAudience
        session={heldWith({
          recorded: false,
          attendedCount: null,
          selfAttended: false,
          people: null,
          guests: null,
        })}
      />,
    );

    // then
    expect(screen.queryByRole("region", { name: "Audience" })).toBeNull();
  });
});
