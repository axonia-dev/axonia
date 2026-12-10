import { Check, Hash, LoaderCircle, Send } from "lucide-react";

import {
  MenuItem,
  MenuNote,
  MenuSeparator,
  MenuStaticRow,
} from "@/components/ui/Menu";
import type { SessionRoom } from "@/features/events/domain/session-room";
import { isPostable, roomHint } from "@/features/events/ui/release-rooms-copy";

function RoomGlyph({ room }: Readonly<{ room: SessionRoom }>) {
  const className = "size-3.5 shrink-0";
  if (room.state === "SENT")
    return <Check aria-hidden className={`${className} text-success`} />;
  if (room.state === "SENDING")
    return (
      <LoaderCircle
        aria-hidden
        className={`${className} text-muted-foreground animate-spin motion-reduce:animate-none`}
      />
    );
  if (isPostable(room))
    return <Send aria-hidden className={`${className} text-primary-ink`} />;
  return <Hash aria-hidden className={`${className} text-muted-foreground`} />;
}

function RoomLines({ room }: Readonly<{ room: SessionRoom }>) {
  return (
    <>
      <RoomGlyph room={room} />
      <span className="flex min-w-0 flex-col">
        <span className="truncate">{room.name}</span>
        <span
          className={
            isPostable(room)
              ? "text-primary-ink text-xs font-medium"
              : "text-muted-foreground text-xs"
          }
        >
          {roomHint(room)}
        </span>
      </span>
    </>
  );
}

export function roomsSection(
  rooms: SessionRoom[],
  isPending: boolean,
  separated: boolean,
  onSend: (roomId: number) => void,
) {
  if (rooms.length === 0) return null;
  return (
    <>
      {separated && <MenuSeparator />}
      <MenuNote>Rooms</MenuNote>
      {rooms.map((room) =>
        isPostable(room) ? (
          <MenuItem
            key={room.id}
            id={`room-${room.id}`}
            isDisabled={isPending}
            shouldCloseOnSelect={false}
            onAction={() => onSend(room.id)}
          >
            <RoomLines room={room} />
          </MenuItem>
        ) : (
          <MenuStaticRow key={room.id}>
            <RoomLines room={room} />
          </MenuStaticRow>
        ),
      )}
    </>
  );
}
