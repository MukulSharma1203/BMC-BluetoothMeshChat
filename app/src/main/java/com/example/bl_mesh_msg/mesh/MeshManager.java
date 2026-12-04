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

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MeshManager implements GattServer.ServerListener, BLEScanner.PeerDiscoveryListener {

    private static final String TAG = "MeshManager";
    private static final String PEER_SYNC_TARGET = "PEER_SYNC";
    private static final String ACK_PREFIX = "__ACK__:";
    private static final long PEER_SYNC_INTERVAL_MS = 8000L;
    private static final long RETRY_INTERVAL_MS = 10000L;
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

    private final Runnable peerSyncRunnable = new Runnable() {
        @Override
        public void run() {
            broadcastPeerTableGossip();
            if (isRunning) {
                cleanupHandler.postDelayed(this, PEER_SYNC_INTERVAL_MS);
            }
        }
    };

    private final Runnable retryPendingRunnable = new Runnable() {
        @Override
        public void run() {
            retryUnacknowledgedMessages();
            if (isRunning) {
                cleanupHandler.postDelayed(this, RETRY_INTERVAL_MS);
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
        cleanupHandler.removeCallbacks(peerSyncRunnable);
        cleanupHandler.removeCallbacks(retryPendingRunnable);
        cleanupHandler.postDelayed(peerCleanupRunnable, 3000L);
        cleanupHandler.postDelayed(peerSyncRunnable, 4000L);
        cleanupHandler.postDelayed(retryPendingRunnable, 5000L);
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
        cleanupHandler.removeCallbacks(peerSyncRunnable);
        cleanupHandler.removeCallbacks(retryPendingRunnable);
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

    public List<PeerNode> getDirectoryPeers() {
        pruneExpiredPeers();

        Map<String, PeerNode> directory = new LinkedHashMap<>();

        for (PeerNode onlinePeer : activePeers.values()) {
            directory.put(onlinePeer.getEmployeeId().toUpperCase(), onlinePeer);
        }

        List<MessageEntity> allMessages = database.messageDao().getAllMessages();
        if (allMessages != null) {
            for (MessageEntity msg : allMessages) {
                if (msg.senderId == null || msg.receiverId == null) continue;

                String peerId = null;
                String peerName = null;

                if (msg.senderId.equalsIgnoreCase(myEmployeeId)) {
                    peerId = msg.receiverId;
                    peerName = msg.receiverId;
                } else if (msg.receiverId.equalsIgnoreCase(myEmployeeId)) {
                    peerId = msg.senderId;
                    peerName = (msg.senderName != null && !msg.senderName.isEmpty())
                            ? msg.senderName
                            : msg.senderId;
                }

                if (peerId == null
                        || peerId.equalsIgnoreCase(myEmployeeId)
                        || Constants.BROADCAST_ID.equalsIgnoreCase(peerId)
                        || PEER_SYNC_TARGET.equalsIgnoreCase(peerId)) {
                    continue;
                }

                String key = peerId.toUpperCase();
                if (!directory.containsKey(key)) {
                    directory.put(key, PeerNode.createOfflinePeer(key, peerName));
                } else {
                    PeerNode existing = directory.get(key);
                    if (existing != null && !existing.isOnline()
                            && peerName != null && !peerName.equalsIgnoreCase(key)) {
                        directory.put(key, PeerNode.createOfflinePeer(key, peerName));
                    }
                }
            }
        }

        return new ArrayList<>(directory.values());
    }

    public PeerNode getPeerByEmployeeId(String employeeId) {
        return activePeers.get(employeeId);
    }

    @Override
    public void onPeerDiscovered(BluetoothDevice device, String employeeId, String fullName, int rssi) {
        if (employeeId == null || employeeId.equalsIgnoreCase(myEmployeeId)) {
            return;
        }

        PeerNode existing = activePeers.get(employeeId);
        if (existing == null) {
            PeerNode newPeer = new PeerNode(employeeId, fullName, device, rssi);
            activePeers.put(employeeId, newPeer);
            log("Colleague online (1 hop): " + fullName + " (" + employeeId + ")");
            if (listener != null) {
                listener.onPeerDiscovered(employeeId);
            }
            notifyPeersChanged();
            cleanupHandler.postDelayed(this::broadcastPeerTableGossip, 1500L);
            cleanupHandler.postDelayed(this::retryUnacknowledgedMessages, 2000L);
        } else {
            existing.updatePresence(fullName, device, rssi);
            notifyPeersChanged();
        }
    }

    private void pruneExpiredPeers() {
        boolean removedAny = false;
        long multiHopTimeout = Constants.PEER_TIMEOUT_MS * 2L;

        for (String empId : new ArrayList<>(activePeers.keySet())) {
            PeerNode peer = activePeers.get(empId);
            if (peer == null) continue;

            long timeout = peer.getHopCount() == 1 ? Constants.PEER_TIMEOUT_MS : multiHopTimeout;
            boolean viaLost = peer.getHopCount() > 1
                    && peer.getViaEmployeeId() != null
                    && !activePeers.containsKey(peer.getViaEmployeeId());

            if (peer.isExpired(timeout) || viaLost) {
                log("Colleague offline: " + peer.getFullName() + " (" + empId + ")");
                activePeers.remove(empId);
                removedAny = true;
            }
        }
        if (removedAny) {
            notifyPeersChanged();
        }
    }

    private void broadcastPeerTableGossip() {
        if (!isRunning || activePeers.isEmpty()) return;

        List<PeerNode> directNeighbors = new ArrayList<>();
        StringBuilder tablePayload = new StringBuilder();

        for (PeerNode peer : activePeers.values()) {
            if (peer.getHopCount() == 1 && peer.getDevice() != null) {
                directNeighbors.add(peer);
            }
            if (peer.getHopCount() < Constants.DEFAULT_TTL) {
                if (tablePayload.length() > 0) {
                    tablePayload.append(";");
                }
                String safeName = (peer.getFullName() != null ? peer.getFullName() : peer.getEmployeeId())
                        .replace("|", " ")
                        .replace(";", " ");
                tablePayload.append(peer.getEmployeeId())
                        .append("|")
                        .append(safeName)
                        .append("|")
                        .append(peer.getHopCount());
            }
        }

        if (directNeighbors.isEmpty() || tablePayload.length() == 0) {
            return;
        }

        Message syncPacket = new Message(
                myEmployeeId,
                myFullName,
                PEER_SYNC_TARGET,
                tablePayload.toString(),
                1
        );
        String json = syncPacket.toJson();

        for (PeerNode neighbor : directNeighbors) {
            gattClient.sendMessage(context, neighbor.getDevice(), json, new GattClient.SendCallback() {
                @Override
                public void onSuccess() {
                    Log.d(TAG, "PEER_SYNC sent to " + neighbor.getEmployeeId());
                }

                @Override
                public void onFailure(String error) {
                    Log.d(TAG, "PEER_SYNC skipped for " + neighbor.getEmployeeId() + ": " + error);
                }
            });
        }
    }

    private void handlePeerSyncPacket(Message syncMessage) {
        String relayEmpId = syncMessage.getSenderId();
        String payload = syncMessage.getText();
        if (relayEmpId == null || relayEmpId.equalsIgnoreCase(myEmployeeId) || payload == null || payload.isEmpty()) {
            return;
        }

        boolean tableUpdated = false;
        String[] entries = payload.split(";");

        for (String entry : entries) {
            String[] parts = entry.split("\\|");
            if (parts.length < 3) continue;

            String remoteId = parts[0].trim();
            String remoteName = parts[1].trim();
            int senderHopCount;
            try {
                senderHopCount = Integer.parseInt(parts[2].trim());
            } catch (NumberFormatException e) {
                continue;
            }

            if (remoteId.isEmpty() || remoteId.equalsIgnoreCase(myEmployeeId)) {
                continue;
            }

            int newHopCount = senderHopCount + 1;
            if (newHopCount > Constants.DEFAULT_TTL) {
                continue;
            }

            PeerNode existing = activePeers.get(remoteId);
            if (existing == null) {
                PeerNode multiHopPeer = new PeerNode(remoteId, remoteName, newHopCount, relayEmpId);
                activePeers.put(remoteId, multiHopPeer);
                tableUpdated = true;
                log("Discovered multi-hop colleague: " + remoteName + " (" + remoteId + ") -> "
                        + newHopCount + " hops via " + relayEmpId);
            } else if (existing.getHopCount() > 1 && newHopCount <= existing.getHopCount()) {
                existing.updateMultiHopPresence(remoteName, newHopCount, relayEmpId);
                tableUpdated = true;
            }
        }

        if (tableUpdated) {
            notifyPeersChanged();
            cleanupHandler.postDelayed(this::retryUnacknowledgedMessages, 1000L);
        }
    }

    /**
     * Store-and-Forward Retry: Re-transmits unacknowledged 1-on-1 messages (status == "SENT")
     * whenever peers are available in the mesh so messages survive temporary disconnects.
     */
    private void retryUnacknowledgedMessages() {
        if (!isRunning || activePeers.isEmpty() || myEmployeeId == null) return;

        List<MessageEntity> pending = database.messageDao().getPendingMessages(myEmployeeId);
        if (pending == null || pending.isEmpty()) return;

        for (MessageEntity entity : pending) {
            // Only retry if target is currently reachable (1-hop or multi-hop) or a relay is online
            Message retryMsg = reconstructMessageFromEntity(entity);
            if (retryMsg != null) {
                Log.d(TAG, "Retrying unacknowledged message " + entity.messageId + " -> " + entity.receiverId);
                broadcastToPeers(retryMsg);
            }
        }
    }

    private Message reconstructMessageFromEntity(MessageEntity entity) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("messageId", entity.messageId);
            obj.put("senderId", entity.senderId);
            obj.put("senderName", entity.senderName);
            obj.put("receiverId", entity.receiverId);
            obj.put("text", entity.content);
            obj.put("ttl", Constants.DEFAULT_TTL);
            obj.put("timestamp", entity.timestamp);
            return Message.jsonToMessage(obj.toString());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Called when the user opens a 1-on-1 chat thread so the sender receives a READ receipt.
     */
    public void sendReadReceiptsForPeer(String peerId) {
        if (peerId == null || peerId.isEmpty() || Constants.BROADCAST_ID.equalsIgnoreCase(peerId)) {
            return;
        }
        List<MessageEntity> unread = database.messageDao().getUnreadIncomingMessages(myEmployeeId, peerId);
        if (unread == null || unread.isEmpty()) return;

        for (MessageEntity msg : unread) {
            database.messageDao().updateMessageStatus(msg.messageId, "READ");
            sendAckPacket(peerId, "READ", msg.messageId);
        }
    }

    private void sendAckPacket(String targetEmployeeId, String ackType, String originalMessageId) {
        if (!isRunning || targetEmployeeId == null || originalMessageId == null) return;

        Message ackMessage = new Message(
                myEmployeeId,
                myFullName,
                targetEmployeeId,
                ACK_PREFIX + ackType + ":" + originalMessageId,
                Constants.DEFAULT_TTL
        );
        messageManager.isDuplicate(ackMessage.getMessageId());
        broadcastToPeers(ackMessage);
    }

    private void handleAckPacket(Message ackMessage) {
        String text = ackMessage.getText();
        if (text == null || !text.startsWith(ACK_PREFIX)) return;

        if (messageManager.isForMe(ackMessage, myEmployeeId)) {
            String remainder = text.substring(ACK_PREFIX.length());
            String[] parts = remainder.split(":", 2);
            if (parts.length == 2) {
                String ackType = parts[0].trim();
                String originalMsgId = parts[1].trim();
                String currentStatus = database.messageDao().getMessageStatus(originalMsgId);

                // Never downgrade a READ status back to DELIVERED
                if (!"READ".equalsIgnoreCase(currentStatus)) {
                    database.messageDao().updateMessageStatus(originalMsgId, ackType);
                    log("Host ACK (" + ackType + ") confirmed for packet " + originalMsgId);
                    notifyAckUpdated();
                }
            }
        } else {
            // Forward ACK across intermediate hops back to the original sender
            relayMessage(ackMessage);
        }
    }

    @Override
    public void onMessageReceived(String rawMessage, BluetoothDevice senderDevice) {
        Message message = Message.jsonToMessage(rawMessage);
        if (message == null) return;

        if (message.getSenderId() != null && message.getSenderId().equalsIgnoreCase(myEmployeeId)) {
            return;
        }

        if (PEER_SYNC_TARGET.equalsIgnoreCase(message.getReceiverId())) {
            handlePeerSyncPacket(message);
            return;
        }

        if (!messageManager.processIncomingMessage(message, myEmployeeId)) {
            return;
        }

        // Intercept end-to-end Delivery / Read ACKs
        if (message.getText() != null && message.getText().startsWith(ACK_PREFIX)) {
            handleAckPacket(message);
            return;
        }

        boolean forMe = messageManager.isForMe(message, myEmployeeId);
        boolean isBroadcast = messageManager.isBroadcast(message);
        int hopsTaken = Math.max(1, Constants.DEFAULT_TTL - message.getTtl() + 1);

        if (forMe) {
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
            recordAuditLog(message, "RECEIVED");

            log("Message received from " + message.getSenderName() + ": " + message.getText());
            if (listener != null) {
                listener.onMessageReceived(message);
            }
            notifyMessageReceived(message);
            notifyPeersChanged();

            if (isBroadcast) {
                relayMessage(message);
            } else {
                // Send automatic host delivery acknowledgement back to sender
                sendAckPacket(message.getSenderId(), "DELIVERED", message.getMessageId());
            }
        } else {
            recordAuditLog(message, "RELAYED");
            log("Relaying packet " + message.getMessageId() + " -> Target: " + message.getReceiverId());
            relayMessage(message);
        }
    }

    public void sendMessage(Message message) {
        messageManager.isDuplicate(message.getMessageId());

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
        recordAuditLog(message, "ORIGINATED");
        notifyPeersChanged();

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
            log("No nearby colleagues in BLE range — packet queued for store-and-forward retry.");
            return;
        }

        String json = message.toJson();
        PeerNode target = activePeers.get(message.getReceiverId());

        // 1. Direct 1-hop unicast if target is in immediate BLE range
        if (target != null && target.getHopCount() == 1 && target.getDevice() != null) {
            enqueuePacketToPeer(target, message, json);
            return;
        }

        // 2. Next-hop unicast if target was learned via PEER_SYNC gossip
        if (target != null && target.getHopCount() > 1 && target.getViaEmployeeId() != null) {
            PeerNode nextHop = activePeers.get(target.getViaEmployeeId());
            if (nextHop != null && nextHop.getHopCount() == 1 && nextHop.getDevice() != null) {
                log("Routing via next-hop " + nextHop.getEmployeeId() + " -> " + target.getEmployeeId());
                enqueuePacketToPeer(nextHop, message, json);
                return;
            }
        }

        // 3. Managed flooding across all direct 1-hop neighbors
        for (PeerNode peer : activePeers.values()) {
            if (peer.getHopCount() != 1 || peer.getDevice() == null) {
                continue;
            }
            if (peer.getEmployeeId().equalsIgnoreCase(message.getSenderId())) {
                continue;
            }
            enqueuePacketToPeer(peer, message, json);
        }
    }

    private void enqueuePacketToPeer(PeerNode peer, Message message, String json) {
        gattClient.sendMessage(context, peer.getDevice(), json, new GattClient.SendCallback() {
            @Override
            public void onSuccess() {
                log("Packet transmitted to " + peer.getFullName() + " (" + peer.getEmployeeId() + ")");
            }

            @Override
            public void onFailure(String error) {
                log("Transmission failed to " + peer.getFullName() + ": " + error);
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

    private void notifyAckUpdated() {
        Intent intent = new Intent(Constants.ACTION_MESSAGE_RECEIVED);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
    }

    private void log(String msg) {
        Log.d(TAG, msg);
        if (listener != null) {
            listener.onLogUpdate(msg);
        }
    }
}