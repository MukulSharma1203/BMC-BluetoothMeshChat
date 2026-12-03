package com.example.bl_mesh_msg.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.bl_mesh_msg.MainActivity;
import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.database.AppDatabase;
import com.example.bl_mesh_msg.database.UserEntity;
import com.example.bl_mesh_msg.utils.SessionManager;

public class RegisterActivity extends AppCompatActivity {

    private EditText etEmployeeId;
    private EditText etFullName;
    private EditText etDepartment;
    private EditText etPassword;
    private RadioButton rbAdmin;

    private AppDatabase database;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        database = AppDatabase.getInstance(this);
        sessionManager = new SessionManager(this);

        etEmployeeId = findViewById(R.id.etRegEmployeeId);
        etFullName = findViewById(R.id.etRegFullName);
        etDepartment = findViewById(R.id.etRegDepartment);
        etPassword = findViewById(R.id.etRegPassword);
        rbAdmin = findViewById(R.id.rbAdmin);

        Button btnRegister = findViewById(R.id.btnRegister);
        TextView tvBackToLogin = findViewById(R.id.tvBackToLogin);

        btnRegister.setOnClickListener(v -> attemptRegistration());
        tvBackToLogin.setOnClickListener(v -> finish());
    }

    private void attemptRegistration() {
        String empId = etEmployeeId.getText().toString().trim().toUpperCase();
        String fullName = etFullName.getText().toString().trim();
        String department = etDepartment.getText().toString().trim();
        String password = etPassword.getText().toString().trim();
        String role = rbAdmin.isChecked() ? "ADMIN" : "EMPLOYEE";

        if (TextUtils.isEmpty(empId)) {
            etEmployeeId.setError("Employee ID is required");
            return;
        }
        if (TextUtils.isEmpty(fullName)) {
            etFullName.setError("Full Name is required");
            return;
        }
        if (TextUtils.isEmpty(department)) {
            department = "General";
        }
        if (password.length() < 4) {
            etPassword.setError("Minimum 4 characters required");
            return;
        }

        UserEntity existing = database.userDao().getUserById(empId);
        if (existing != null) {
            etEmployeeId.setError("Employee ID already registered on this device");
            return;
        }

        String passwordHash = SessionManager.hashPassword(password);
        UserEntity newUser = new UserEntity(
                empId,
                fullName,
                department,
                passwordHash,
                role,
                System.currentTimeMillis()
        );

        database.userDao().insertUser(newUser);
        sessionManager.createLoginSession(empId, fullName, department, role);

        Toast.makeText(this, "Account created for " + fullName, Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}