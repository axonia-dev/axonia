import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { type ComponentProps, useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TagInput } from "@/components/ui/TagInput";

let user: ReturnType<typeof userEvent.setup>;
let onChange: ReturnType<typeof vi.fn<(tags: string[]) => void>>;

const SUGGESTIONS = ["kafka", "kafka-streams"];

type Props = Partial<ComponentProps<typeof TagInput>>;

function Harness({ value: initial = [], ...props }: Readonly<Props>) {
  const [tags, setTags] = useState<string[]>(initial);
  return (
    <TagInput
      label="Tags"
      value={tags}
      onChange={(next) => {
        onChange(next);
        setTags(next);
      }}
      suggestions={SUGGESTIONS}
      {...props}
    />
  );
}

function renderField(props: Props = {}) {
  render(<Harness {...props} />);
  return screen.getByRole("combobox", { name: "Tags" });
}

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  onChange = vi.fn();
});

describe("TagInput - suggestions", () => {
  it("shows the suggestions as a list under the field while typing", async () => {
    // given
    const input = renderField();

    // when
    await user.type(input, "ka");

    // then
    const list = await screen.findByRole("listbox");
    expect(
      within(list)
        .getAllByRole("option")
        .map((option) => option.textContent),
    ).toEqual(SUGGESTIONS);
  });

  it("shows no list before anything is typed", async () => {
    // given
    const input = renderField();

    // when
    await user.click(input);

    // then
    expect(screen.queryByRole("listbox")).not.toBeInTheDocument();
  });

  it("adds the row highlighted with the arrow keys without asking about it", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const input = renderField({ confirmAdd });
    await user.type(input, "ka");
    await screen.findByRole("listbox");

    // when
    await user.keyboard("{ArrowDown}{Enter}");

    // then
    expect(onChange).toHaveBeenLastCalledWith(["kafka"]);
    expect(confirmAdd).not.toHaveBeenCalled();
    expect(input).toHaveValue("");
  });

  it("adds a row clicked with the pointer without asking about it", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const input = renderField({ confirmAdd });
    await user.type(input, "ka");

    // when
    await user.click(
      await screen.findByRole("option", { name: "kafka-streams" }),
    );

    // then
    expect(onChange).toHaveBeenCalledExactlyOnceWith(["kafka-streams"]);
    expect(confirmAdd).not.toHaveBeenCalled();
    expect(input).toHaveValue("");
  });

  it("commits the typed text on Enter when no row is highlighted", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const input = renderField({ confirmAdd });
    await user.type(input, "kaf");
    await screen.findByRole("listbox");

    // when
    await user.keyboard("{Enter}");

    // then
    expect(confirmAdd).toHaveBeenCalledExactlyOnceWith("kaf");
    await waitFor(() => expect(onChange).toHaveBeenLastCalledWith(["kaf"]));
  });

  it("commits the typed text on a separator", async () => {
    // given
    const input = renderField();

    // when
    await user.type(input, "kaf,");

    // then
    expect(onChange).toHaveBeenLastCalledWith(["kaf"]);
  });

  it("removes the last chip on Backspace in an empty field", async () => {
    // given
    const input = renderField({ value: ["ddd", "rust"] });
    await user.click(input);

    // when
    await user.keyboard("{Backspace}");

    // then
    expect(onChange).toHaveBeenLastCalledWith(["ddd"]);
  });

  it("hides a row that is already a chip, whatever its case", async () => {
    // given
    const input = renderField({ value: ["Kafka"] });

    // when
    await user.type(input, "ka");

    // then
    const list = await screen.findByRole("listbox");
    expect(
      within(list)
        .getAllByRole("option")
        .map((option) => option.textContent),
    ).toEqual(["kafka-streams"]);
  });

  it("hides a row that repeats a locked tag", async () => {
    // given
    const input = renderField({ lockedTags: ["kafka"] });

    // when
    await user.type(input, "ka");

    // then
    expect(
      await screen.findByRole("option", { name: "kafka-streams" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("option", { name: "kafka" }),
    ).not.toBeInTheDocument();
  });

  it("reports each change of the text, and an empty text once a tag is added", async () => {
    // given
    const onQueryChange = vi.fn();
    const input = renderField({ onQueryChange });

    // when
    await user.type(input, "ka{Enter}");

    // then
    expect(onQueryChange.mock.calls).toEqual([["k"], ["ka"], [""]]);
  });

  it("keeps the field inside the chip box", () => {
    // when
    const input = renderField({ value: ["ddd"] });

    // then
    const chip = screen.getByText("ddd");
    expect(chip.closest(".flex-wrap")).toContainElement(input);
  });
  it("opens the list when rows answer after the text was typed", async () => {
    // given
    const { rerender } = render(<Harness suggestions={[]} />);
    await user.type(screen.getByRole("combobox", { name: "Tags" }), "kaf");

    // when
    rerender(<Harness suggestions={SUGGESTIONS} />);

    // then
    expect(
      await screen.findByRole("option", { name: "kafka" }),
    ).toBeInTheDocument();
  });

  it("commits the typed text on blur and asks about it", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const input = renderField({ confirmAdd });
    await user.type(input, "kafak");

    // when
    await user.tab();

    // then
    expect(confirmAdd).toHaveBeenCalledExactlyOnceWith("kafak");
    await waitFor(() => expect(onChange).toHaveBeenLastCalledWith(["kafak"]));
  });

  it("gives a refused tag back to the field", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(false));
    const input = renderField({ confirmAdd });

    // when
    await user.type(input, "kafak{Enter}");

    // then
    await waitFor(() => expect(input).toHaveValue("kafak"));
    expect(onChange).not.toHaveBeenCalled();
  });

  it("asks about a second commit only once the first is answered", async () => {
    // given
    let answerFirst!: (confirmed: boolean) => void;
    const confirmAdd = vi.fn((candidate: string) =>
      candidate === "first"
        ? new Promise<boolean>((resolve) => {
            answerFirst = resolve;
          })
        : Promise.resolve(true),
    );
    const onBusyChange = vi.fn();
    const input = renderField({ confirmAdd, onBusyChange });
    await user.type(input, "first{Enter}second{Enter}");
    expect(confirmAdd).toHaveBeenCalledExactlyOnceWith("first");

    // when
    answerFirst(true);

    // then
    await waitFor(() =>
      expect(onChange).toHaveBeenLastCalledWith(["first", "second"]),
    );
    expect(confirmAdd.mock.calls).toEqual([["first"], ["second"]]);
    expect(onBusyChange).toHaveBeenLastCalledWith(false, false);
  });
});
