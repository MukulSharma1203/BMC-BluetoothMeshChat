package com.example.bl_mesh_msg.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.database.MessageEntity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatBubbleAdapter extends RecyclerView.Adapter<ChatBubbleAdapter.BubbleViewHolder> {

    private final List<MessageEntity> messages = new ArrayList<>();
    private final String myEmployeeId;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    public ChatBubbleAdapter(String myEmployeeId) {
        this.myEmployeeId = myEmployeeId;
    }

    public void setMessages(List<MessageEntity> newMessages) {
        messages.clear();
        if (newMessages != null) {
            messages.addAll(newMessages);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public BubbleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_chat_message, parent, false);
        return new BubbleViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull BubbleViewHolder holder, int position) {
        MessageEntity msg = messages.get(position);
        boolean isSentByMe = msg.senderId != null && msg.senderId.equalsIgnoreCase(myEmployeeId);
        String timeStr = timeFormat.format(new Date(msg.timestamp));

        if (isSentByMe) {
            holder.layoutSent.setVisibility(View.VISIBLE);
            holder.layoutReceived.setVisibility(View.GONE);
            holder.tvSentBody.setText(msg.content);

            String statusLabel;
            if ("READ".equalsIgnoreCase(msg.status)) {
                statusLabel = "READ ✓✓";
            } else if ("DELIVERED".equalsIgnoreCase(msg.status)) {
                statusLabel = "DELIVERED ✓";
            } else {
                statusLabel = "SENT (Pending)";
            }
            holder.tvSentMeta.setText(timeStr + " • " + statusLabel);
        } else {
            holder.layoutReceived.setVisibility(View.VISIBLE);
            holder.layoutSent.setVisibility(View.GONE);
            String senderLabel = (msg.senderName != null && !msg.senderName.isEmpty())
                    ? msg.senderName + " (" + msg.senderId + ")"
                    : msg.senderId;
            holder.tvReceivedSender.setText(senderLabel);
            holder.tvReceivedBody.setText(msg.content);
            String hopText = msg.hopCount == 1 ? "1 hop" : msg.hopCount + " hops";
            holder.tvReceivedMeta.setText(timeStr + " • " + hopText);
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class BubbleViewHolder extends RecyclerView.ViewHolder {
        final LinearLayout layoutReceived;
        final LinearLayout layoutSent;
        final TextView tvReceivedSender;
        final TextView tvReceivedBody;
        final TextView tvReceivedMeta;
        final TextView tvSentBody;
        final TextView tvSentMeta;

        BubbleViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutReceived = itemView.findViewById(R.id.layoutReceived);
            layoutSent = itemView.findViewById(R.id.layoutSent);
            tvReceivedSender = itemView.findViewById(R.id.tvReceivedSender);
            tvReceivedBody = itemView.findViewById(R.id.tvReceivedBody);
            tvReceivedMeta = itemView.findViewById(R.id.tvReceivedMeta);
            tvSentBody = itemView.findViewById(R.id.tvSentBody);
            tvSentMeta = itemView.findViewById(R.id.tvSentMeta);
        }
    }
}