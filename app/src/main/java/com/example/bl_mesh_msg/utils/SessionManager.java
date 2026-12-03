package com.example.bl_mesh_msg.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class SessionManager {

    private static final String PREF_NAME = "BLMeshCorpSession";
    private static final String KEY_IS_LOGGED_IN = "is_logged_in";
    private static final String KEY_EMP_ID = "employee_id";
    private static final String KEY_FULL_NAME = "full_name";
    private static final String KEY_DEPARTMENT = "department";
    private static final String KEY_ROLE = "role";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void createLoginSession(String employeeId, String fullName, String department, String role) {
        prefs.edit()
                .putBoolean(KEY_IS_LOGGED_IN, true)
                .putString(KEY_EMP_ID, employeeId)
                .putString(KEY_FULL_NAME, fullName)
                .putString(KEY_DEPARTMENT, department)
                .putString(KEY_ROLE, role)
                .apply();
    }

    public boolean isLoggedIn() {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    public String getEmployeeId() {
        return prefs.getString(KEY_EMP_ID, "");
    }

    public String getFullName() {
        return prefs.getString(KEY_FULL_NAME, "");
    }

    public String getDepartment() {
        return prefs.getString(KEY_DEPARTMENT, "General");
    }

    public String getRole() {
        return prefs.getString(KEY_ROLE, "EMPLOYEE");
    }

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(getRole());
    }

    public void logout() {
        prefs.edit().clear().apply();
    }

    public static String hashPassword(String plainPassword) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(plainPassword.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            return plainPassword;
        }
    }
}