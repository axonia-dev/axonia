import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { notifyError } from "@/components/ui/toast";
import {
  useSendToRoom,
  useSessionRooms,
} from "@/features/events/api/use-session-rooms";
import type { ReleaseState } from "@/features/events/domain/session";
import type { SessionRoom } from "@/features/events/domain/session-room";
import type { ReleaseAnswerSet } from "@/features/events/ui/release-answers";
import { releaseChip } from "@/features/events/ui/release-chip";
import { upcomingCopy, wrapUpCopy } from "@/features/events/ui/release-copy";
import {
  REMINDER_PREVIEW,
  WRAP_UP_PREVIEW,
} from "@/features/events/ui/release-preview-copy";
import { SessionReleaseChip } from "@/features/events/ui/SessionReleaseChip";
import { aScheduledSession } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-session", () => ({
  useMessagePreview: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/components/ui/toast", () => ({ notifyError: vi.fn() }));

vi.mock("@/features/events/api/use-session-rooms", () => ({
  useSessionRooms: vi.fn(),
  useSendToRoom: vi.fn(),
}));

const sendToRoom = vi.fn();

const ROOMS: SessionRoom[] = [
  {
    id: 1,
    name: "Platform guild",
    state: "SENT",
    sentAt: "2026-12-09T14:03:00Z",
  },
  { id: 2, name: "Design guild", state: "SEND_NOW", sentAt: null },
  { id: 3, name: "Frontend chapter", state: "SEND_AGAIN", sentAt: null },
  { id: 4, name: "Ops room", state: "SENDING", sentAt: null },
  { id: 5, name: "Data room", state: "NOT_SENT", sentAt: null },
];

function roomsAre(rooms: SessionRoom[] | undefined) {
  vi.mocked(useSessionRooms).mockReturnValue({ data: rooms } as never);
}

function renderRelease(state: ReleaseState, kind: "reminder" | "wrapUp") {
  const session = aScheduledSession();
  const status = { state, recipientCount: 2, sent: 2, couldNotReach: 0 };
  const answers: ReleaseAnswerSet = {
    releaseAt: null,
    copy: { note: "", offHint: "", dialogTitle: "", fieldLabel: "" },
    actions: {
      isPending: false,
      reset: vi.fn(),
      sendNow: vi.fn(),
      scheduleAt: vi.fn(),
      suppress: vi.fn(),
    },
  };
  render(
    <SessionReleaseChip
      slug="backend-guild"
      sessionId={10}
      release={{
        status,
        chip: releaseChip(
          kind === "reminder" ? "Reminder" : "Wrap-up",
          state,
          false,
        ),
        preview: kind === "reminder" ? REMINDER_PREVIEW : WRAP_UP_PREVIEW,
        copy:
          kind === "reminder"
            ? upcomingCopy(session, status)
            : wrapUpCopy(session, status),
        kind,
        answerable: false,
      }}
      answers={answers}
    />,
  );
}

function renderReminder(state: ReleaseState) {
  renderRelease(state, "reminder");
}

async function open(name: RegExp) {
  await userEvent.click(screen.getByRole("button", { name }));
}

beforeEach(() => {
  vi.clearAllMocks();
  roomsAre(undefined);
  vi.mocked(useSendToRoom).mockReturnValue({
    mutate: sendToRoom,
    isPending: false,
  } as never);
});

