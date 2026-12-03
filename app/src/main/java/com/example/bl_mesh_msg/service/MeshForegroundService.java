package com.example.bl_mesh_msg.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.mesh.MeshManager;
import com.example.bl_mesh_msg.utils.SessionManager;

public class MeshForegroundService extends Service {

    public static final String CHANNEL_ID = "bl_mesh_corp_channel";
    private static final int NOTIFICATION_ID = 1001;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SessionManager session = new SessionManager(this);
        String userLabel = session.isLoggedIn()
                ? session.getFullName() + " (" + session.getEmployeeId() + ")"
                : "Standby";

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Corporate BLE Mesh Active")
                .setContentText("Signed in as " + userLabel + " • Relaying & listening")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        if (session.isLoggedIn()) {
            MeshManager.getInstance(this).startMesh(session.getEmployeeId(), session.getFullName());
        }

        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        MeshManager.getInstance(this).stopMesh();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Corporate Mesh Network Service",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keeps offline Bluetooth mesh discovery and message relaying active.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}