package com.example.bl_mesh_msg.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.model.PeerNode;

import java.util.ArrayList;
import java.util.List;

public class PeerAdapter extends RecyclerView.Adapter<PeerAdapter.PeerViewHolder> {

    public interface OnPeerClickListener {
        void onPeerClick(PeerNode peer);
    }

    private final List<PeerNode> peers = new ArrayList<>();
    private final OnPeerClickListener listener;

    public PeerAdapter(OnPeerClickListener listener) {
        this.listener = listener;
    }

    public void updatePeers(List<PeerNode> newPeers) {
        peers.clear();
        if (newPeers != null) {
            peers.addAll(newPeers);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PeerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_peer_card, parent, false);
        return new PeerViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PeerViewHolder holder, int position) {
        PeerNode peer = peers.get(position);
        String name = peer.getFullName() != null ? peer.getFullName() : peer.getEmployeeId();
        String initial = !name.isEmpty() ? name.substring(0, 1).toUpperCase() : "?";

        holder.tvPeerInitial.setText(initial);
        holder.tvPeerName.setText(name);
        holder.tvPeerId.setText("ID: " + peer.getEmployeeId());
        holder.tvPeerSignal.setText(peer.getProximityLabel());

        if (peer.isOnline()) {
            holder.tvPeerStatusBadge.setText("ONLINE");
            holder.tvPeerStatusBadge.setBackgroundColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.status_online_bg));
            holder.tvPeerStatusBadge.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.status_online));
        } else {
            holder.tvPeerStatusBadge.setText("OFFLINE");
            holder.tvPeerStatusBadge.setBackgroundColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.bg_input));
            holder.tvPeerStatusBadge.setTextColor(
                    ContextCompat.getColor(holder.itemView.getContext(), R.color.text_secondary));
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onPeerClick(peer);
            }
        });
    }

    @Override
    public int getItemCount() {
        return peers.size();
    }

    static class PeerViewHolder extends RecyclerView.ViewHolder {
        final TextView tvPeerInitial;
        final TextView tvPeerName;
        final TextView tvPeerId;
        final TextView tvPeerStatusBadge;
        final TextView tvPeerSignal;

        PeerViewHolder(@NonNull View itemView) {
            super(itemView);
            tvPeerInitial = itemView.findViewById(R.id.tvPeerInitial);
            tvPeerName = itemView.findViewById(R.id.tvPeerName);
            tvPeerId = itemView.findViewById(R.id.tvPeerId);
            tvPeerStatusBadge = itemView.findViewById(R.id.tvPeerStatusBadge);
            tvPeerSignal = itemView.findViewById(R.id.tvPeerSignal);
        }
    }
}