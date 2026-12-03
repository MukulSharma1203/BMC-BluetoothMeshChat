package com.example.bl_mesh_msg.mesh;

import android.util.Log;

import com.example.bl_mesh_msg.model.Message;
import com.example.bl_mesh_msg.utils.Constants;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class MessageManager {

    private static final String TAG = "MessageManager";
    private final Set<String> seenMessageIds = Collections.synchronizedSet(new HashSet<>());

    public boolean isDuplicate(String messageId) {
        if (seenMessageIds.contains(messageId)) {
            Log.d(TAG, "Duplicate message detected and dropped: " + messageId);
            return true;
        }
        seenMessageIds.add(messageId);
        return false;
    }

    public boolean processIncomingMessage(Message message, String myEmployeeId) {
        if (message == null || message.getMessageId() == null) {
            return false;
        }

        // 1. Drop duplicates (prevents infinite mesh loops)
        if (isDuplicate(message.getMessageId())) {
            return false;
        }

        // 2. Drop expired packets
        if (message.getTtl() <= 0) {
            Log.d(TAG, "Message TTL expired (<= 0), dropping message: " + message.getMessageId());
            return false;
        }

        return true;
    }

    public boolean isForMe(Message message, String myEmployeeId) {
        if (message == null || message.getReceiverId() == null) return false;
        return message.getReceiverId().equalsIgnoreCase(myEmployeeId)
                || Constants.BROADCAST_ID.equalsIgnoreCase(message.getReceiverId());
    }

    public boolean isBroadcast(Message message) {
        return message != null && Constants.BROADCAST_ID.equalsIgnoreCase(message.getReceiverId());
    }

    public Message prepareForRelay(Message message) {
        int newTtl = message.getTtl() - 1;
        if (newTtl <= 0) {
            Log.d(TAG, "Message TTL reached 0 after decrement. Will not relay.");
            return null;
        }
        return new Message(
                message.getMessageId(),
                message.getSenderId(),
                message.getSenderName(),
                message.getReceiverId(),
                message.getText(),
                newTtl,
                message.getTimestamp()
        );
    }
}