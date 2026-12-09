import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { Dialog } from "@/components/ui/Dialog";
import { CommunityTagInput } from "@/features/expertise/ui/CommunityTagInput";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/expertise/adapters/http-expertise-gateway", () => ({
  httpExpertiseGateway: { tagLookup: vi.fn() },
}));

import { httpExpertiseGateway } from "@/features/expertise/adapters/http-expertise-gateway";

const gateway = vi.mocked(httpExpertiseGateway);

let user: ReturnType<typeof userEvent.setup>;
let onChange: ReturnType<typeof vi.fn<(tags: string[]) => void>>;
let onBusyChange: ReturnType<
  typeof vi.fn<(busy: boolean, leftOut: boolean) => void>
>;

function Harness() {
  const [tags, setTags] = useState<string[]>([]);
  return (
    <CommunityTagInput
      slug="platform"
      label="Tags"
      value={tags}
      onChange={(next) => {
        onChange(next);
        setTags(next);
      }}
      onBusyChange={onBusyChange}
    />
  );
}

function HostedHarness() {
  const [open, setOpen] = useState(true);
  return (
    <Dialog isOpen={open} onOpenChange={setOpen} title="Host">
      <Harness />
    </Dialog>
  );
}

function renderField() {
  render(<Harness />, inQueryClient());
  return screen.getByRole("combobox", { name: "Tags" });
}

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  onChange = vi.fn();
  onBusyChange = vi.fn();
  gateway.tagLookup.mockImplementation((_slug, q) =>
    Promise.resolve({
      matches: ["kafka", "kafka-streams"].filter((tag) => tag.startsWith(q)),
      exists: q === "kafka",
    }),
  );
});

describe("CommunityTagInput", () => {
  it("offers the community's tags that match the typed text", async () => {
    // given
    const input = renderField();

    // when
    await user.type(input, "kaf");

    // then
    const list = await screen.findByRole("listbox");
    expect(
      within(list)
        .getAllByRole("option")
        .map((option) => option.textContent),
    ).toEqual(["kafka", "kafka-streams"]);
    expect(gateway.tagLookup).toHaveBeenCalledWith("platform", "kaf");
  });

  it("asks before adding a tag the community does not have", async () => {
    // given
    const input = renderField();
    await user.type(input, "kafak");

    // when
    await user.keyboard("{Enter}");

    // then
    const dialog = await screen.findByRole("alertdialog", {
      name: "Add a new tag?",
    });
    expect(dialog).toHaveTextContent(
      "“kafak” is not a tag in this community yet.",
    );
    expect(onChange).not.toHaveBeenCalled();
    expect(onBusyChange).toHaveBeenCalledWith(true, false);
  });

  it("adds the new tag once confirmed", async () => {
    // given
    const input = renderField();
    await user.type(input, "kafak{Enter}");

    // when
    await user.click(await screen.findByRole("button", { name: "Add kafak" }));

    // then
    await waitFor(() => expect(onChange).toHaveBeenLastCalledWith(["kafak"]));
    expect(onBusyChange).toHaveBeenLastCalledWith(false, false);
  });

  it("gives the typed text back when the new tag is cancelled", async () => {
    // given
    const input = renderField();
    await user.type(input, "kafak{Enter}");

    // when
    await user.click(await screen.findByRole("button", { name: "Cancel" }));

    // then
    await waitFor(() => expect(input).toHaveValue("kafak"));
    expect(onChange).not.toHaveBeenCalled();
    expect(onBusyChange).toHaveBeenLastCalledWith(false, true);
    await waitFor(() => expect(input).toHaveFocus());
  });

  it("adds a tag the community already has without asking", async () => {
    // given
    const input = renderField();
    await user.type(input, "kafka");

    // when
    await user.keyboard("{Enter}");

    // then
    await waitFor(() => expect(onChange).toHaveBeenLastCalledWith(["kafka"]));
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });

  it("closes only the suggestions when Escape is pressed inside a dialog", async () => {
    // given
    render(<HostedHarness />, inQueryClient());
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kaf");
    await screen.findByRole("listbox");

    // when
    await user.keyboard("{Escape}");

    // then
    await waitFor(() =>
      expect(screen.queryByRole("listbox")).not.toBeInTheDocument(),
    );
    expect(screen.getByRole("dialog", { name: "Host" })).toBeInTheDocument();
  });

  it("closes only the new-tag dialog when Escape is pressed inside a dialog", async () => {
    // given
    render(<HostedHarness />, inQueryClient());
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
    expect(screen.getByRole("dialog", { name: "Host" })).toBeInTheDocument();
    expect(onChange).not.toHaveBeenCalled();
  });
});
