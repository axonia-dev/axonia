import type { SessionRoom } from "@/features/events/domain/session-room";
import { formatReleaseInstant } from "@/features/events/ui/release-copy";

export function roomHint(room: SessionRoom): string {
  switch (room.state) {
    case "SENT":
      return room.sentAt === null
        ? "Sent"
        : `Sent ${formatReleaseInstant(room.sentAt)}`;
    case "SENDING":
      return "Sending";
    case "SEND_NOW":
      return "Send now";
    case "SEND_AGAIN":
      return "Failed, send again";
    case "NOT_SENT":
      return "Not sent";
  }
}

export function isPostable(room: SessionRoom): boolean {
  return room.state === "SEND_NOW" || room.state === "SEND_AGAIN";
}
