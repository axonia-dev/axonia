import { act, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { CopyButton } from "@/components/ui/CopyButton";

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe("CopyButton", () => {
  it("shows the given text", () => {
    // when
    render(
      <CopyButton value="x" label="Copy diagnostics" text="Copy diagnostics" />,
    );

    // then
    expect(screen.getByRole("button")).toHaveTextContent("Copy diagnostics");
  });

  it("defaults to Copy", () => {
    // when
    render(<CopyButton value="x" label="Copy the link" />);

    // then
    expect(screen.getByRole("button")).toHaveTextContent(/^Copy$/);
  });

  it("comes back to the given text once the copy has been acknowledged", async () => {
    // given
    vi.useFakeTimers();
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal("navigator", { ...navigator, clipboard: { writeText } });
    render(
      <CopyButton value="x" label="Copy diagnostics" text="Copy diagnostics" />,
    );
    fireEvent.click(screen.getByRole("button"));
    await act(async () => {
      await Promise.resolve();
    });
    const acknowledged = screen.getByRole("button").textContent;

    // when
    act(() => {
      vi.advanceTimersByTime(2000);
    });

    // then
    expect(acknowledged).toBe("Copied");
    expect(screen.getByRole("button")).toHaveTextContent("Copy diagnostics");
  });
});
