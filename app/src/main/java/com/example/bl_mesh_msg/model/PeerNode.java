package com.example.bl_mesh_msg.model;

import android.bluetooth.BluetoothDevice;

public class PeerNode {

    private final String employeeId;
    private String fullName;
    private BluetoothDevice device;
    private int rssi;
    private long lastSeenTimestamp;

    public PeerNode(String employeeId, String fullName, BluetoothDevice device, int rssi) {
        this.employeeId = employeeId;
        this.fullName = fullName;
        this.device = device;
        this.rssi = rssi;
        this.lastSeenTimestamp = System.currentTimeMillis();
    }

    public void updatePresence(String fullName, BluetoothDevice device, int rssi) {
        if (fullName != null && !fullName.isEmpty()) {
            this.fullName = fullName;
        }
        if (device != null) {
            this.device = device;
        }
        this.rssi = rssi;
        this.lastSeenTimestamp = System.currentTimeMillis();
    }

    public String getEmployeeId() { return employeeId; }
    public String getFullName() { return fullName; }
    public BluetoothDevice getDevice() { return device; }
    public int getRssi() { return rssi; }
    public long getLastSeenTimestamp() { return lastSeenTimestamp; }

    public boolean isExpired(long timeoutMs) {
        return (System.currentTimeMillis() - lastSeenTimestamp) > timeoutMs;
    }

    public String getProximityLabel() {
        if (rssi >= -65) {
            return "Near (" + rssi + " dBm)";
        } else if (rssi >= -82) {
            return "Medium (" + rssi + " dBm)";
        } else {
            return "Far (" + rssi + " dBm)";
        }
    }
}