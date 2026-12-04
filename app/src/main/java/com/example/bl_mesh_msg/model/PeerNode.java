package com.example.bl_mesh_msg.model;

import android.bluetooth.BluetoothDevice;

public class PeerNode {

    private final String employeeId;
    private String fullName;
    private BluetoothDevice device;
    private int rssi;
    private long lastSeen;
    private int hopCount;
    private String viaEmployeeId;
    private boolean isOnline;

    // Constructor for direct 1-hop BLE neighbors
    public PeerNode(String employeeId, String fullName, BluetoothDevice device, int rssi) {
        this.employeeId = employeeId;
        this.fullName = fullName;
        this.device = device;
        this.rssi = rssi;
        this.hopCount = 1;
        this.viaEmployeeId = null;
        this.isOnline = true;
        this.lastSeen = System.currentTimeMillis();
    }

    // Constructor for multi-hop peers discovered via PEER_SYNC gossip
    public PeerNode(String employeeId, String fullName, int hopCount, String viaEmployeeId) {
        this.employeeId = employeeId;
        this.fullName = fullName;
        this.device = null;
        this.rssi = -100;
        this.hopCount = hopCount;
        this.viaEmployeeId = viaEmployeeId;
        this.isOnline = true;
        this.lastSeen = System.currentTimeMillis();
    }

    // Factory for previously contacted colleagues who are currently out of range
    public static PeerNode createOfflinePeer(String employeeId, String fullName) {
        PeerNode node = new PeerNode(employeeId, fullName, 0, null);
        node.isOnline = false;
        node.lastSeen = 0L;
        return node;
    }

    public void updatePresence(String fullName, BluetoothDevice device, int rssi) {
        if (fullName != null && !fullName.isEmpty()) {
            this.fullName = fullName;
        }
        this.device = device;
        this.rssi = rssi;
        this.hopCount = 1;
        this.viaEmployeeId = null;
        this.isOnline = true;
        this.lastSeen = System.currentTimeMillis();
    }

    public void updateMultiHopPresence(String fullName, int hopCount, String viaEmployeeId) {
        if (fullName != null && !fullName.isEmpty()) {
            this.fullName = fullName;
        }
        this.device = null;
        this.hopCount = hopCount;
        this.viaEmployeeId = viaEmployeeId;
        this.isOnline = true;
        this.lastSeen = System.currentTimeMillis();
    }

    public boolean isExpired(long timeoutMs) {
        return (System.currentTimeMillis() - lastSeen) > timeoutMs;
    }

    public String getProximityLabel() {
        if (!isOnline) {
            return "Last seen offline";
        }
        if (hopCount > 1) {
            return hopCount + " hops (via " + viaEmployeeId + ")";
        }
        if (rssi >= -65) {
            return "Near (" + rssi + " dBm)";
        } else if (rssi >= -80) {
            return "Medium (" + rssi + " dBm)";
        } else {
            return "Far (" + rssi + " dBm)";
        }
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public String getFullName() {
        return fullName;
    }

    public BluetoothDevice getDevice() {
        return device;
    }

    public int getRssi() {
        return rssi;
    }

    public long getLastSeen() {
        return lastSeen;
    }

    public int getHopCount() {
        return hopCount;
    }

    public String getViaEmployeeId() {
        return viaEmployeeId;
    }

    public boolean isOnline() {
        return isOnline;
    }
}