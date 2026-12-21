import { screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import {
  BEHIND,
  CURRENT,
  unknown,
  UNRELEASED,
} from "@/selfhosted/features/installation-version/domain/installation-version.test-helpers";
import { renderAbout } from "@/selfhosted/features/installation-version/ui/about-dialog.test-helpers";

vi.mock(
  "@/selfhosted/features/installation-version/api/use-installation-version",
  () => ({ useInstallationVersion: vi.fn(), useServedBuild: vi.fn() }),
);

vi.mock(
  "@/selfhosted/features/installation-version/domain/browser-build",
  () => ({ BROWSER_BUILD: { version: "0.7.0", revision: null } }),
);

const RELEASE_NOTES = /release notes/i;

describe("AboutDialog", () => {
  it("shows the running version, its release and when the server started", () => {
    // when
    renderAbout({ version: CURRENT });

    // then
    expect(
      screen.getByRole("dialog", { name: "About axonia" }),
    ).toBeInTheDocument();
    expect(screen.getByText("0.7.0")).toBeInTheDocument();
    expect(screen.getByText("Self-hosted")).toBeInTheDocument();
    expect(screen.getByText("Released 18 Nov 2026")).toBeInTheDocument();
    expect(screen.getByText("9f2c41a")).toBeInTheDocument();
    expect(screen.getByText("Up since")).toBeInTheDocument();
  });

  it("reads up to date, with when it was checked and the running release's notes", () => {
    // when
    renderAbout({ version: CURRENT });

    // then
    expect(screen.getByText("Up to date")).toBeInTheDocument();
    expect(screen.getByText(/^Checked /)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: RELEASE_NOTES })).toHaveAttribute(
      "href",
      "https://github.com/axonia-dev/axonia/releases/tag/v0.7.0",
    );
  });

  it("never reads a check as in the future when the server's clock runs ahead", () => {
    // when
    renderAbout({
      version: {
        ...CURRENT,
        update: {
          ...CURRENT.update,
          checkedAt: new Date("2999-01-01T00:00:00Z"),
        },
      },
    });

    // then
    expect(screen.getByText("Checked just now")).toBeInTheDocument();
  });

  it("offers what is new in the latest release when behind, and no release notes", () => {
    // when
    const { baseElement } = renderAbout({ version: BEHIND });

    // then
    expect(screen.getByText("Update available")).toBeInTheDocument();
    expect(screen.getByText("0.9.1")).toBeInTheDocument();
    expect(screen.getByText("Released 15 Dec 2026")).toBeInTheDocument();
    expect(screen.getByText("3 releases ahead")).toBeInTheDocument();
    const whatsNew = screen.getByRole("link", { name: /what’s new/i });
    expect(whatsNew).toHaveAttribute("href", BEHIND.update.latest!.url);
    expect(whatsNew).toHaveAttribute("target", "_blank");
    expect(whatsNew).toHaveAttribute("rel", "noreferrer");
    expect(
      screen.queryByRole("link", { name: RELEASE_NOTES }),
    ).not.toBeInTheDocument();
    expect(baseElement).not.toHaveTextContent("AXONIA_VERSION");
  });

  it("counts a single release ahead in the singular", () => {
    // when
    renderAbout({
      version: { ...BEHIND, update: { ...BEHIND.update, releasesAhead: 1 } },
    });

    // then
    expect(screen.getByText("1 release ahead")).toBeInTheDocument();
  });

  it.each([
    ["UNREACHABLE", "github.com unreachable from the server"],
    ["REFUSED", "github.com refused the request"],
  ] as const)("says why the check is unavailable (%s)", (reason, detail) => {
    // when
    renderAbout({ version: unknown(reason) });

    // then
    expect(screen.getByText("Update check unavailable")).toBeInTheDocument();
    expect(screen.getByText(detail)).toBeInTheDocument();
  });

  it("says the check is unavailable when the server names no reason", () => {
    // given
    const version = unknown("UNREACHABLE");

    // when
    renderAbout({
      version: { ...version, update: { ...version.update, reason: null } },
    });

    // then
    expect(screen.getByText("Update check unavailable")).toBeInTheDocument();
    expect(screen.queryByText(/github\.com/)).not.toBeInTheDocument();
  });

  it("says the update check is off", () => {
    // when
    renderAbout({ version: unknown("OFF") });

    // then
    expect(screen.getByText("Update check off")).toBeInTheDocument();
  });

  it("runs no update check for an unreleased build, and offers no release notes", () => {
    // when
    renderAbout({ version: UNRELEASED });

    // then
    expect(screen.getAllByText("unreleased")).not.toHaveLength(0);
    expect(
      screen.getByText("No update check for an unreleased build"),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: RELEASE_NOTES }),
    ).not.toBeInTheDocument();
  });

  it.each([
    CURRENT,
    BEHIND,
    unknown("UNREACHABLE"),
    unknown("REFUSED"),
    unknown("OFF"),
    UNRELEASED,
  ])("never says the parts match", (version) => {
    // when
    const { baseElement } = renderAbout({ version, served: "0.7.0" });

    // then
    expect(baseElement).not.toHaveTextContent(/match/i);
  });

  it("copies the diagnostics", () => {
    // when
    renderAbout({ version: CURRENT });

    // then
    expect(
      screen.getByRole("button", { name: "Copy diagnostics" }),
    ).toHaveTextContent("Copy diagnostics");
  });

  it("offers to ask again when the version did not load", () => {
    // when
    renderAbout({ failed: true });

    // then
    expect(screen.getByRole("alert")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /try again/i }),
    ).toBeInTheDocument();
  });

  it("shows the browser's own version while the server has not answered", () => {
    // when
    renderAbout({});

    // then
    expect(screen.getByText("0.7.0")).toBeInTheDocument();
    expect(screen.queryByText("Up to date")).not.toBeInTheDocument();
  });
});
