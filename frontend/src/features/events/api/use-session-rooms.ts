import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { httpEventsGateway } from "@/features/events/adapters/http-events-gateway";
import { sessionKeys } from "@/features/events/api/query-keys";
import type { ReleaseMessageType } from "@/features/events/domain/session-room";
import { ApiError } from "@/lib/api-client";

const gateway = httpEventsGateway;
const CONFLICT = 409;
const NOT_FOUND = 404;

export function useSessionRooms(
  slug: string,
  sessionId: number,
  type: ReleaseMessageType,
  enabled: boolean,
) {
  return useQuery({
    queryKey: sessionKeys.rooms(sessionId, type),
    queryFn: () => gateway.listSessionRooms(slug, sessionId, type),
    // A room's delivery moves on its own, so every open reads fresh.
    staleTime: 0,
    enabled,
  });
}

/** A 409 means the rooms moved on since they were read, so they are re-read quietly; a 404 is re-read and reported. */
export function useSendToRoom(
  slug: string,
  sessionId: number,
  type: ReleaseMessageType,
) {
  const client = useQueryClient();
  const key = sessionKeys.rooms(sessionId, type);
  return useMutation({
    mutationFn: async (roomId: number) => {
      try {
        return await gateway.sendToRoom(slug, sessionId, type, roomId);
      } catch (error) {
        if (error instanceof ApiError && error.status === CONFLICT) {
          await client.invalidateQueries({ queryKey: key });
          return null;
        }
        if (error instanceof ApiError && error.status === NOT_FOUND) {
          await client.invalidateQueries({ queryKey: key });
        }
        throw error;
      }
    },
    onSuccess: (rooms) => {
      if (rooms !== null) client.setQueryData(key, rooms);
    },
  });
}
