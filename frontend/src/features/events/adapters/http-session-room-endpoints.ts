import { sessionRoomListSchema } from "@/features/events/domain/session-room";
import type { SessionRoomGateway } from "@/features/events/domain/session-room-gateway";
import { apiFetch } from "@/lib/api-client";
import { buildQuery as query } from "@/lib/query";

export const sessionRoomEndpoints: SessionRoomGateway = {
  async listSessionRooms(slug, sessionId, type) {
    const data = await apiFetch<unknown>(
      `/axonia/communities/${slug}/sessions/${sessionId}/rooms${query({ type })}`,
    );
    return sessionRoomListSchema.parse(data);
  },

  async sendToRoom(slug, sessionId, type, roomId) {
    const data = await apiFetch<unknown>(
      `/axonia/communities/${slug}/sessions/${sessionId}/rooms/${roomId}${query({ type })}`,
      { method: "POST" },
    );
    return sessionRoomListSchema.parse(data);
  },
};
