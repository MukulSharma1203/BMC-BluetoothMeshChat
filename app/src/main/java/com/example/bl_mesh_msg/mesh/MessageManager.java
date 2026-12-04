package com.example.bl_mesh_msg.mesh;

import com.example.bl_mesh_msg.model.Message;
import com.example.bl_mesh_msg.utils.Constants;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MessageManager {

    // 7 seconds: blocks immediate broadcast loops while allowing 10-second end-to-end retries
    private static final long SEEN_WINDOW_MS = 7000L;

    private final Map<String, Long> seenMessageTimestamps = new ConcurrentHashMap<>();

    /**
     * Returns true if this messageId was already seen within the active sliding window.
     * Otherwise records the current timestamp and returns false.
     */
    public boolean isDuplicate(String messageId) {
        if (messageId == null || messageId.isEmpty()) {
            return true;
        }

        long now = System.currentTimeMillis();
        pruneExpiredEntries(now);

        Long lastSeen = seenMessageTimestamps.get(messageId);
        if (lastSeen != null && (now - lastSeen) < SEEN_WINDOW_MS) {
            return true;
        }

        seenMessageTimestamps.put(messageId, now);
        return false;
    }

    public boolean processIncomingMessage(Message message, String myEmployeeId) {
        if (message == null || message.getMessageId() == null) {
            return false;
        }
        if (message.getTtl() <= 0) {
            return false;
        }
        return !isDuplicate(message.getMessageId());
    }

    public boolean isBroadcast(Message message) {
        return message != null
                && message.getReceiverId() != null
                && Constants.BROADCAST_ID.equalsIgnoreCase(message.getReceiverId());
    }

    public boolean isForMe(Message message, String myEmployeeId) {
        if (message == null || message.getReceiverId() == null) {
            return false;
        }
        return isBroadcast(message)
                || (myEmployeeId != null && myEmployeeId.equalsIgnoreCase(message.getReceiverId()));
    }

    /**
     * Decrements TTL by 1 while preserving the original messageId and metadata for relaying.
     * Returns null if TTL reaches 0.
     */
    public Message prepareForRelay(Message message) {
        if (message == null) {
            return null;
        }
        int nextTtl = message.getTtl() - 1;
        if (nextTtl <= 0) {
            return null;
        }

        try {
            JSONObject obj = new JSONObject();
            obj.put("messageId", message.getMessageId());
            obj.put("senderId", message.getSenderId());
            obj.put("senderName", message.getSenderName());
            obj.put("receiverId", message.getReceiverId());
            obj.put("text", message.getText());
            obj.put("ttl", nextTtl);
            obj.put("timestamp", message.getTimestamp());
            return Message.jsonToMessage(obj.toString());
        } catch (Exception e) {
            return null;
        }
    }

    private void pruneExpiredEntries(long now) {
        List<String> keys = new ArrayList<>(seenMessageTimestamps.keySet());
        for (String id : keys) {
            Long seenAt = seenMessageTimestamps.get(id);
            if (seenAt != null && (now - seenAt) >= SEEN_WINDOW_MS) {
                seenMessageTimestamps.remove(id);
            }
        }
    }
}