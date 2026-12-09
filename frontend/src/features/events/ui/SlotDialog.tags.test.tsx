import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  usePeopleSearch,
  useRosterByName,
} from "@/features/community/api/use-membership";
import {
  usePresentFromBacklog,
  useQueueTopic,
} from "@/features/events/api/use-backlog-pull";
import { useRecordSlot } from "@/features/events/api/use-slot-presenters";
import {
  useAddSlot,
  useEditSlot,
} from "@/features/events/api/use-slot-sign-up";
import { useTopics } from "@/features/events/api/use-topics";
import { SlotDialog } from "@/features/events/ui/SlotDialog";
import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { useUsers } from "@/features/identity/api/use-users";
import { stubMemberSelectField } from "@/test/member-select-fixtures";
import { inQueryClient } from "@/test/query-client";
import { slotFormSection, slotFormSession, slotWith } from "@/test/slot-forms";

vi.mock("@/features/events/api/use-backlog-pull", () => ({
  usePresentFromBacklog: vi.fn(),
  useQueueTopic: vi.fn(),
}));
vi.mock("@/features/events/api/use-slot-sign-up", () => ({
  useAddSlot: vi.fn(),
  useEditSlot: vi.fn(),
}));
vi.mock("@/features/events/api/use-slot-presenters", () => ({
  useRecordSlot: vi.fn(),
}));
vi.mock("@/features/events/api/use-topics", () => ({ useTopics: vi.fn() }));
vi.mock("@/features/community/api/use-membership", () => ({
  useRosterByName: vi.fn(),
  usePeopleSearch: vi.fn(),
}));
vi.mock("@/features/identity/api/use-users", () => ({ useUsers: vi.fn() }));
vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: { tagLookup: vi.fn() },
}));

let user: ReturnType<typeof userEvent.setup>;
let mutate: ReturnType<typeof vi.fn>;

const MODES = ["add", "record", "edit"] as const;

function renderDialog(mode: (typeof MODES)[number]) {
  const onOpenChange = vi.fn();
  const common = {
    slug: "g",
    session: slotFormSession,
    section: slotFormSection,
    isOpen: true,
    onOpenChange,
  };
  render(
    mode === "edit" ? (
      <SlotDialog mode="edit" slot={slotWith({})} {...common} />
    ) : (
      <SlotDialog mode={mode} {...common} />
    ),
    inQueryClient(),
  );
  return { onOpenChange };
}

async function typeSubject() {
  const subject = screen.queryByLabelText(/subject/i);
  if (subject !== null) await user.type(subject, "Pairing");
}

const submit = (mode: (typeof MODES)[number]) =>
  screen.getByRole("button", { name: mode === "edit" ? "Save" : "Add" });

/** The tags the single write sent: record nests the slot under `input`. */
function sentTags(mode: (typeof MODES)[number]) {
  const [sent] = mutate.mock.calls[0] as [
    { tags?: string[]; input?: { tags: string[] } },
  ];
  return mode === "record" ? sent.input?.tags : sent.tags;
}

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  mutate = vi.fn();
  const idle = { mutate, isPending: false, error: null } as never;
  vi.mocked(useTopics).mockReturnValue({
    isPending: false,
    data: { content: [] },
  } as never);
  vi.mocked(useAddSlot).mockReturnValue(idle);
  vi.mocked(usePresentFromBacklog).mockReturnValue(idle);
  vi.mocked(useQueueTopic).mockReturnValue(idle);
  vi.mocked(useEditSlot).mockReturnValue(idle);
  vi.mocked(useRecordSlot).mockReturnValue(idle);
  stubMemberSelectField({
    useRosterByName: vi.mocked(useRosterByName),
    usePeopleSearch: vi.mocked(usePeopleSearch),
    useUsers: vi.mocked(useUsers),
  });
  vi.mocked(httpExpertiseGateway.tagLookup).mockImplementation((_slug, q) =>
    Promise.resolve({
      matches: ["kafka"].filter((tag) => tag.startsWith(q)),
      exists: q === "kafka",
    }),
  );
});

describe.each(MODES)("SlotDialog %s mode - topics", (mode) => {
  it("asks about a new topic still in the field instead of submitting", async () => {
    // given
    renderDialog(mode);
    await typeSubject();
    await user.type(screen.getByRole("combobox", { name: "Topics" }), "kafak");

    // when
    await user.click(submit(mode));

    // then
    expect(
      await screen.findByRole("alertdialog", { name: "Add a new tag?" }),
    ).toBeInTheDocument();
    expect(mutate).not.toHaveBeenCalled();
  });

  it("submits a topic the community has with one click", async () => {
    // given
    renderDialog(mode);
    await typeSubject();
    await user.type(screen.getByRole("combobox", { name: "Topics" }), "kafka");

    // when
    await user.click(submit(mode));

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(sentTags(mode)).toEqual(["kafka"]);
  });

  it("submits a new topic with one click once it is added", async () => {
    // given
    renderDialog(mode);
    await typeSubject();
    await user.type(screen.getByRole("combobox", { name: "Topics" }), "kafak");
    await user.click(submit(mode));

    // when
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(sentTags(mode)).toEqual(["kafak"]);
  });

  it("submits nothing when the new topic is cancelled", async () => {
    // given
    renderDialog(mode);
    await typeSubject();
    const field = screen.getByRole("combobox", { name: "Topics" });
    await user.type(field, "kafak");
    await user.click(submit(mode));

    // when
    await user.click(await screen.findByRole("button", { name: "Cancel" }));

    // then
    await waitFor(() => expect(field).toHaveFocus());
    expect(field).toHaveValue("kafak");
    expect(mutate).not.toHaveBeenCalled();
  });

  it("closes only the new-tag dialog on Escape", async () => {
    // given
    const { onOpenChange } = renderDialog(mode);
    await typeSubject();
    await user.type(
      screen.getByRole("combobox", { name: "Topics" }),
      "kafak{Enter}",
    );
    await screen.findByRole("alertdialog");

    // when
    await user.keyboard("{Escape}");

    // then
    await waitFor(() =>
      expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument(),
    );
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(onOpenChange).not.toHaveBeenCalled();
    expect(screen.getByRole("combobox", { name: "Topics" })).toHaveValue(
      "kafak",
    );
  });

  it("closes only the suggestions on Escape", async () => {
    // given
    const { onOpenChange } = renderDialog(mode);
    await typeSubject();
    await user.type(screen.getByRole("combobox", { name: "Topics" }), "kaf");
    await screen.findByRole("option", { name: "kafka" });

    // when
    await user.keyboard("{Escape}");

    // then
    await waitFor(() =>
      expect(screen.queryByRole("listbox")).not.toBeInTheDocument(),
    );
    expect(onOpenChange).not.toHaveBeenCalled();
  });

  it("submits the topic once it is added", async () => {
    // given
    renderDialog(mode);
    await typeSubject();
    await user.type(
      screen.getByRole("combobox", { name: "Topics" }),
      "kafak{Enter}",
    );
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));
    await waitFor(() => expect(submit(mode)).toBeEnabled());

    // when
    await user.click(submit(mode));

    // then
    expect(sentTags(mode)).toEqual(["kafak"]);
  });
});
