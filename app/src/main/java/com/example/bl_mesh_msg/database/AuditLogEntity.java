package com.example.bl_mesh_msg.database;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "audit_logs")
public class AuditLogEntity {

    @PrimaryKey(autoGenerate = true)
    public int id;

    public String messageId;
    public String senderId;
    public String senderName;
    public String receiverId;
    public String content;
    public String actionType; // "ORIGINATED", "RECEIVED", "RELAYED"
    public String recordedByNodeId;
    public int ttlRemaining;
    public long timestamp;

    public AuditLogEntity(String messageId, String senderId, String senderName,
                          String receiverId, String content, String actionType,
                          String recordedByNodeId, int ttlRemaining, long timestamp) {
        this.messageId = messageId;
        this.senderId = senderId;
        this.senderName = senderName;
        this.receiverId = receiverId;
        this.content = content;
        this.actionType = actionType;
        this.recordedByNodeId = recordedByNodeId;
        this.ttlRemaining = ttlRemaining;
        this.timestamp = timestamp;
    }
}