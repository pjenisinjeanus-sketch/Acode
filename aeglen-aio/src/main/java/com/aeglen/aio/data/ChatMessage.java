package com.aeglen.aio.data;

/** One chat line observed by the client. */
public record ChatMessage(ChatType type, String sender, String text, long tick) {

    public enum ChatType { PUBLIC, PRIVATE, CLAN, GAME, TRADE }

    public ChatMessage {
        if (type == null || sender == null || text == null) {
            throw new IllegalArgumentException("type, sender and text required (use \"\" for system sender)");
        }
    }
}
