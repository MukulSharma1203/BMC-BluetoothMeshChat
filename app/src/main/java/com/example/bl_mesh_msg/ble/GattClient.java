package com.example.bl_mesh_msg.ble;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.bl_mesh_msg.utils.Constants;

import java.nio.charset.StandardCharsets;
import java.util.LinkedList;
import java.util.Queue;

public class GattClient {

    private static final String TAG = "GattClient";
    private static final int MAX_RETRIES = 2;
    private static final long RETRY_DELAY_MS = 350L;
    private static final long CONNECTION_TIMEOUT_MS = 8000L;

    public interface SendCallback {
        void onSuccess();
        void onFailure(String error);
    }

    public interface RadioStateHook {
        void onPauseScanForTransfer();
        void onResumeScanAfterTransfer();
    }

    private static class TxPacket {
        final Context context;
        final BluetoothDevice device;
        final String jsonMessage;
        final SendCallback callback;
        int attempts = 0;

        TxPacket(Context context, BluetoothDevice device, String jsonMessage, SendCallback callback) {
            this.context = context.getApplicationContext();
            this.device = device;
            this.jsonMessage = jsonMessage;
            this.callback = callback;
        }
    }

    private final Queue<TxPacket> txQueue = new LinkedList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isTransmitting = false;
    private BluetoothGatt activeGatt = null;
    private Runnable timeoutRunnable = null;
    private RadioStateHook radioStateHook = null;

    public void setRadioStateHook(RadioStateHook hook) {
        this.radioStateHook = hook;
    }

    public void sendMessage(Context context, BluetoothDevice device, String jsonMessage, SendCallback callback) {
        if (device == null) {
            if (callback != null) callback.onFailure("Target device is null.");
            return;
        }

        mainHandler.post(() -> {
            txQueue.offer(new TxPacket(context, device, jsonMessage, callback));
            processNextPacket();
        });
    }

    private void processNextPacket() {
        if (isTransmitting) return;

        TxPacket next = txQueue.peek();
        if (next == null) {
            if (radioStateHook != null) {
                radioStateHook.onResumeScanAfterTransfer();
            }
            return;
        }

        isTransmitting = true;
        if (radioStateHook != null) {
            radioStateHook.onPauseScanForTransfer();
        }

        // Brief pause after stopping scan so the BLE radio controller clears cleanly
        mainHandler.postDelayed(() -> executeGattWrite(next), 120L);
    }

    @SuppressLint("MissingPermission")
    private void executeGattWrite(TxPacket packet) {
        packet.attempts++;
        Log.d(TAG, "TX attempt " + packet.attempts + " to " + packet.device.getAddress());

        timeoutRunnable = () -> {
            Log.w(TAG, "GATT transaction timed out for " + packet.device.getAddress());
            cleanupGatt();
            handlePacketFailure(packet, "GATT timeout");
        };
        mainHandler.postDelayed(timeoutRunnable, CONNECTION_TIMEOUT_MS);

        try {
            activeGatt = packet.device.connectGatt(packet.context, false, new BluetoothGattCallback() {
                @Override
                public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        Log.e(TAG, "Connection failed status: " + status);
                        cancelTimeout();
                        cleanupGatt();
                        handlePacketFailure(packet, "Conn status " + status);
                        return;
                    }

                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        Log.d(TAG, "Connected to " + packet.device.getAddress() + ". Requesting 512 MTU...");
                        mainHandler.postDelayed(() -> {
                            if (activeGatt != null) {
                                boolean mtuRequested = activeGatt.requestMtu(512);
                                if (!mtuRequested) {
                                    activeGatt.discoverServices();
                                }
                            }
                        }, 180L);
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        Log.d(TAG, "Disconnected from " + packet.device.getAddress());
                        cancelTimeout();
                        cleanupGatt();
                    }
                }

                @Override
                public void onMtuChanged(BluetoothGatt gatt, int mtu, int status) {
                    Log.d(TAG, "MTU negotiated: " + mtu + " (status " + status + "). Discovering services...");
                    gatt.discoverServices();
                }

                @Override
                public void onServicesDiscovered(BluetoothGatt gatt, int status) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        cancelTimeout();
                        cleanupGatt();
                        handlePacketFailure(packet, "Service discovery status " + status);
                        return;
                    }

                    BluetoothGattService service = gatt.getService(Constants.SERVICE_UUID);
                    if (service == null) {
                        cancelTimeout();
                        cleanupGatt();
                        handlePacketFailure(packet, "Mesh service not found");
                        return;
                    }

                    BluetoothGattCharacteristic characteristic = service.getCharacteristic(Constants.CHARACTERISTIC_UUID);
                    if (characteristic == null) {
                        cancelTimeout();
                        cleanupGatt();
                        handlePacketFailure(packet, "Mesh characteristic not found");
                        return;
                    }

                    byte[] payload = packet.jsonMessage.getBytes(StandardCharsets.UTF_8);
                    boolean writeStarted;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        int res = gatt.writeCharacteristic(
                                characteristic,
                                payload,
                                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        );
                        writeStarted = (res == BluetoothGatt.GATT_SUCCESS);
                    } else {
                        characteristic.setValue(payload);
                        characteristic.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                        writeStarted = gatt.writeCharacteristic(characteristic);
                    }

                    if (!writeStarted) {
                        cancelTimeout();
                        cleanupGatt();
                        handlePacketFailure(packet, "Failed to initiate characteristic write");
                    }
                }

                @Override
                public void onCharacteristicWrite(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
                    cancelTimeout();
                    cleanupGatt();

                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        Log.d(TAG, "Write successful to " + packet.device.getAddress());
                        txQueue.poll();
                        isTransmitting = false;
                        if (packet.callback != null) {
                            packet.callback.onSuccess();
                        }
                        mainHandler.postDelayed(GattClient.this::processNextPacket, 100L);
                    } else {
                        Log.e(TAG, "Write failed status: " + status);
                        handlePacketFailure(packet, "Write status " + status);
                    }
                }
            }, BluetoothDevice.TRANSPORT_LE);
        } catch (Exception e) {
            cancelTimeout();
            cleanupGatt();
            handlePacketFailure(packet, "Exception: " + e.getMessage());
        }
    }

    private void handlePacketFailure(TxPacket packet, String error) {
        if (packet.attempts <= MAX_RETRIES) {
            Log.w(TAG, "Retrying packet to " + packet.device.getAddress() + " (" + error + ")");
            isTransmitting = false;
            mainHandler.postDelayed(this::processNextPacket, RETRY_DELAY_MS);
        } else {
            Log.e(TAG, "Packet dropped after retries to " + packet.device.getAddress() + ": " + error);
            txQueue.poll();
            isTransmitting = false;
            if (packet.callback != null) {
                packet.callback.onFailure(error);
            }
            mainHandler.postDelayed(this::processNextPacket, 100L);
        }
    }

    private void cancelTimeout() {
        if (timeoutRunnable != null) {
            mainHandler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }
    }

    @SuppressLint("MissingPermission")
    private void cleanupGatt() {
        if (activeGatt != null) {
            try {
                activeGatt.disconnect();
                activeGatt.close();
            } catch (Exception ignored) {
            }
            activeGatt = null;
        }
    }

    public void clearQueue() {
        mainHandler.post(() -> {
            cancelTimeout();
            cleanupGatt();
            txQueue.clear();
            isTransmitting = false;
        });
    }
}