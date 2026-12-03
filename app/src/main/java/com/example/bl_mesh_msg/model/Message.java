package com.example.bl_mesh_msg.model;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

public class Message {

    private String messageId;
    private String senderId;
    private String senderName;
    private String receiverId;
    private String text;
    private int ttl;
    private long timestamp;

    // Constructor for new corporate outbound messages (with senderName & timestamp)
    public Message(String senderId, String senderName, String receiverId, String text, int ttl) {
        this.messageId = UUID.randomUUID().toString();
        this.senderId = senderId;
        this.senderName = senderName != null ? senderName : senderId;
        this.receiverId = receiverId;
        this.text = text;
        this.ttl = ttl;
        this.timestamp = System.currentTimeMillis();
    }

    // Full constructor for reconstructing received/stored messages
    public Message(String messageId, String senderId, String senderName,
                   String receiverId, String text, int ttl, long timestamp) {
        this.messageId = messageId;
        this.senderId = senderId;
        this.senderName = senderName != null ? senderName : senderId;
        this.receiverId = receiverId;
        this.text = text;
        this.ttl = ttl;
        this.timestamp = timestamp;
    }

    // Legacy 4-arg constructor kept for compatibility during migration
    public Message(String senderId, String receiverId, String text, int ttl) {
        this(senderId, senderId, receiverId, text, ttl);
    }

    public String getMessageId() { return messageId; }
    public String getSenderId() { return senderId; }
    public String getSenderName() { return senderName; }
    public String getReceiverId() { return receiverId; }
    public String getText() { return text; }
    public int getTtl() { return ttl; }
    public long getTimestamp() { return timestamp; }

    public void setTtl(int ttl) { this.ttl = ttl; }

    // Convert Message object to JSON string for BLE transmission
    public String toJson() {
        JSONObject jsonObject = new JSONObject();
        try {
            jsonObject.put("messageId", messageId);
            jsonObject.put("senderId", senderId);
            jsonObject.put("senderName", senderName);
            jsonObject.put("receiverId", receiverId);
            jsonObject.put("text", text);
            jsonObject.put("ttl", ttl);
            jsonObject.put("timestamp", timestamp);
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return jsonObject.toString();
    }

    // Reconstruct Message object from received JSON string
    public static Message jsonToMessage(String jsonString) {
        try {
            JSONObject jsonObject = new JSONObject(jsonString);
            String senderId = jsonObject.getString("senderId");
            return new Message(
                    jsonObject.getString("messageId"),
                    senderId,
                    jsonObject.optString("senderName", senderId),
                    jsonObject.getString("receiverId"),
                    jsonObject.getString("text"),
                    jsonObject.getInt("ttl"),
                    jsonObject.optLong("timestamp", System.currentTimeMillis())
            );
        } catch (JSONException e) {
            e.printStackTrace();
            return null;
        }
    }
}