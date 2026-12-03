package com.example.bl_mesh_msg.database;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface AuditLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertLog(AuditLogEntity log);

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    List<AuditLogEntity> getAllLogs();

    @Query("SELECT * FROM audit_logs WHERE senderId LIKE :query OR receiverId LIKE :query " +
            "OR senderName LIKE :query OR content LIKE :query ORDER BY timestamp DESC")
    List<AuditLogEntity> searchLogs(String query);

    @Query("DELETE FROM audit_logs")
    void clearAllLogs();
}