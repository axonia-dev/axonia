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
const onOpenChange = vi.fn<(open: boolean) => void>();

const NOT_RECORDED: SessionAudience = {
  recorded: false,
  attendedCount: null,
  selfAttended: false,
  people: null,
  guests: null,
};

beforeEach(() => {
  record.mockReset();
  onOpenChange.mockReset();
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
    data: ["ada", "cy"],
    isPending: false,
    isError: false,
  } as never);
});

function renderDialog(audience: SessionAudience = NOT_RECORDED) {
  const session = aScheduledSession({
    status: "HELD",
    audience,
    sections: [aSection({ slots: [aSlot({ presenterUserIds: ["ada"] })] })],
  });
  render(
    <FollowUpDialog
      slug="platform-guild"
      session={session}
      isOpen
      onOpenChange={onOpenChange}
    />,
  );
}

function goingFailed() {
  vi.mocked(useGoing).mockReturnValue({
    data: undefined,
    isPending: false,
    isError: true,
  } as never);
}

function audienceSection() {
  return within(screen.getByRole("region", { name: "Audience" }));
}

function savedInput(): FollowUpInput | undefined {
  return record.mock.calls[0]?.[0];
}

describe("FollowUpDialog audience", () => {
  it("reads Not recorded with a Record audience action until one exists", () => {
    // when
    renderDialog();

    // then
    expect(audienceSection().getByText("Not recorded")).toBeInTheDocument();
    expect(
      audienceSection().getByRole("button", { name: "Record audience" }),
    ).toBeInTheDocument();
  });

  it("sends no audience when saved without recording one", async () => {
    // given
    const user = userEvent.setup();
    renderDialog();

    // when
    await user.click(screen.getByRole("button", { name: "Save" }));

    // then
    expect(savedInput()).not.toHaveProperty("audience");
  });

  it("holds Record audience while the going list loads", () => {
    // given
    vi.mocked(useGoing).mockReturnValue({
      data: undefined,
      isPending: true,
      isError: false,
    } as never);

    // when
    renderDialog();

    // then
    expect(
      audienceSection().getByRole("button", { name: "Record audience" }),
    ).toBeDisabled();
  });

  it("says when the going list failed to load", () => {
    // given
    goingFailed();

    // when
    renderDialog();

    // then
    expect(
      audienceSection().getByText(/could not load who said they would go/i),
    ).toBeInTheDocument();
  });

  it("suggests the presenters alone when the going list failed", async () => {
    // given
    const user = userEvent.setup();
    goingFailed();
    renderDialog();

    // when
    await user.click(
      audienceSection().getByRole("button", { name: "Record audience" }),
    );

    // then
    expect(audienceSection().getByText("1 attended")).toBeInTheDocument();
  });

  it("suggests the presenters, then whoever said they would go", async () => {
    // given
    const user = userEvent.setup();
    renderDialog();

    // when
    await user.click(
      audienceSection().getByRole("button", { name: "Record audience" }),
    );

    // then
    const people = within(screen.getByRole("list", { name: "People present" }));
    expect(
      people.getAllByRole("listitem").map((item) => item.textContent),
    ).toEqual(["Name of adaPresenter", "Name of cy"]);
    expect(audienceSection().getByText("2 attended")).toBeInTheDocument();
  });

  it("saves the confirmed audience with a removed person, an added one and guests", async () => {
    // given
    const user = userEvent.setup();
    renderDialog();
    await user.click(
      audienceSection().getByRole("button", { name: "Record audience" }),
    );
    await user.click(screen.getByRole("button", { name: "Remove Name of cy" }));
    await user.click(screen.getByRole("button", { name: "Add people" }));
    await user.click(screen.getByRole("button", { name: "Pick dee" }));
    const guests = screen.getByRole("textbox", {
      name: "Guests not matched to anyone",
    });
    await user.clear(guests);
    await user.type(guests, "3");

    // when
    await user.click(screen.getByRole("button", { name: "Save" }));

    // then
    expect(savedInput()?.audience).toEqual({
      people: ["ada", "dee"],
      guests: 3,
    });
  });

  it("closes the picker alone on Escape, keeping the follow-up open", async () => {
    // given
    const user = userEvent.setup();
    renderDialog();
    await user.click(
      audienceSection().getByRole("button", { name: "Record audience" }),
    );
    await user.click(screen.getByRole("button", { name: "Add people" }));

    // when
    await user.keyboard("{Escape}");

    // then
    expect(screen.queryByRole("button", { name: "Pick dee" })).toBeNull();
    expect(onOpenChange).not.toHaveBeenCalled();
  });

  it("sends no audience when a recorded one is left as it is", async () => {
    // given
    const user = userEvent.setup();
    renderDialog({
      recorded: true,
      attendedCount: 2,
      selfAttended: false,
      people: [{ userId: "erased-1", name: "Former member" }],
      guests: 1,
    });

    // when
    await user.click(screen.getByRole("button", { name: "Save" }));

    // then
    expect(savedInput()).not.toHaveProperty("audience");
  });

  it("holds Save while the guest count is not a whole number", async () => {
    // given
    const user = userEvent.setup();
    renderDialog();
    await user.click(
      audienceSection().getByRole("button", { name: "Record audience" }),
    );
    const guests = screen.getByRole("textbox", {
      name: "Guests not matched to anyone",
    });

    // when
    await user.clear(guests);
    await user.type(guests, "1.5");
    await user.tab();

    // then
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
  });
});
