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
    <TagInput
      label="Tags"
      value={tags}
      onChange={(next) => {
        onChange(next);
        setTags(next);
      }}
      {...props}
    />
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

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  onChange = vi.fn();
});

describe("TagInput - confirmation before a tag", () => {
  it("asks about the typed text on Enter", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const input = renderField({ confirmAdd });

    // when
    await user.type(input, "kafak{Enter}");

    // then
    expect(confirmAdd).toHaveBeenCalledExactlyOnceWith("kafak");
  });

  it("adds a confirmed tag as a chip and clears the text", async () => {
    // given
    const input = renderField({ confirmAdd: () => Promise.resolve(true) });

    // when
    await user.type(input, "kafak{Enter}");

    // then
    await waitFor(() => expect(onChange).toHaveBeenLastCalledWith(["kafak"]));
    expect(input).toHaveValue("");
  });

  it("adds nothing for a refused tag and gives the text back", async () => {
    // given
    const answer = deferred();
    const onBusyChange = vi.fn();
    const input = renderField({
      confirmAdd: () => answer.promise,
      onBusyChange,
    });
    await user.type(input, "kafak{Enter}");
    expect(input).toHaveValue("");

    // when
    answer.resolve(false);

    // then
    await waitFor(() => expect(input).toHaveValue("kafak"));
    expect(onChange).not.toHaveBeenCalled();
    expect(onBusyChange).toHaveBeenLastCalledWith(false, true);
  });

  it("keeps the tags before a refused one and gives back the refused one and the rest", async () => {
    // given
    const confirmAdd = vi.fn((candidate: string) =>
      Promise.resolve(candidate !== "b"),
    );
    const input = renderField({ confirmAdd });
    await user.click(input);
    await user.paste("a, b, c");

    // when
    await user.keyboard("{Enter}");

    // then
    await waitFor(() => expect(input).toHaveValue("b, c"));
    expect(onChange).toHaveBeenLastCalledWith(["a"]);
    expect(confirmAdd).not.toHaveBeenCalledWith("c");
  });

  it("does not ask about a tag that is already a chip", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const onBusyChange = vi.fn();
    const input = renderField({
      value: ["kafka"],
      confirmAdd,
      onBusyChange,
    });

    // when
    await user.type(input, "Kafka{Enter}");

    // then
    expect(confirmAdd).not.toHaveBeenCalled();
    expect(onBusyChange).not.toHaveBeenCalled();
  });

  it("reports busy while a confirmation is in flight, and idle once it settles", async () => {
    // given
    const answer = deferred();
    const onBusyChange = vi.fn();
    const input = renderField({
      confirmAdd: () => answer.promise,
      onBusyChange,
    });
    await user.type(input, "kafak{Enter}");
    expect(onBusyChange.mock.calls).toEqual([[true, false]]);

    // when
    answer.resolve(true);

    // then
    await waitFor(() =>
      expect(onBusyChange.mock.calls).toEqual([
        [true, false],
        [false, false],
      ]),
    );
  });

  it("asks about the typed text when the field loses focus", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const input = renderField({ confirmAdd });
    await user.type(input, "kafak");

    // when
    await user.tab();

    // then
    expect(confirmAdd).toHaveBeenCalledExactlyOnceWith("kafak");
  });

  it("gives back a refused tag ahead of text typed while it was being asked about", async () => {
    // given
    const answer = deferred();
    const input = renderField({ confirmAdd: () => answer.promise });
    await user.type(input, "kafak{Enter}");
    await user.type(input, "rust");

    // when
    answer.resolve(false);

    // then
    await waitFor(() => expect(input).toHaveValue("kafak, rust"));
  });

  it("still validates every candidate before asking about any", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    const input = renderField({
      confirmAdd,
      validate: (candidate) => (candidate.length < 3 ? "Too short." : null),
    });

    // when
    await user.type(input, "ab{Enter}");

    // then
    expect(confirmAdd).not.toHaveBeenCalled();
    expect(screen.getByRole("alert")).toHaveTextContent("Too short.");
  });

  it("reports idle again when adding the confirmed tag throws", async () => {
    // given
    const failure = new Error("host refused");
    const logged = vi.spyOn(console, "error").mockImplementation(() => {});
    const onBusyChange = vi.fn();
    onChange.mockImplementationOnce(() => {
      throw failure;
    });
    const input = renderField({
      confirmAdd: () => Promise.resolve(true),
      onBusyChange,
    });

    // when
    await user.type(input, "kafak{Enter}");

    // then
    await waitFor(() =>
      expect(onBusyChange).toHaveBeenLastCalledWith(false, true),
    );
    expect(logged).toHaveBeenCalledWith(failure);
    logged.mockRestore();
  });
});
