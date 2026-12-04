package com.example.bl_mesh_msg;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bl_mesh_msg.mesh.MeshManager;
import com.example.bl_mesh_msg.model.PeerNode;
import com.example.bl_mesh_msg.service.MeshForegroundService;
import com.example.bl_mesh_msg.ui.AuditLogActivity;
import com.example.bl_mesh_msg.ui.ChatActivity;
import com.example.bl_mesh_msg.ui.LoginActivity;
import com.example.bl_mesh_msg.ui.PeerAdapter;
import com.example.bl_mesh_msg.utils.Constants;
import com.example.bl_mesh_msg.utils.SessionManager;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 101;

    private SessionManager sessionManager;
    private MeshManager meshManager;
    private PeerAdapter peerAdapter;

    private TextView tvHeaderName;
    private TextView tvHeaderMeta;
    private TextView tvMeshStatus;
    private TextView tvPeerCountSummary;
    private TextView tvEmptyPeers;
    private EditText etManualTargetId;
    private RecyclerView rvPeers;

    private final BroadcastReceiver meshBroadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();
            if (Constants.ACTION_PEERS_UPDATED.equals(action)) {
                refreshPeerList();
            } else if (Constants.ACTION_MESSAGE_RECEIVED.equals(action)) {
                String senderId = intent.getStringExtra(Constants.EXTRA_SENDER_ID);
                String text = intent.getStringExtra(Constants.EXTRA_MESSAGE_TEXT);
                Toast.makeText(MainActivity.this, "New message from " + senderId + ": " + text, Toast.LENGTH_SHORT).show();
                refreshPeerList();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            redirectToLogin();
            return;
        }

        setContentView(R.layout.activity_main);
        meshManager = MeshManager.getInstance(this);

        initViews();
        checkAndStartMeshService();
    }

    private void initViews() {
        tvHeaderName = findViewById(R.id.tvHeaderName);
        tvHeaderMeta = findViewById(R.id.tvHeaderMeta);
        tvMeshStatus = findViewById(R.id.tvMeshStatus);
        tvPeerCountSummary = findViewById(R.id.tvPeerCountSummary);
        tvEmptyPeers = findViewById(R.id.tvEmptyPeers);
        etManualTargetId = findViewById(R.id.etManualTargetId);
        rvPeers = findViewById(R.id.rvPeers);

        Button btnLogout = findViewById(R.id.btnLogout);
        Button btnToggleMesh = findViewById(R.id.btnToggleMesh);
        Button btnManualChat = findViewById(R.id.btnManualChat);
        Button btnOpenAuditLogs = findViewById(R.id.btnOpenAuditLogs);
        MaterialCardView cardBroadcastChannel = findViewById(R.id.cardBroadcastChannel);

        tvHeaderName.setText(sessionManager.getFullName());
        tvHeaderMeta.setText(sessionManager.getEmployeeId() + " • "
                + sessionManager.getDepartment() + " • " + sessionManager.getRole());

        if (sessionManager.isAdmin()) {
            btnOpenAuditLogs.setVisibility(View.VISIBLE);
            btnOpenAuditLogs.setOnClickListener(v -> {
                startActivity(new Intent(MainActivity.this, AuditLogActivity.class));
            });
        }

        peerAdapter = new PeerAdapter(peer -> {
            openChat(peer.getEmployeeId(), peer.getFullName());
        });
        rvPeers.setLayoutManager(new LinearLayoutManager(this));
        rvPeers.setAdapter(peerAdapter);

        cardBroadcastChannel.setOnClickListener(v -> {
            openChat(Constants.BROADCAST_ID, "# Company-Wide Broadcast");
        });

        btnManualChat.setOnClickListener(v -> {
            String targetId = etManualTargetId.getText().toString().trim().toUpperCase();
            if (TextUtils.isEmpty(targetId)) {
                etManualTargetId.setError("Enter an Employee ID");
                return;
            }
            if (targetId.equalsIgnoreCase(sessionManager.getEmployeeId())) {
                Toast.makeText(this, "You cannot message your own Employee ID", Toast.LENGTH_SHORT).show();
                return;
            }

            PeerNode existingPeer = meshManager.getPeerByEmployeeId(targetId);
            String targetName = (existingPeer != null && existingPeer.getFullName() != null)
                    ? existingPeer.getFullName()
                    : targetId;

            etManualTargetId.setText("");
            openChat(targetId, targetName);
        });

        btnToggleMesh.setOnClickListener(v -> {
            meshManager.stopMesh();
            checkAndStartMeshService();
            Toast.makeText(this, "BLE Mesh Radio restarted", Toast.LENGTH_SHORT).show();
        });

        btnLogout.setOnClickListener(v -> {
            stopService(new Intent(this, MeshForegroundService.class));
            meshManager.stopMesh();
            sessionManager.logout();
            redirectToLogin();
        });
    }

    private void openChat(String targetId, String targetName) {
        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_TARGET_ID, targetId);
        intent.putExtra(ChatActivity.EXTRA_TARGET_NAME, targetName);
        startActivity(intent);
    }

    private void refreshPeerList() {
        if (meshManager == null) return;
        List<PeerNode> directoryPeers = meshManager.getDirectoryPeers();
        peerAdapter.updatePeers(directoryPeers);

        int onlineCount = 0;
        for (PeerNode peer : directoryPeers) {
            if (peer.isOnline()) {
                onlineCount++;
            }
        }

        tvPeerCountSummary.setText(onlineCount + (onlineCount == 1 ? " colleague online in mesh" : " colleagues online in mesh"));
        tvEmptyPeers.setVisibility(directoryPeers.isEmpty() ? View.VISIBLE : View.GONE);
        rvPeers.setVisibility(directoryPeers.isEmpty() ? View.GONE : View.VISIBLE);

        if (meshManager.isRunning()) {
            tvMeshStatus.setText("Mesh Radio: Active & Advertising");
        } else {
            tvMeshStatus.setText("Mesh Radio: Standby");
        }
    }

    private void checkAndStartMeshService() {
        List<String> missingPermissions = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }

        if (!missingPermissions.isEmpty()) {
            ActivityCompat.requestPermissions(
                    this,
                    missingPermissions.toArray(new String[0]),
                    PERMISSION_REQUEST_CODE
            );
        } else {
            startMeshForegroundService();
        }
    }

    private void startMeshForegroundService() {
        Intent serviceIntent = new Intent(this, MeshForegroundService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
        meshManager.startMesh(sessionManager.getEmployeeId(), sessionManager.getFullName());
        refreshPeerList();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            startMeshForegroundService();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Constants.ACTION_PEERS_UPDATED);
        filter.addAction(Constants.ACTION_MESSAGE_RECEIVED);
        ContextCompat.registerReceiver(this, meshBroadcastReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        refreshPeerList();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(meshBroadcastReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}