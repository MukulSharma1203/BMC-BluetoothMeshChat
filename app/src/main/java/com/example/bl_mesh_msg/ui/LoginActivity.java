package com.example.bl_mesh_msg.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.bl_mesh_msg.MainActivity;
import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.database.AppDatabase;
import com.example.bl_mesh_msg.database.UserEntity;
import com.example.bl_mesh_msg.utils.SessionManager;

public class LoginActivity extends AppCompatActivity {

    private EditText etEmployeeId;
    private EditText etPassword;
    private SessionManager sessionManager;
    private AppDatabase database;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        if (sessionManager.isLoggedIn()) {
            navigateToDashboard();
            return;
        }

        setContentView(R.layout.activity_login);
        database = AppDatabase.getInstance(this);

        etEmployeeId = findViewById(R.id.etLoginEmployeeId);
        etPassword = findViewById(R.id.etLoginPassword);
        Button btnLogin = findViewById(R.id.btnLogin);
        TextView tvGoToRegister = findViewById(R.id.tvGoToRegister);

        btnLogin.setOnClickListener(v -> attemptLogin());

        tvGoToRegister.setOnClickListener(v -> {
            startActivity(new Intent(LoginActivity.this, RegisterActivity.class));
        });
    }

    private void attemptLogin() {
        String empId = etEmployeeId.getText().toString().trim().toUpperCase();
        String password = etPassword.getText().toString().trim();

        if (TextUtils.isEmpty(empId)) {
            etEmployeeId.setError("Employee ID is required");
            return;
        }
        if (TextUtils.isEmpty(password)) {
            etPassword.setError("Password is required");
            return;
        }

        String passwordHash = SessionManager.hashPassword(password);
        UserEntity user = database.userDao().login(empId, passwordHash);

        if (user == null) {
            Toast.makeText(this, "Invalid Employee ID or Password", Toast.LENGTH_SHORT).show();
            return;
        }

        sessionManager.createLoginSession(
                user.employeeId,
                user.fullName,
                user.department,
                user.role
        );

        Toast.makeText(this, "Welcome, " + user.fullName, Toast.LENGTH_SHORT).show();
        navigateToDashboard();
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}