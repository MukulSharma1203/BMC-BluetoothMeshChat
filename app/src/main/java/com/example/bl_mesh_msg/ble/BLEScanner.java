package com.example.bl_mesh_msg.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.os.ParcelUuid;
import android.util.Log;

import com.example.bl_mesh_msg.utils.Constants;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class BLEScanner {

    private static final String TAG = "BLEScanner";

    public interface PeerDiscoveryListener {
        void onPeerDiscovered(BluetoothDevice device, String employeeId, String fullName, int rssi);
    }

    // Legacy listener kept for compatibility until MeshManager is updated
    public interface ScanListener {
        void onDeviceFound(BluetoothDevice device);
    }

    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private boolean isScanning = false;

    public BLEScanner() {
        BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        if (bluetoothAdapter != null) {
            scanner = bluetoothAdapter.getBluetoothLeScanner();
        }
    }

    @SuppressLint("MissingPermission")
    public void startScan(PeerDiscoveryListener listener) {
        if (scanner == null || isScanning) return;

        ParcelUuid serviceParcelUuid = new ParcelUuid(Constants.SERVICE_UUID);
        List<ScanFilter> filters = new ArrayList<>();
        ScanFilter filter = new ScanFilter.Builder()
                .setServiceUuid(serviceParcelUuid)
                .build();
        filters.add(filter);

        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                .build();

        scanCallback = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult result) {
                super.onScanResult(callbackType, result);
                if (result == null || result.getDevice() == null) return;

                BluetoothDevice device = result.getDevice();
                int rssi = result.getRssi();
                String employeeId = device.getAddress();
                String fullName = "Employee (" + device.getAddress() + ")";

                ScanRecord record = result.getScanRecord();
                if (record != null) {
                    byte[] serviceData = record.getServiceData(serviceParcelUuid);
                    if (serviceData != null && serviceData.length > 0) {
                        String decoded = new String(serviceData, StandardCharsets.UTF_8).trim();
                        String[] parts = decoded.split("\\|", 2);
                        if (parts.length >= 1 && !parts[0].isEmpty()) {
                            employeeId = parts[0].trim();
                            fullName = (parts.length == 2 && !parts[1].isEmpty())
                                    ? parts[1].trim()
                                    : employeeId;
                        }
                    }
                }

                if (listener != null) {
                    listener.onPeerDiscovered(device, employeeId, fullName, rssi);
                }
            }

            @Override
            public void onScanFailed(int errorCode) {
                super.onScanFailed(errorCode);
                isScanning = false;
                Log.e(TAG, "BLE Scan failed with error: " + errorCode);
            }
        };

        try {
            scanner.startScan(filters, settings, scanCallback);
            isScanning = true;
            Log.d(TAG, "Identity-based BLE Scan started.");
        } catch (Exception e) {
            isScanning = false;
            Log.e(TAG, "Failed to start BLE scan: " + e.getMessage());
        }
    }

    // Legacy overload kept for compatibility until MeshManager is updated
    public void startScan(ScanListener listener) {
        startScan((device, employeeId, fullName, rssi) -> {
            if (listener != null) {
                listener.onDeviceFound(device);
            }
        });
    }

    @SuppressLint("MissingPermission")
    public void stopScan() {
        if (scanner != null && scanCallback != null && isScanning) {
            try {
                scanner.stopScan(scanCallback);
            } catch (Exception e) {
                Log.e(TAG, "Error stopping scan: " + e.getMessage());
            }
            isScanning = false;
            Log.d(TAG, "BLE Scan stopped.");
        }
    }

    public boolean isScanning() {
        return isScanning;
    }
}