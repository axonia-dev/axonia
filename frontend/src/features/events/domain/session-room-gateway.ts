import type {
  ReleaseMessageType,
  SessionRoom,
} from "@/features/events/domain/session-room";

/** The chat rooms a sent session message may still be posted into. */
export interface SessionRoomGateway {
  listSessionRooms(
    slug: string,
    sessionId: number,
    type: ReleaseMessageType,
  ): Promise<SessionRoom[]>;
  sendToRoom(
    slug: string,
    sessionId: number,
    type: ReleaseMessageType,
    roomId: number,
  ): Promise<SessionRoom[]>;
}
