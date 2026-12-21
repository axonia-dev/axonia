import { z } from "zod";

const UPDATE_STATES = ["CURRENT", "BEHIND", "UNKNOWN"] as const;
export type UpdateState = (typeof UPDATE_STATES)[number];

const UPDATE_REASONS = ["OFF", "UNRELEASED", "UNREACHABLE", "REFUSED"] as const;
export type UpdateReason = (typeof UPDATE_REASONS)[number];

const instant = z.iso.datetime().transform((value) => new Date(value));

export const installationVersionSchema = z.object({
  running: z.object({
    version: z.string().nullable(),
    revision: z.string().nullable(),
    releasedAt: instant.nullable(),
    startedAt: instant,
  }),
  update: z.object({
    // A newer server may name a state or a reason this bundle does not know yet; the dialog then
    // still shows the versions, which is what a mismatched installation most needs.
    state: z.enum(UPDATE_STATES).catch("UNKNOWN"),
    reason: z.enum(UPDATE_REASONS).nullable().catch(null),
    latest: z
      .object({ version: z.string(), publishedAt: instant, url: z.url() })
      .nullable(),
    releasesAhead: z.number().int().nonnegative(),
    checkedAt: instant.nullable(),
  }),
});

export type InstallationVersion = z.infer<typeof installationVersionSchema>;

type ServedBuild = Readonly<{ version: string | null }>;

export type InstallationVersionGateway = Readonly<{
  read: () => Promise<InstallationVersion>;
  /** What the edge serves now, which a tab opened before an upgrade no longer runs. */
  servedBuild: () => Promise<ServedBuild>;
}>;
