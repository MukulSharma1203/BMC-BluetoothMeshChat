package com.example.bl_mesh_msg.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.database.AuditLogEntity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AuditLogAdapter extends RecyclerView.Adapter<AuditLogAdapter.AuditViewHolder> {

    private final List<AuditLogEntity> logs = new ArrayList<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM • HH:mm:ss", Locale.getDefault());

    public void setLogs(List<AuditLogEntity> newLogs) {
        logs.clear();
        if (newLogs != null) {
            logs.addAll(newLogs);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public AuditViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_audit_log, parent, false);
        return new AuditViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AuditViewHolder holder, int position) {
        AuditLogEntity item = logs.get(position);
        String action = item.actionType != null ? item.actionType : "LOG";

        holder.tvAuditActionBadge.setText(action);
        if ("RECEIVED".equalsIgnoreCase(action)) {
            holder.tvAuditActionBadge.setBackgroundColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.status_online_bg));
            holder.tvAuditActionBadge.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.status_online));
        } else if ("RELAYED".equalsIgnoreCase(action)) {
            holder.tvAuditActionBadge.setBackgroundColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.status_warning_bg));
            holder.tvAuditActionBadge.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.status_warning));
        } else {
            holder.tvAuditActionBadge.setBackgroundColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.corp_accent_light));
            holder.tvAuditActionBadge.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.corp_primary));
        }

        holder.tvAuditTimestamp.setText(dateFormat.format(new Date(item.timestamp)));
        String senderDisplay = (item.senderName != null && !item.senderName.isEmpty())
                ? item.senderId + " (" + item.senderName + ")"
                : item.senderId;
        holder.tvAuditRoute.setText("From: " + senderDisplay + "  →  To: " + item.receiverId);
        holder.tvAuditContent.setText(item.content);

        String shortMsgId = (item.messageId != null && item.messageId.length() > 8)
                ? item.messageId.substring(0, 8) + "..."
                : item.messageId;
        holder.tvAuditMeta.setText("Recorded by: " + item.recordedByNodeId
                + " • TTL Left: " + item.ttlRemaining
                + " • Packet: " + shortMsgId);
    }

    @Override
    public int getItemCount() {
        return logs.size();
    }

    static class AuditViewHolder extends RecyclerView.ViewHolder {
        final TextView tvAuditActionBadge;
        final TextView tvAuditTimestamp;
        final TextView tvAuditRoute;
        final TextView tvAuditContent;
        final TextView tvAuditMeta;

        AuditViewHolder(@NonNull View itemView) {
            super(itemView);
            tvAuditActionBadge = itemView.findViewById(R.id.tvAuditActionBadge);
            tvAuditTimestamp = itemView.findViewById(R.id.tvAuditTimestamp);
            tvAuditRoute = itemView.findViewById(R.id.tvAuditRoute);
            tvAuditContent = itemView.findViewById(R.id.tvAuditContent);
            tvAuditMeta = itemView.findViewById(R.id.tvAuditMeta);
        }
    }
}