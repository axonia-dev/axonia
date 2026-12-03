import { z } from "zod";

/** A held session whose recorded audience includes the reader. */
export const attendedSessionSchema = z.object({
  sessionId: z.number(),
  communitySlug: z.string(),
  communityName: z.string(),
  title: z.string(),
  scheduledAt: z.string(),
});

export type AttendedSession = z.infer<typeof attendedSessionSchema>;

export interface AttendedSessionParams {
  /** A community's slug; absent reads across the Organization. */
  community?: string;
  page: number;
  size: number;
}
