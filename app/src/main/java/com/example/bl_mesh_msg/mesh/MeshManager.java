package com.example.bl_mesh_msg.mesh;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.bl_mesh_msg.ble.BLEAdvertiser;
import com.example.bl_mesh_msg.ble.BLEScanner;
import com.example.bl_mesh_msg.ble.GattClient;
import com.example.bl_mesh_msg.ble.GattServer;
import com.example.bl_mesh_msg.database.AppDatabase;
import com.example.bl_mesh_msg.database.AuditLogEntity;
import com.example.bl_mesh_msg.database.MessageEntity;
import com.example.bl_mesh_msg.model.Message;
import com.example.bl_mesh_msg.model.PeerNode;
import com.example.bl_mesh_msg.utils.Constants;
import com.example.bl_mesh_msg.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MeshManager implements GattServer.ServerListener, BLEScanner.PeerDiscoveryListener {

    private static final String TAG = "MeshManager";
    private static volatile MeshManager INSTANCE;

    public interface MeshEventListener {
        void onMessageReceived(Message message);
        void onPeerDiscovered(String identifier);
        void onLogUpdate(String log);
    }

    private final Context context;
    private String myEmployeeId;
    private String myFullName;

    private final BLEAdvertiser advertiser;
    private final BLEScanner scanner;
    private final GattServer gattServer;
    private final GattClient gattClient;
    private final MessageManager messageManager;
    private final AppDatabase database;

    // Keyed by Employee ID (eliminates duplicate peers caused by MAC randomization)
    private final Map<String, PeerNode> activePeers = new ConcurrentHashMap<>();
    private final Handler cleanupHandler = new Handler(Looper.getMainLooper());
    private MeshEventListener listener;
    private boolean isRunning = false;

    private final Runnable peerCleanupRunnable = new Runnable() {
        @Override
        public void run() {
            pruneExpiredPeers();
            if (isRunning) {
                cleanupHandler.postDelayed(this, 3000L);
            }
        }
    };

    public static MeshManager getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (MeshManager.class) {
                if (INSTANCE == null) {
                    SessionManager session = new SessionManager(context);
                    String empId = session.isLoggedIn() ? session.getEmployeeId() : "UNASSIGNED";
                    String name = session.isLoggedIn() ? session.getFullName() : "Employee";
                    INSTANCE = new MeshManager(context.getApplicationContext(), empId, name);
                }
            }
        }
        return INSTANCE;
    }

    public MeshManager(Context context, String myEmployeeId, String myFullName) {
        this.context = context.getApplicationContext();
        this.myEmployeeId = myEmployeeId;
        this.myFullName = myFullName;
        this.advertiser = new BLEAdvertiser();
        this.scanner = new BLEScanner();
        this.gattServer = new GattServer();
        this.gattClient = new GattClient();
        this.messageManager = new MessageManager();
        this.database = AppDatabase.getInstance(this.context);

        // Pause BLE scanning briefly during active GATT writes to prevent status 133 collisions
        this.gattClient.setRadioStateHook(new GattClient.RadioStateHook() {
            @Override
            public void onPauseScanForTransfer() {
                if (scanner.isScanning()) {
                    scanner.stopScan();
                }
            }

            @Override
            public void onResumeScanAfterTransfer() {
                if (isRunning && !scanner.isScanning()) {
                    scanner.startScan(MeshManager.this);
                }
            }
        });
    }

    // Legacy 2-arg constructor kept for compatibility until MainActivity is replaced
    public MeshManager(Context context, String myDeviceId) {
        this(context, myDeviceId, myDeviceId);
    }

    public void setListener(MeshEventListener listener) {
        this.listener = listener;
    }

    public synchronized void startMesh(String employeeId, String fullName) {
        if (employeeId != null && !employeeId.isEmpty()) {
            this.myEmployeeId = employeeId;
        }
        if (fullName != null && !fullName.isEmpty()) {
            this.myFullName = fullName;
        }

        if (isRunning) {
            advertiser.startAdvertising(myEmployeeId, myFullName);
            return;
        }

        isRunning = true;
        activePeers.clear();
        gattServer.startServer(context, this);
        advertiser.startAdvertising(myEmployeeId, myFullName);
        scanner.startScan(this);

        cleanupHandler.removeCallbacks(peerCleanupRunnable);
        cleanupHandler.postDelayed(peerCleanupRunnable, 3000L);
        log("Corporate Mesh active for " + myFullName + " (" + myEmployeeId + ")");
    }

    public void startMesh() {
        SessionManager session = new SessionManager(context);
        if (session.isLoggedIn()) {
            startMesh(session.getEmployeeId(), session.getFullName());
        } else {
            startMesh(myEmployeeId, myFullName);
        }
    }

    public synchronized void stopMesh() {
        isRunning = false;
        cleanupHandler.removeCallbacks(peerCleanupRunnable);
        gattClient.clearQueue();
        advertiser.stopAdvertising();
        scanner.stopScan();
        gattServer.stopServer();
        activePeers.clear();
        notifyPeersChanged();
        log("Corporate Mesh stopped.");
    }

    public boolean isRunning() {
        return isRunning;
    }

    public List<PeerNode> getActivePeers() {
        pruneExpiredPeers();
        return new ArrayList<>(activePeers.values());
    }

    public PeerNode getPeerByEmployeeId(String employeeId) {
        return activePeers.get(employeeId);
    }

    @Override
    public void onPeerDiscovered(BluetoothDevice device, String employeeId, String fullName, int rssi) {
        if (employeeId == null || employeeId.equalsIgnoreCase(myEmployeeId)) {
            return; // Ignore own advertisements
        }

        PeerNode existing = activePeers.get(employeeId);
        if (existing == null) {
            PeerNode newPeer = new PeerNode(employeeId, fullName, device, rssi);
            activePeers.put(employeeId, newPeer);
            log("Colleague online: " + fullName + " (" + employeeId + ")");
            if (listener != null) {
                listener.onPeerDiscovered(employeeId);
            }
            notifyPeersChanged();
        } else {
            existing.updatePresence(fullName, device, rssi);
            notifyPeersChanged();
        }
    }

    private void pruneExpiredPeers() {
        boolean removedAny = false;
        for (String empId : new ArrayList<>(activePeers.keySet())) {
            PeerNode peer = activePeers.get(empId);
            if (peer != null && peer.isExpired(Constants.PEER_TIMEOUT_MS)) {
                log("Colleague went offline (timeout): " + peer.getFullName());
                activePeers.remove(empId);
                removedAny = true;
            }
        }
        if (removedAny) {
            notifyPeersChanged();
        }
    }

    @Override
    public void onMessageReceived(String rawMessage, BluetoothDevice senderDevice) {
        Message message = Message.jsonToMessage(rawMessage);
        if (message == null) return;

        // Ignore packets we originated ourselves
        if (message.getSenderId() != null && message.getSenderId().equalsIgnoreCase(myEmployeeId)) {
            return;
        }

        if (!messageManager.processIncomingMessage(message, myEmployeeId)) {
            return;
        }

        boolean forMe = messageManager.isForMe(message, myEmployeeId);
        boolean isBroadcast = messageManager.isBroadcast(message);
        int hopsTaken = Math.max(1, Constants.DEFAULT_TTL - message.getTtl() + 1);

        if (forMe) {
            // Save incoming message to local Room database
            MessageEntity entity = new MessageEntity(
                    message.getMessageId(),
                    message.getSenderId(),
                    message.getSenderName(),
                    message.getReceiverId(),
                    message.getText(),
                    message.getTimestamp(),
                    hopsTaken,
                    "DELIVERED"
            );
            database.messageDao().insertMessage(entity);

            // Record in Audit Log
            recordAuditLog(message, "RECEIVED");

            log("Message received from " + message.getSenderName() + ": " + message.getText());
            if (listener != null) {
                listener.onMessageReceived(message);
            }
            notifyMessageReceived(message);

            // Broadcast messages must also be relayed to remaining mesh hops
            if (isBroadcast) {
                relayMessage(message);
            }
        } else {
            // Packet is addressed to another colleague -> record in Audit Log & relay
            recordAuditLog(message, "RELAYED");
            log("Relaying packet " + message.getMessageId() + " -> Target: " + message.getReceiverId());
            relayMessage(message);
        }
    }

    public void sendMessage(Message message) {
        messageManager.isDuplicate(message.getMessageId());

        // Persist outbound message in Room database
        MessageEntity entity = new MessageEntity(
                message.getMessageId(),
                message.getSenderId(),
                message.getSenderName(),
                message.getReceiverId(),
                message.getText(),
                message.getTimestamp(),
                0,
                "SENT"
        );
        database.messageDao().insertMessage(entity);

        // Record in Audit Log
        recordAuditLog(message, "ORIGINATED");

        log("Sending message to " + message.getReceiverId() + " via mesh...");
        broadcastToPeers(message);
    }

    private void relayMessage(Message message) {
        Message relayedMessage = messageManager.prepareForRelay(message);
        if (relayedMessage != null) {
            broadcastToPeers(relayedMessage);
        }
    }

    private void broadcastToPeers(Message message) {
        if (activePeers.isEmpty()) {
            log("No nearby colleagues in BLE range to transmit packet.");
            return;
        }

        String json = message.toJson();

        // Direct optimization: if target colleague is directly in range, send directly first
        PeerNode directTarget = activePeers.get(message.getReceiverId());
        if (directTarget != null && directTarget.getDevice() != null) {
            enqueuePacketToPeer(directTarget, message, json);
            return;
        }

        // Otherwise flood through all active nearby colleagues for multi-hop delivery
        for (PeerNode peer : activePeers.values()) {
            if (peer.getEmployeeId().equalsIgnoreCase(message.getSenderId())) {
                continue; // Do not bounce back to original sender
            }
            enqueuePacketToPeer(peer, message, json);
        }
    }

    private void enqueuePacketToPeer(PeerNode peer, Message message, String json) {
        gattClient.sendMessage(context, peer.getDevice(), json, new GattClient.SendCallback() {
            @Override
            public void onSuccess() {
                log("Packet delivered to " + peer.getFullName() + " (" + peer.getEmployeeId() + ")");
                if (peer.getEmployeeId().equalsIgnoreCase(message.getReceiverId())) {
                    database.messageDao().updateMessageStatus(message.getMessageId(), "DELIVERED");
                }
            }

            @Override
            public void onFailure(String error) {
                log("Delivery failed to " + peer.getFullName() + ": " + error);
            }
        });
    }

    private void recordAuditLog(Message message, String actionType) {
        AuditLogEntity audit = new AuditLogEntity(
                message.getMessageId(),
                message.getSenderId(),
                message.getSenderName(),
                message.getReceiverId(),
                message.getText(),
                actionType,
                myEmployeeId,
                message.getTtl(),
                System.currentTimeMillis()
        );
        database.auditLogDao().insertLog(audit);

        Intent intent = new Intent(Constants.ACTION_AUDIT_UPDATED);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
    }

    private void notifyPeersChanged() {
        Intent intent = new Intent(Constants.ACTION_PEERS_UPDATED);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
    }

    private void notifyMessageReceived(Message message) {
        Intent intent = new Intent(Constants.ACTION_MESSAGE_RECEIVED);
        intent.setPackage(context.getPackageName());
        intent.putExtra(Constants.EXTRA_MESSAGE_TEXT, message.getText());
        intent.putExtra(Constants.EXTRA_SENDER_ID, message.getSenderId());
        intent.putExtra(Constants.EXTRA_RECEIVER_ID, message.getReceiverId());
        context.sendBroadcast(intent);
    }

    private void log(String msg) {
        Log.d(TAG, msg);
        if (listener != null) {
            listener.onLogUpdate(msg);
        }
    }
}