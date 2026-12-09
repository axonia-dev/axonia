import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { AddTagField } from "@/components/patterns/AddTagField";

let user: ReturnType<typeof userEvent.setup>;
let onAdd: ReturnType<typeof vi.fn<(tag: string, done: () => void) => void>>;

const OPTIONS = [{ id: "kafka", label: "kafka", hint: "4 people" }];

function renderField(confirmAdd: (tag: string) => Promise<boolean>) {
  return render(
    <AddTagField
      label="Add an area"
      placeholder="Add an area, e.g. terraform"
      options={OPTIONS}
      isPending={false}
      onAdd={onAdd}
      confirmAdd={confirmAdd}
    />,
  );
}

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  onAdd = vi.fn();
});

describe("AddTagField - confirmation before a tag", () => {
  it("adds a typed tag once it is confirmed", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    renderField(confirmAdd);

    // when
    await user.type(screen.getByRole("combobox"), "kafak{Enter}");

    // then
    expect(confirmAdd).toHaveBeenCalledExactlyOnceWith("kafak");
    await waitFor(() =>
      expect(onAdd).toHaveBeenCalledExactlyOnceWith(
        "kafak",
        expect.any(Function),
      ),
    );
  });

  it("adds nothing for a refused tag and keeps the text", async () => {
    // given
    renderField(() => Promise.resolve(false));
    const input = screen.getByRole("combobox");

    // when
    await user.type(input, "kafak{Enter}");

    // then
    await waitFor(() => expect(input).toHaveValue("kafak"));
    expect(onAdd).not.toHaveBeenCalled();
  });

  it("asks about the text added with the Add button", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    renderField(confirmAdd);
    await user.type(screen.getByRole("combobox"), "kafak");

    // when
    await user.click(screen.getByRole("button", { name: "Add" }));

    // then
    expect(confirmAdd).toHaveBeenCalledExactlyOnceWith("kafak");
  });

  it("adds a picked option without asking about it", async () => {
    // given
    const confirmAdd = vi.fn(() => Promise.resolve(true));
    renderField(confirmAdd);
    await user.type(screen.getByRole("combobox"), "ka");

    // when
    await user.click(await screen.findByRole("option", { name: /kafka/ }));

    // then
    expect(onAdd).toHaveBeenCalledExactlyOnceWith(
      "kafka",
      expect.any(Function),
    );
    expect(confirmAdd).not.toHaveBeenCalled();
  });

  it("shows the Add button pending while the confirmation is in flight", async () => {
    // given
    renderField(() => new Promise<boolean>(() => {}));

    // when
    await user.type(screen.getByRole("combobox"), "kafak{Enter}");

    // then
    expect(screen.getByRole("button", { name: "Add" })).toHaveAttribute(
      "data-pending",
      "true",
    );
  });

  it("asks only once while a confirmation is in flight", async () => {
    // given
    const confirmAdd = vi.fn(() => new Promise<boolean>(() => {}));
    renderField(confirmAdd);
    await user.type(screen.getByRole("combobox"), "kafak{Enter}");

    // when
    await user.keyboard("{Enter}");

    // then
    expect(confirmAdd).toHaveBeenCalledOnce();
  });
  it("keeps text typed while the tag before it was being asked about", async () => {
    // given
    let answer!: (confirmed: boolean) => void;
    onAdd.mockImplementation((_tag, done) => done());
    renderField(
      () =>
        new Promise<boolean>((resolve) => {
          answer = resolve;
        }),
    );
    const input = screen.getByRole("combobox");
    await user.type(input, "kafak{Enter}");
    await user.clear(input);
    await user.type(input, "rust");

    // when
    answer(true);

    // then
    await waitFor(() => expect(onAdd).toHaveBeenCalled());
    expect(input).toHaveValue("rust");
  });
});
