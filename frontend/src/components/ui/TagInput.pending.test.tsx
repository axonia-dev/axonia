import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { type ComponentProps, useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TagInput } from "@/components/ui/TagInput";

let user: ReturnType<typeof userEvent.setup>;
let onChange: ReturnType<typeof vi.fn<(tags: string[]) => void>>;

type Props = Partial<ComponentProps<typeof TagInput>>;

function Harness({ value: initial = [], ...props }: Readonly<Props>) {
  const [tags, setTags] = useState<string[]>(initial);
  return (
    <>
      <TagInput
        label="Tags"
        value={tags}
        onChange={(next) => {
          onChange(next);
          setTags(next);
        }}
        {...props}
      />
      <input aria-label="Elsewhere" />
    </>
  );
}

function renderField(props: Props = {}) {
  render(<Harness {...props} />);
  return screen.getByRole("textbox", { name: "Tags" });
}

function deferred() {
  let resolve: (answer: boolean) => void = () => {};
  const promise = new Promise<boolean>((settle) => {
    resolve = settle;
  });
  return { promise, resolve };
}

const chipBox = (input: HTMLElement) =>
  input.closest("[class*='rounded-md']") as HTMLElement;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  onChange = vi.fn();
});

describe("TagInput - while a commit is pending", () => {
  it("marks the chip box busy until the commit settles", async () => {
    // given
    const answer = deferred();
    const input = renderField({ confirmAdd: () => answer.promise });

    // when
    await user.type(input, "kafak{Enter}");

    // then
    expect(chipBox(input)).toHaveAttribute("aria-busy", "true");
    answer.resolve(true);
    await waitFor(() =>
      expect(chipBox(input)).not.toHaveAttribute("aria-busy"),
    );
  });

  it("keeps every chip on Backspace in the emptied text", async () => {
    // given
    const answer = deferred();
    const input = renderField({
      value: ["java"],
      confirmAdd: () => answer.promise,
    });
    await user.type(input, "kafak{Enter}");

    // when
    await user.keyboard("{Backspace}");

    // then
    expect(onChange).not.toHaveBeenCalled();
    answer.resolve(true);
    await waitFor(() =>
      expect(onChange).toHaveBeenLastCalledWith(["java", "kafak"]),
    );
  });

  it("removes the last chip on Backspace again once the commit settles", async () => {
    // given
    const input = renderField({
      value: ["java"],
      confirmAdd: () => Promise.resolve(true),
    });
    await user.type(input, "kafak{Enter}");
    await screen.findByRole("button", { name: "Remove tag kafak" });

    // when
    await user.keyboard("{Backspace}");

    // then
    expect(onChange).toHaveBeenLastCalledWith(["java"]);
  });

  it("puts focus back in the field with the text it gives back", async () => {
    // given
    const answer = deferred();
    const input = renderField({ confirmAdd: () => answer.promise });
    await user.type(input, "kafak");
    await user.click(screen.getByRole("textbox", { name: "Elsewhere" }));

    // when
    answer.resolve(false);

    // then
    await waitFor(() => expect(input).toHaveValue("kafak"));
    await waitFor(() => expect(input).toHaveFocus());
  });

  it("adds the tag as confirmed when the confirmation itself fails", async () => {
    // given
    const onBusyChange = vi.fn();
    const input = renderField({
      confirmAdd: () => Promise.reject(new Error("dialog gone")),
      onBusyChange,
    });

    // when
    await user.type(input, "kafak{Enter}");

    // then
    await waitFor(() => expect(onChange).toHaveBeenLastCalledWith(["kafak"]));
    expect(onBusyChange).toHaveBeenLastCalledWith(false, false);
  });
});
