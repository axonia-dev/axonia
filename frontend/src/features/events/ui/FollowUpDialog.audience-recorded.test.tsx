import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useActionItems } from "@/features/events/api/use-action-items";
import { useGoing } from "@/features/events/api/use-going";
import { useRecordFollowUp } from "@/features/events/api/use-session";
import type { SessionAudience } from "@/features/events/domain/audience";
import type { FollowUpInput } from "@/features/events/domain/events-gateway";
import { FollowUpDialog } from "@/features/events/ui/FollowUpDialog";
import { aScheduledSession, aSection, aSlot } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-session");
vi.mock("@/features/events/api/use-action-items");
vi.mock("@/features/events/api/use-going");
vi.mock("@/features/identity/api/use-users", () => ({
  useUsers: (ids: string[]) => ({
    data: Object.fromEntries(
      ids.map((id) => [id, { id, displayName: `Name of ${id}` }]),
    ),
  }),
}));
vi.mock("@/features/events/ui/PeoplePickerPopover", () => ({
  PeoplePickerPanel: ({
    onPickOther,
    onClose,
  }: {
    onPickOther: (userId: string) => Promise<boolean>;
    onClose: () => void;
  }) => (
    <button type="button" onClick={() => void onPickOther("dee").then(onClose)}>
      Pick dee
    </button>
  ),
}));

const record =
  vi.fn<(input: FollowUpInput, options: { onSuccess: () => void }) => void>();

const RECORDED: SessionAudience = {
  recorded: true,
  attendedCount: 3,
  selfAttended: false,
  people: [
    { userId: "ada", name: "Ada" },
    { userId: "bo", name: "Bo" },
  ],
  guests: 1,
};

beforeEach(() => {
  record.mockReset();
  vi.mocked(useRecordFollowUp).mockReturnValue({
    mutate: record,
    isPending: false,
    error: null,
  } as unknown as ReturnType<typeof useRecordFollowUp>);
  vi.mocked(useActionItems).mockReturnValue({
    data: { content: [] },
    isPending: false,
    isError: false,
  } as never);
  vi.mocked(useGoing).mockReturnValue({
    data: ["cy"],
    isPending: false,
    isError: false,
  } as never);
});

function renderDialog(audience: SessionAudience, presenters = ["ada"]) {
  const session = aScheduledSession({
    status: "HELD",
    audience,
    sections: [aSection({ slots: [aSlot({ presenterUserIds: presenters })] })],
  });
  render(
    <FollowUpDialog
      slug="platform-guild"
      session={session}
      isOpen
      onOpenChange={vi.fn()}
    />,
  );
}

function audienceSection() {
  return within(screen.getByRole("region", { name: "Audience" }));
}

function savedInput(): FollowUpInput | undefined {
  return record.mock.calls[0]?.[0];
}

describe("FollowUpDialog recorded audience", () => {
  it("marks a presenter as such and offers no way to remove them", () => {
    // when
    renderDialog(RECORDED);

    // then
    const presenter = audienceSection()
      .getByText("Name of ada")
      .closest("li") as HTMLElement;
    expect(within(presenter).getByText("Presenter")).toBeInTheDocument();
    expect(within(presenter).queryByRole("button")).toBeNull();
    expect(
      audienceSection().getByRole("button", { name: "Remove Name of bo" }),
    ).toBeInTheDocument();
  });

  it("counts a presenter the stored audience does not hold yet", () => {
    // when
    renderDialog(RECORDED, ["ada", "eve"]);

    // then
    expect(audienceSection().getByText("Name of eve")).toBeInTheDocument();
    expect(audienceSection().getByText("4 attended")).toBeInTheDocument();
  });

  it("saves a changed audience with its presenters", async () => {
    // given
    const user = userEvent.setup();
    renderDialog(RECORDED, ["ada", "eve"]);
    await user.click(screen.getByRole("button", { name: "Remove Name of bo" }));

    // when
    await user.click(screen.getByRole("button", { name: "Save" }));

    // then
    expect(savedInput()?.audience).toEqual({
      people: ["ada", "eve"],
      guests: 1,
    });
  });

  it("reads a recorded audience whose names are not available as recorded", async () => {
    // given
    const user = userEvent.setup();
    renderDialog({ ...RECORDED, people: null, guests: null });

    // when
    await user.click(screen.getByRole("button", { name: "Save" }));

    // then
    expect(
      audienceSection().getByText("3 attended. Names not available."),
    ).toBeInTheDocument();
    expect(audienceSection().queryByText("Not recorded")).toBeNull();
    expect(
      audienceSection().queryByRole("button", { name: "Record audience" }),
    ).toBeNull();
    expect(savedInput()).not.toHaveProperty("audience");
  });
});
