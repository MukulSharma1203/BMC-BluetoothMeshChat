package com.example.bl_mesh_msg.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.database.AppDatabase;
import com.example.bl_mesh_msg.database.AuditLogEntity;
import com.example.bl_mesh_msg.utils.Constants;

import java.util.List;

public class AuditLogActivity extends AppCompatActivity {

    private AppDatabase database;
    private AuditLogAdapter adapter;

    private TextView tvAuditCount;
    private TextView tvEmptyAudit;
    private RecyclerView rvAuditLogs;
    private EditText etAuditSearch;

    private final BroadcastReceiver auditReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshLogs();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audit_log);

        database = AppDatabase.getInstance(this);

        tvAuditCount = findViewById(R.id.tvAuditCount);
        tvEmptyAudit = findViewById(R.id.tvEmptyAudit);
        rvAuditLogs = findViewById(R.id.rvAuditLogs);
        etAuditSearch = findViewById(R.id.etAuditSearch);
        Button btnAuditBack = findViewById(R.id.btnAuditBack);
        Button btnClearAuditLogs = findViewById(R.id.btnClearAuditLogs);

        adapter = new AuditLogAdapter();
        rvAuditLogs.setLayoutManager(new LinearLayoutManager(this));
        rvAuditLogs.setAdapter(adapter);

        btnAuditBack.setOnClickListener(v -> finish());

        btnClearAuditLogs.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Clear Audit Logs")
                    .setMessage("Delete all local compliance logs on this device?")
                    .setPositiveButton("Clear", (dialog, which) -> {
                        database.auditLogDao().clearAllLogs();
                        refreshLogs();
                        Toast.makeText(this, "Audit logs cleared", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        etAuditSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshLogs();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        refreshLogs();
    }

    private void refreshLogs() {
        String rawQuery = etAuditSearch.getText().toString().trim();
        List<AuditLogEntity> results;
        if (rawQuery.isEmpty()) {
            results = database.auditLogDao().getAllLogs();
        } else {
            results = database.auditLogDao().searchLogs("%" + rawQuery + "%");
        }

        adapter.setLogs(results);
        int count = results.size();
        tvAuditCount.setText(count + (count == 1 ? " recorded packet" : " recorded packets"));
        tvEmptyAudit.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        rvAuditLogs.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(Constants.ACTION_AUDIT_UPDATED);
        ContextCompat.registerReceiver(this, auditReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        refreshLogs();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(auditReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }
}