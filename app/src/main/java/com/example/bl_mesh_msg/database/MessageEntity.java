package com.example.bl_mesh_msg.database;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "messages")
public class MessageEntity {

    @PrimaryKey
    @NonNull
    public String messageId;

    public String senderId;
    public String senderName;
    public String receiverId;
    public String content;
    public long timestamp;
    public int hopCount;
    public String status; // "SENT", "DELIVERED", "RELAYED"

    public MessageEntity(@NonNull String messageId, String senderId, String senderName,
                         String receiverId, String content, long timestamp,
                         int hopCount, String status) {
        this.messageId = messageId;
        this.senderId = senderId;
        this.senderName = senderName;
        this.receiverId = receiverId;
        this.content = content;
        this.timestamp = timestamp;
        this.hopCount = hopCount;
        this.status = status;
    }
}