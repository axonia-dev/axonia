import { z } from "zod";

const sessionRoomSchema = z.object({
  id: z.number(),
  name: z.string(),
  state: z.enum(["SENT", "SENDING", "SEND_NOW", "SEND_AGAIN", "NOT_SENT"]),
  sentAt: z.string().nullable(),
});

/**
 * The two member-facing session messages an organizer releases, as the wire codes the API
 * takes - the backend's `ReleasableMessage`, narrowed from `MessageType`. The organizer-only
 * awaiting-close nudge is deliberately absent: it stays automatic, so there
 * is no intent to control and nothing to preview.
 */
export type ReleaseMessageType = "session_upcoming" | "session_wrap_up";

export type SessionRoom = z.infer<typeof sessionRoomSchema>;

export const sessionRoomListSchema = z.array(sessionRoomSchema);
