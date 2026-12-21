import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { EditionSlots } from "@/edition";
import { EditionProvider } from "@/edition-context";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";
import { openSlots } from "@/open-slots";
import { ThemeProvider } from "@/theme/ThemeProvider";

// Split out of AccountMenu.test.tsx (300-line ceiling): the installation version row an edition
// contributes at the foot of the menu.

vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { preferred_username: "alice", sub: "sub-1" } },
    signoutRedirect: vi.fn(),
  }),
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => ({ data: undefined }),
}));

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({ data: undefined }),
}));

function wrapper({ children }: { children: ReactNode }) {
  return (
    <ThemeProvider>
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>{children}</MemoryRouter>
      </QueryClientProvider>
    </ThemeProvider>
  );
}

const prefetched = vi.fn();

function Prefetch() {
  prefetched();
  return null;
}

function MenuRow() {
  return <span>Probe v1.2.3</span>;
}

function AboutDialog({ isOpen }: Readonly<{ isOpen: boolean }>) {
  return isOpen ? <p>About probe</p> : null;
}

const withVersion: EditionSlots = {
  ...openSlots,
  InstallationVersion: { Prefetch, MenuRow, AboutDialog },
};

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

async function openMenu(edition: EditionSlots) {
  render(
    <EditionProvider edition={edition}>
      <AccountMenu />
    </EditionProvider>,
    { wrapper },
  );
  await user.click(screen.getByRole("button", { name: /account/i }));
}

describe("AccountMenu installation version", () => {
  it("renders no version row without the slot", async () => {
    // when
    await openMenu(openSlots);

    // then
    expect(screen.getAllByRole("menuitem").at(-1)).toHaveTextContent(
      /log out/i,
    );
  });

  it("reads the version before the menu first opens", () => {
    // when
    render(
      <EditionProvider edition={withVersion}>
        <AccountMenu />
      </EditionProvider>,
      { wrapper },
    );

    // then
    expect(prefetched).toHaveBeenCalled();
    expect(screen.queryByRole("menu")).not.toBeInTheDocument();
  });

  it("puts the version row last", async () => {
    // when
    await openMenu(withVersion);

    // then
    expect(screen.getAllByRole("menuitem").at(-1)).toHaveTextContent(
      "Probe v1.2.3",
    );
  });

  it("opens the about dialog when the version row is chosen", async () => {
    // given
    await openMenu(withVersion);

    // when
    await user.click(screen.getByRole("menuitem", { name: "Probe v1.2.3" }));

    // then
    expect(screen.getByText("About probe")).toBeInTheDocument();
    expect(screen.queryByRole("menu")).not.toBeInTheDocument();
  });
});
