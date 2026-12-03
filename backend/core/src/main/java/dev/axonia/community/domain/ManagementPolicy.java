package dev.axonia.community.domain;

public record ManagementPolicy(boolean canEditCommunity, boolean canManageLookAndFeel, boolean canManageMembers,
        boolean canManageContributionPolicy, boolean canArchiveCommunity, boolean canCurateTags, boolean canViewHealth,
        boolean canInviteMembers, boolean canManageCommunication, boolean canCreditContributions,
        boolean canViewAudience) {

    public static ManagementPolicy curated() {

        return new ManagementPolicy(false, false, false, false, false, false, false, false, false, false, false);
    }
}
