package com.example.bl_mesh_msg.database;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface UserDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertUser(UserEntity user);

    @Query("SELECT * FROM users WHERE employeeId = :employeeId LIMIT 1")
    UserEntity getUserById(String employeeId);

    @Query("SELECT * FROM users WHERE employeeId = :employeeId AND passwordHash = :passwordHash LIMIT 1")
    UserEntity login(String employeeId, String passwordHash);

    @Query("SELECT * FROM users ORDER BY fullName ASC")
    List<UserEntity> getAllUsers();
}