package com.example.bl_mesh_msg.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.os.ParcelUuid;
import android.util.Log;

import com.example.bl_mesh_msg.utils.Constants;

import java.nio.charset.StandardCharsets;

public class BLEAdvertiser {

    private static final String TAG = "BLEAdvertiser";
    private BluetoothLeAdvertiser advertiser;
    private AdvertiseCallback advertiseCallback;
    private boolean isAdvertising = false;

    public BLEAdvertiser() {
        BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        if (bluetoothAdapter != null) {
            advertiser = bluetoothAdapter.getBluetoothLeAdvertiser();
        }
    }

    @SuppressLint("MissingPermission")
    public void startAdvertising(String employeeId, String fullName) {
        if (advertiser == null) return;
        if (isAdvertising) {
            stopAdvertising();
        }

        AdvertiseSettings settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setConnectable(true)
                .setTimeout(0)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .build();

        ParcelUuid serviceParcelUuid = new ParcelUuid(Constants.SERVICE_UUID);

        // Primary packet: keep lightweight (UUID only) so it never exceeds 31 bytes
        AdvertiseData advertiseData = new AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceUuid(serviceParcelUuid)
                .build();

        // Scan response packet: carries "EMP_ID|Full Name" (up to 24 bytes payload)
        String safeId = (employeeId != null) ? employeeId.trim() : "UNKNOWN";
        String safeName = (fullName != null) ? fullName.trim() : safeId;
        String identityPayload = safeId + "|" + safeName;
        byte[] payloadBytes = identityPayload.getBytes(StandardCharsets.UTF_8);
        if (payloadBytes.length > 24) {
            byte[] truncated = new byte[24];
            System.arraycopy(payloadBytes, 0, truncated, 0, 24);
            payloadBytes = truncated;
        }

        AdvertiseData scanResponseData = new AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceData(serviceParcelUuid, payloadBytes)
                .build();

        advertiseCallback = new AdvertiseCallback() {
            @Override
            public void onStartSuccess(AdvertiseSettings settingsInEffect) {
                super.onStartSuccess(settingsInEffect);
                isAdvertising = true;
                Log.d(TAG, "BLE Advertising started for employee: " + identityPayload);
            }

            @Override
            public void onStartFailure(int errorCode) {
                super.onStartFailure(errorCode);
                isAdvertising = false;
                Log.e(TAG, "BLE Advertising failed with error code: " + errorCode);
            }
        };

        advertiser.startAdvertising(settings, advertiseData, scanResponseData, advertiseCallback);
    }

    // Legacy single-arg overload kept for compatibility until MeshManager is updated
    public void startAdvertising(String deviceId) {
        startAdvertising(deviceId, deviceId);
    }

    @SuppressLint("MissingPermission")
    public void stopAdvertising() {
        if (advertiser != null && advertiseCallback != null && isAdvertising) {
            try {
                advertiser.stopAdvertising(advertiseCallback);
            } catch (Exception e) {
                Log.e(TAG, "Error stopping advertising: " + e.getMessage());
            }
            isAdvertising = false;
            Log.d(TAG, "BLE Advertising stopped.");
        }
    }

    public boolean isAdvertising() {
        return isAdvertising;
    }
}