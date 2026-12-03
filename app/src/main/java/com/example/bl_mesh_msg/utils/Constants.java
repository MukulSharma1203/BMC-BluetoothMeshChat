package com.example.bl_mesh_msg.utils;

import java.util.UUID;

public class Constants {

    // Custom 16-bit Base UUIDs for BLE Mesh Service and Message Characteristic
    public static final UUID SERVICE_UUID = UUID.fromString("00001805-0000-1000-8000-00805f9b34fb");
    public static final UUID CHARACTERISTIC_UUID = UUID.fromString("00002a2b-0000-1000-8000-00805f9b34fb");

    // Mesh Default Configuration
    public static final int DEFAULT_TTL = 5;
    public static final long PEER_TIMEOUT_MS = 15000L; // Remove inactive peers after 15 seconds
    public static final String BROADCAST_ID = "ALL";

    // Broadcast Intent Actions
    public static final String ACTION_MESSAGE_RECEIVED = "com.example.bl_mesh_msg.MESSAGE_RECEIVED";
    public static final String ACTION_PEERS_UPDATED = "com.example.bl_mesh_msg.PEERS_UPDATED";
    public static final String ACTION_AUDIT_UPDATED = "com.example.bl_mesh_msg.AUDIT_UPDATED";

    // Intent Extras
    public static final String EXTRA_MESSAGE_TEXT = "extra_message_text";
    public static final String EXTRA_SENDER_ID = "extra_sender_id";
    public static final String EXTRA_RECEIVER_ID = "extra_receiver_id";
}