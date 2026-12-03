package com.example.bl_mesh_msg.database;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "users")
public class UserEntity {

    @PrimaryKey
    @NonNull
    public String employeeId;

    public String fullName;
    public String department;
    public String passwordHash;
    public String role; // "EMPLOYEE" or "ADMIN"
    public long createdAt;

    public UserEntity(@NonNull String employeeId, String fullName, String department,
                      String passwordHash, String role, long createdAt) {
        this.employeeId = employeeId;
        this.fullName = fullName;
        this.department = department;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = createdAt;
    }
}