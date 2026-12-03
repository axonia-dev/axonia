import { z } from "zod";

const audiencePersonSchema = z.object({
  userId: z.string(),
  name: z.string(),
});

export type AudiencePerson = z.infer<typeof audiencePersonSchema>;

/**
 * Who was actually present at a held session, as far as this reader may know.
 *
 * `attendedCount` is everyone's once recorded; `people` and `guests` reach only a reader allowed to
 * see the named audience, and are null for everyone else rather than filtered here.
 */
export const sessionAudienceSchema = z.object({
  recorded: z.boolean(),
  attendedCount: z.number().nullable(),
  selfAttended: z.boolean(),
  people: z.array(audiencePersonSchema).nullable(),
  guests: z.number().nullable(),
});

export type SessionAudience = z.infer<typeof sessionAudienceSchema>;

/** A whole audience to store: it replaces the people and the guest count at once. */
export interface AudienceInput {
  people: string[];
  guests: number;
}

/** The presenters first, then whoever said they would go, each once. */
export function suggestedAudience(
  presenterIds: readonly string[],
  goingIds: readonly string[],
): string[] {
  return [...new Set([...presenterIds, ...goingIds])];
}
