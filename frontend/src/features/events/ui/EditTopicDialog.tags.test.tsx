import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useEditTopic } from "@/features/events/api/use-topics";
import type { Topic } from "@/features/events/domain/topic";
import { EditTopicDialog } from "@/features/events/ui/EditTopicDialog";
import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/events/api/use-topics", () => ({
  useProposeTopic: vi.fn(),
  useEditTopic: vi.fn(),
}));
vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: { tagLookup: vi.fn() },
}));

const topic = {
  id: 42,
  title: "Event Sourcing",
  description: "How to use event sourcing",
  tags: ["event-sourcing"],
} as Topic;

let user: ReturnType<typeof userEvent.setup>;
let mutate: ReturnType<typeof vi.fn>;

function renderDialog() {
  const onOpenChange = vi.fn();
  render(
    <EditTopicDialog
      slug="g"
      topic={topic}
      isOpen
      onOpenChange={onOpenChange}
    />,
    inQueryClient(),
  );
  return { onOpenChange };
}

const save = () => screen.getByRole("button", { name: "Save" });

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  mutate = vi.fn();
  vi.mocked(useEditTopic).mockReturnValue({
    mutate,
    isError: false,
    isPending: false,
  } as never);
  vi.mocked(httpExpertiseGateway.tagLookup).mockResolvedValue({
    matches: [],
    exists: false,
  });
});

describe("EditTopicDialog - tags", () => {
  it("asks about a new tag still in the field instead of saving", async () => {
    // given
    renderDialog();
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kafak");

    // when
    await user.click(save());

    // then
    expect(
      await screen.findByRole("alertdialog", { name: "Add a new tag?" }),
    ).toBeInTheDocument();
    expect(mutate).not.toHaveBeenCalled();
  });

  it("saves a new tag with one click on Save once it is added", async () => {
    // given
    renderDialog();
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kafak");
    await user.click(save());

    // when
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));

    // then
    await waitFor(() => expect(mutate).toHaveBeenCalledOnce());
    expect(mutate.mock.calls[0]?.[0]).toMatchObject({
      input: { tags: ["event-sourcing", "kafak"] },
    });
  });

  it("saves nothing when the new tag is cancelled", async () => {
    // given
    renderDialog();
    const field = screen.getByRole("combobox", { name: "Tags" });
    await user.type(field, "kafak");
    await user.click(save());

    // when
    await user.click(await screen.findByRole("button", { name: "Cancel" }));

    // then
    await waitFor(() => expect(field).toHaveFocus());
    expect(field).toHaveValue("kafak");
    expect(mutate).not.toHaveBeenCalled();
  });

  it("closes only the new-tag dialog on Escape", async () => {
    // given
    const { onOpenChange } = renderDialog();
    await user.type(
      screen.getByRole("combobox", { name: "Tags" }),
      "kafak{Enter}",
    );
    await screen.findByRole("alertdialog");

    // when
    await user.keyboard("{Escape}");

    // then
    await waitFor(() =>
      expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument(),
    );
    expect(screen.getByRole("dialog", { name: "Edit topic" })).toBeVisible();
    expect(onOpenChange).not.toHaveBeenCalled();
  });

  it("saves the new tag once it is added", async () => {
    // given
    renderDialog();
    await user.type(
      screen.getByRole("combobox", { name: "Tags" }),
      "kafak{Enter}",
    );
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));
    await waitFor(() => expect(save()).toBeEnabled());

    // when
    await user.click(save());

    // then
    expect(mutate.mock.calls[0]?.[0]).toMatchObject({
      input: { tags: ["event-sourcing", "kafak"] },
    });
  });
});
