package dev.axonia.communication.api;

public interface ChatRoomCatchUpPort {

    /** Posts the already sent message into one room that missed it; the caller has checked the room's community. */
    RoomCatchUp sendToRoom(MessageType type, String subjectRef, long destinationId);
}
