import { useState } from "react";

import { notifyError } from "@/components/ui/toast";
import {
  useSendToRoom,
  useSessionRooms,
} from "@/features/events/api/use-session-rooms";
import type { SessionRoom } from "@/features/events/domain/session-room";
import { eventsErrorMessage } from "@/features/events/events-errors";
import type { SessionRelease } from "@/features/events/ui/release-chip";

const NO_ROOMS: SessionRoom[] = [];

/** The rooms of a sent release, read only while its menu is open, and the action that posts to one. */
export function useReleaseRooms(
  slug: string,
  sessionId: number,
  release: SessionRelease,
) {
  const [menuOpen, setMenuOpen] = useState(false);
  const type = release.preview.messageType;
  const rooms = useSessionRooms(
    slug,
    sessionId,
    type,
    menuOpen && release.status.state === "SENT",
  ).data;
  const send = useSendToRoom(slug, sessionId, type);

  function sendTo(roomId: number) {
    send.mutate(roomId, {
      onError: (error: unknown) => notifyError(eventsErrorMessage(error)),
    });
  }

  return {
    rooms: rooms ?? NO_ROOMS,
    setMenuOpen,
    sendTo,
    isPending: send.isPending,
  };
}
