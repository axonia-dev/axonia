import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { useInstallationVersion } from "@/selfhosted/features/installation-version/api/use-installation-version";
import {
  BEHIND,
  CURRENT,
  unknown,
  UNRELEASED,
} from "@/selfhosted/features/installation-version/domain/installation-version.test-helpers";
import { VersionMenuRow } from "@/selfhosted/features/installation-version/ui/VersionMenuRow";

vi.mock(
  "@/selfhosted/features/installation-version/api/use-installation-version",
  () => ({ useInstallationVersion: vi.fn() }),
);

vi.mock(
  "@/selfhosted/features/installation-version/domain/browser-build",
  () => ({ BROWSER_BUILD: { version: "0.6.0", revision: null } }),
);

const mockUseInstallationVersion = vi.mocked(useInstallationVersion);

function answer(data: unknown) {
  mockUseInstallationVersion.mockReturnValue({ data } as never);
}

function visibleText(container: HTMLElement): string {
  const copy = container.cloneNode(true) as HTMLElement;
  copy.querySelectorAll(".sr-only").forEach((hidden) => hidden.remove());
  return copy.textContent;
}

function dot(): Element | null {
  return screen
    .getByText("Self-hosted")
    .parentElement!.querySelector("[aria-hidden]");
}

describe("VersionMenuRow", () => {
  it("colours the dot green on the latest release", () => {
    // given
    answer(CURRENT);

    // when
    render(<VersionMenuRow />);

    // then
    expect(dot()).toHaveClass("bg-success");
    expect(screen.getByText(", Up to date")).toHaveClass("sr-only");
  });

  it("colours the dot primary when behind, and keeps the same text", () => {
    // given
    answer(BEHIND);

    // when
    const { container } = render(<VersionMenuRow />);

    // then
    expect(dot()).toHaveClass("bg-primary");
    expect(visibleText(container)).toBe("Self-hostedv0.7.0");
    expect(screen.getByText(", Update available")).toHaveClass("sr-only");
  });

  it("mutes the dot when the update state is unknown", () => {
    // given
    answer(unknown("UNREACHABLE"));

    // when
    render(<VersionMenuRow />);

    // then
    expect(dot()).toHaveClass("bg-muted-foreground/50");
    expect(screen.getByText(", Update check unavailable")).toHaveClass(
      "sr-only",
    );
  });

  it("reads unreleased without a version", () => {
    // given
    answer(UNRELEASED);

    // when
    render(<VersionMenuRow />);

    // then
    expect(screen.getByText("unreleased")).toBeInTheDocument();
  });

  it("shows the bundle's own version, with a muted dot, until the server answers", () => {
    // given
    answer(undefined);

    // when
    render(<VersionMenuRow />);

    // then
    expect(screen.getByText("v0.6.0")).toBeInTheDocument();
    expect(dot()).toHaveClass("bg-muted-foreground/50");
    expect(document.querySelector(".sr-only")).toBeNull();
  });
});
