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

    @Query("UPDATE messages SET status = :status WHERE messageId = :messageId")
    void updateMessageStatus(String messageId, String status);

    @Query("SELECT COUNT(*) FROM messages WHERE senderId = :peerId AND receiverId = :myId")
    int getMessageCountFromPeer(String peerId, String myId);
}