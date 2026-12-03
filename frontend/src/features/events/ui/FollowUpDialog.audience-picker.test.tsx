import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useMembers,
  usePeopleSearch,
} from "@/features/community/api/use-membership";
import { useActionItems } from "@/features/events/api/use-action-items";
import { useGoing } from "@/features/events/api/use-going";
import { useRecordFollowUp } from "@/features/events/api/use-session";
import type { FollowUpInput } from "@/features/events/domain/events-gateway";
import { FollowUpDialog } from "@/features/events/ui/FollowUpDialog";
import { aScheduledSession, aSection, aSlot } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-session");
vi.mock("@/features/events/api/use-action-items");
vi.mock("@/features/events/api/use-going");
vi.mock("@/features/community/api/use-membership");
vi.mock("@/features/identity/api/use-users", () => ({
  useUsers: (ids: string[]) => ({
    data: Object.fromEntries(
      ids.map((id) => [id, { id, displayName: `Name of ${id}` }]),
    ),
  }),
}));

const record =
  vi.fn<(input: FollowUpInput, options: { onSuccess: () => void }) => void>();
const onOpenChange = vi.fn<(open: boolean) => void>();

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
    data: [],
    isPending: false,
    isError: false,
  } as never);
  vi.mocked(useMembers).mockReturnValue({
    data: { content: [{ userId: "ada" }, { userId: "dee" }] },
  } as never);
  vi.mocked(usePeopleSearch).mockReturnValue({ data: [] } as never);
});

async function openPicker() {
  const user = userEvent.setup();
  const session = aScheduledSession({
    status: "HELD",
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
  await user.click(screen.getByRole("button", { name: "Record audience" }));
  await user.click(screen.getByRole("button", { name: "Add people" }));
  return user;
}

function picker() {
  return screen.getByRole("dialog", { name: "Add people" });
}

describe("FollowUpDialog audience picker", () => {
  it("moves focus into the search as it opens", async () => {
    // when
    await openPicker();

    // then
    expect(
      within(picker()).getByRole("textbox", { name: "Search people" }),
    ).toHaveFocus();
  });

  it("sits outside the follow-up form", async () => {
    // when
    await openPicker();

    // then
    expect(picker().closest("form")).toBeNull();
  });

  it("saves nothing when Enter is pressed in the search", async () => {
    // given
    const user = await openPicker();

    // when
    await user.keyboard("dee{Enter}");

    // then
    expect(record).not.toHaveBeenCalled();
  });

  it("closes alone on Escape, keeping the follow-up open", async () => {
    // given
    const user = await openPicker();

    // when
    await user.keyboard("{Escape}");

    // then
    expect(screen.queryByRole("dialog", { name: "Add people" })).toBeNull();
    expect(onOpenChange).not.toHaveBeenCalled();
  });

  it("hands focus back to Add people when it closes", async () => {
    // given
    const user = await openPicker();

    // when
    await user.keyboard("{Escape}");

    // then
    await waitFor(() => {
      expect(screen.getByRole("button", { name: "Add people" })).toHaveFocus();
    });
  });

  it("adds a picked person as a chip and closes", async () => {
    // given
    const user = await openPicker();

    // when
    await user.click(
      within(picker()).getByRole("button", { name: "Name of dee" }),
    );

    // then
    const people = within(screen.getByRole("list", { name: "People present" }));
    expect(people.getByText("Name of dee")).toBeInTheDocument();
    expect(screen.queryByRole("dialog", { name: "Add people" })).toBeNull();
  });
});
