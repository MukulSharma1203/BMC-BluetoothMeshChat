package com.example.bl_mesh_msg.database;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface MessageDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertMessage(MessageEntity message);

    @Query("SELECT * FROM messages WHERE (senderId = :myId AND receiverId = :peerId) " +
            "OR (senderId = :peerId AND receiverId = :myId) ORDER BY timestamp ASC")
    List<MessageEntity> getConversation(String myId, String peerId);

    @Query("SELECT * FROM messages WHERE receiverId = 'ALL' ORDER BY timestamp ASC")
    List<MessageEntity> getBroadcastMessages();

    @Query("SELECT * FROM messages ORDER BY timestamp ASC")
    List<MessageEntity> getAllMessages();

    @Query("SELECT * FROM messages WHERE senderId = :myId AND status = 'SENT' AND receiverId != 'ALL' ORDER BY timestamp ASC")
    List<MessageEntity> getPendingMessages(String myId);

    @Query("SELECT * FROM messages WHERE senderId = :peerId AND receiverId = :myId AND status != 'READ'")
    List<MessageEntity> getUnreadIncomingMessages(String myId, String peerId);

    @Query("SELECT status FROM messages WHERE messageId = :messageId LIMIT 1")
    String getMessageStatus(String messageId);

    @Query("UPDATE messages SET status = :status WHERE messageId = :messageId")
    void updateMessageStatus(String messageId, String status);

    @Query("SELECT COUNT(*) FROM messages WHERE senderId = :peerId AND receiverId = :myId")
    int getMessageCountFromPeer(String peerId, String myId);
}