describe("SessionReleaseChip rooms", () => {
  it("lists the rooms under a Rooms heading on open", async () => {
    roomsAre(ROOMS);
    renderReminder("SENT");

    await open(/Reminder sent/);

    expect(screen.getByText("Rooms")).toBeVisible();
    expect(screen.getByText("Platform guild")).toBeVisible();
    expect(screen.getByText("Send now")).toBeVisible();
    expect(screen.getByText("Failed, send again")).toBeVisible();
    expect(screen.getByText("Sending")).toBeVisible();
    expect(screen.getByText("Not sent")).toBeVisible();
    expect(useSessionRooms).toHaveBeenLastCalledWith(
      "backend-guild",
      10,
      "session_upcoming",
      true,
    );
  });

  it("sends a room offered as Send now", async () => {
    roomsAre(ROOMS);
    renderReminder("SENT");

    await open(/Reminder sent/);
    await userEvent.click(
      screen.getByRole("menuitem", { name: /Design guild/ }),
    );

    expect(sendToRoom).toHaveBeenCalledExactlyOnceWith(2, expect.anything());
    expect(screen.getByRole("menu")).toBeVisible();
  });

  it("keeps sent, sending and unsent rooms out of the menu items", async () => {
    roomsAre(ROOMS);
    renderReminder("SENT");

    await open(/Reminder sent/);

    const names = screen
      .getAllByRole("menuitem")
      .map((item) => item.textContent)
      .join("|");
    expect(names).not.toMatch(/Platform guild|Ops room|Data room/);
    expect(
      screen.getByRole("menuitem", { name: /Frontend chapter/ }),
    ).toBeVisible();
  });

  it("shows no Rooms heading without rooms", async () => {
    roomsAre([]);
    renderReminder("SENT");

    await open(/Reminder sent/);

    expect(screen.queryByText("Rooms")).toBeNull();
  });

  it("never fetches rooms for an unsent release", async () => {
    renderReminder("SCHEDULED");

    await open(/Reminder scheduled/);

    expect(useSessionRooms).toHaveBeenLastCalledWith(
      "backend-guild",
      10,
      "session_upcoming",
      false,
    );
  });

  it("holds the rooms request while the menu is closed", () => {
    renderReminder("SENT");

    expect(useSessionRooms).toHaveBeenLastCalledWith(
      "backend-guild",
      10,
      "session_upcoming",
      false,
    );
  });

  it("sends a room whose last post failed", async () => {
    roomsAre(ROOMS);
    renderReminder("SENT");

    await open(/Reminder sent/);
    await userEvent.click(
      screen.getByRole("menuitem", { name: /Frontend chapter/ }),
    );

    expect(sendToRoom).toHaveBeenCalledExactlyOnceWith(3, expect.anything());
  });

  it("says so when a send fails", async () => {
    roomsAre(ROOMS);
    sendToRoom.mockImplementation(
      (_id: number, options: { onError: (error: unknown) => void }) =>
        options.onError(new Error("boom")),
    );
    renderReminder("SENT");

    await open(/Reminder sent/);
    await userEvent.click(
      screen.getByRole("menuitem", { name: /Design guild/ }),
    );

    expect(notifyError).toHaveBeenCalledOnce();
  });

  it("asks for the wrap-up rooms on a sent wrap-up", async () => {
    roomsAre(ROOMS);
    renderRelease("SENT", "wrapUp");

    await open(/Wrap-up sent/);

    expect(useSessionRooms).toHaveBeenLastCalledWith(
      "backend-guild",
      10,
      "session_wrap_up",
      true,
    );
  });

  it("walks the menu by keyboard past the static rows", async () => {
    roomsAre(ROOMS);
    renderReminder("SENT");

    await open(/Reminder sent/);
    const focused: string[] = [];
    for (let step = 0; step < 12; step += 1) {
      await userEvent.keyboard("{ArrowDown}");
      focused.push(document.activeElement?.textContent ?? "");
    }

    expect(focused.join("|")).not.toMatch(/Platform guild|Ops room|Data room/);
    expect(focused.join("|")).toMatch(/Design guild/);
  });

  it("gives every element of the menu its own id", async () => {
    roomsAre(ROOMS);
    renderReminder("SENT");

    await open(/Reminder sent/);

    const ids = [...screen.getByRole("menu").querySelectorAll("[id]")].map(
      (element) => element.id,
    );
    expect(new Set(ids).size).toBe(ids.length);
  });
});
