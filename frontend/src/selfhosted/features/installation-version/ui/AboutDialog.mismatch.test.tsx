import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { useServedBuild } from "@/selfhosted/features/installation-version/api/use-installation-version";
import { CURRENT } from "@/selfhosted/features/installation-version/domain/installation-version.test-helpers";
import {
  FAILED,
  renderAbout,
} from "@/selfhosted/features/installation-version/ui/about-dialog.test-helpers";

vi.mock(
  "@/selfhosted/features/installation-version/api/use-installation-version",
  () => ({ useInstallationVersion: vi.fn(), useServedBuild: vi.fn() }),
);

vi.mock(
  "@/selfhosted/features/installation-version/domain/browser-build",
  () => ({ BROWSER_BUILD: { version: "0.6.0", revision: null } }),
);

const AT_0_7_0 = CURRENT;

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("AboutDialog when the parts run different versions", () => {
  it("asks the edge what it serves only when the tab and the server differ", () => {
    // when
    renderAbout({ version: AT_0_7_0, served: "0.7.0" });

    // then
    expect(vi.mocked(useServedBuild)).toHaveBeenLastCalledWith(true);
  });

  it("offers a reload to a tab the edge has moved past", async () => {
    // given
    const reload = vi.fn();
    vi.stubGlobal("location", { ...window.location, reload });
    renderAbout({ version: AT_0_7_0, served: "0.7.0" });

    // when
    await userEvent.click(screen.getByRole("button", { name: "Reload" }));

    // then
    expect(screen.getByText("This tab runs 0.6.0.")).toBeInTheDocument();
    expect(reload).toHaveBeenCalledOnce();
  });

  it("names both versions when the edge and the server differ", () => {
    // when
    renderAbout({ version: AT_0_7_0, served: "0.6.0" });

    // then
    expect(
      screen.getByText("Edge runs 0.6.0, server runs 0.7.0."),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Reload" }),
    ).not.toBeInTheDocument();
  });

  it("names only the tab and the server when the edge could not say what it serves", () => {
    // when
    renderAbout({ version: AT_0_7_0, served: FAILED });

    // then
    expect(
      screen.getByText("This tab runs 0.6.0, server runs 0.7.0."),
    ).toBeInTheDocument();
    expect(screen.queryByText(/^Edge runs/)).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Reload" }),
    ).not.toBeInTheDocument();
  });

  it("does not ask the edge when the tab and the server agree", () => {
    // when
    renderAbout({
      version: {
        ...AT_0_7_0,
        running: { ...AT_0_7_0.running, version: "0.6.0" },
      },
    });

    // then
    expect(vi.mocked(useServedBuild)).toHaveBeenLastCalledWith(false);
    expect(screen.queryByText(/runs/)).not.toBeInTheDocument();
  });

  it.each(["0.7.0", "0.6.0", FAILED, undefined] as const)(
    "never says the parts match, whatever the edge serves (%s)",
    (served) => {
      // when
      const { baseElement } = renderAbout({ version: AT_0_7_0, served });

      // then
      expect(baseElement).not.toHaveTextContent(/match/i);
    },
  );

  it("waits for the edge before saying which part differs", () => {
    // when
    renderAbout({ version: AT_0_7_0 });

    // then
    expect(screen.queryByText(/runs/)).not.toBeInTheDocument();
  });
});
