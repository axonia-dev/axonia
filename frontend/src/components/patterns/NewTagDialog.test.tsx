import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";

import { NewTagDialog } from "@/components/patterns/NewTagDialog";

function renderDialog() {
  const onCancel = vi.fn();
  const onAdd = vi.fn();
  render(
    <NewTagDialog isOpen candidate="kafak" onCancel={onCancel} onAdd={onAdd} />,
  );
  return { onCancel, onAdd };
}

describe("NewTagDialog", () => {
  it("renders the question, the statement and both buttons", () => {
    // when
    renderDialog();

    // then
    expect(screen.getByText("Add a new tag?")).toBeInTheDocument();
    expect(
      screen.getByText("“kafak” is not a tag in this community yet."),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Add kafak" })).toBeVisible();
  });

  it("focuses Cancel when it opens", () => {
    // when
    renderDialog();

    // then
    expect(screen.getByRole("button", { name: "Cancel" })).toHaveFocus();
  });

  it("cancels on Escape", async () => {
    // given
    const { onCancel, onAdd } = renderDialog();

    // when
    await userEvent.keyboard("{Escape}");

    // then
    expect(onCancel).toHaveBeenCalledTimes(1);
    expect(onAdd).not.toHaveBeenCalled();
  });

  it("adds on the Add button", async () => {
    // given
    const { onAdd } = renderDialog();

    // when
    await userEvent.click(screen.getByRole("button", { name: "Add kafak" }));

    // then
    expect(onAdd).toHaveBeenCalledTimes(1);
  });

  it("renders nothing while closed", () => {
    // when
    render(
      <NewTagDialog
        isOpen={false}
        candidate="kafak"
        onCancel={vi.fn()}
        onAdd={vi.fn()}
      />,
    );

    // then
    expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  });
});
