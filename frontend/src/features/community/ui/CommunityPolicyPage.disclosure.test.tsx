import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useContributionPolicyQuery,
  useUpdateContributionPolicy,
} from "@/features/community/api/use-contribution-policy";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import {
  useManagementPolicyQuery,
  useUpdateManagementPolicy,
} from "@/features/community/api/use-management-policy";
import { CommunityPolicyPage } from "@/features/community/ui/CommunityPolicyPage";

// Defaults enterprise; see CommunityPolicyPage.hub.test.tsx for the HUB row.
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(() => ({ data: { kind: "ENTERPRISE" } })),
}));
vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: vi.fn(),
}));
vi.mock("@/features/community/api/use-contribution-policy", () => ({
  useContributionPolicyQuery: vi.fn(),
  useUpdateContributionPolicy: vi.fn(),
}));
vi.mock("@/features/community/api/use-management-policy", () => ({
  useManagementPolicyQuery: vi.fn(),
  useUpdateManagementPolicy: vi.fn(),
}));
vi.mock("@/features/community/ui/community-chrome", () => ({
  useCommunityCrumbs: vi.fn(),
}));

const CONTRIBUTION = {
  canStartSeries: false,
  canEditStructure: false,
  canQueueTopics: false,
  canManageSchedule: false,
};

const MANAGEMENT = {
  canEditCommunity: false,
  canManageLookAndFeel: false,
  canManageMembers: false,
  canManageContributionPolicy: false,
  canArchiveCommunity: false,
  canCurateTags: false,
  canViewHealth: false,
  canInviteMembers: false,
  canManageCommunication: false,
  canCreditContributions: false,
  canViewAudience: false,
};

const access = {
  editCommunity: true,
  lookAndFeel: true,
  members: true,
  contributionPolicy: true,
  archive: true,
  managementPolicy: true,
  curation: true,
  health: true,
  invite: true,
  communication: true,
  credit: true,
  audience: true,
  any: true,
  member: true,
  isLoading: false,
};

function renderPage() {
  render(
    <MemoryRouter
      initialEntries={["/communities/backend-guild/settings/policy"]}
    >
      <Routes>
        <Route
          path="/communities/:slug/settings/policy"
          element={<CommunityPolicyPage />}
        />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(useManagementAccess).mockReturnValue(access);
  vi.mocked(useContributionPolicyQuery).mockReturnValue({
    data: CONTRIBUTION,
    isPending: false,
  } as never);
  vi.mocked(useManagementPolicyQuery).mockReturnValue({
    data: MANAGEMENT,
    isPending: false,
  } as never);
  vi.mocked(useUpdateContributionPolicy).mockReturnValue({
    mutateAsync: vi.fn(),
  } as never);
  vi.mocked(useUpdateManagementPolicy).mockReturnValue({
    mutateAsync: vi.fn(),
  } as never);
});

const NOTE = "Also visible to roles with organization-wide health access.";

describe("CommunityPolicyPage health disclosure", () => {
  it("tells an organizer that organization roles also see health, under that axis", () => {
    // when
    renderPage();

    // then
    expect(
      screen.getByRole("switch", { name: "View community health" }),
    ).toHaveAccessibleDescription(NOTE);
  });

  it("notes no other axis", () => {
    // when
    renderPage();

    // then
    expect(screen.getAllByText(NOTE)).toHaveLength(1);
    const described = screen
      .getAllByRole("switch")
      .filter((s) => s.hasAttribute("aria-describedby"));
    expect(described).toEqual([
      screen.getByRole("switch", { name: "View community health" }),
    ]);
  });
});
