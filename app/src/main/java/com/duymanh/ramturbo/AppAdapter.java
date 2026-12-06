package com.duymanh.ramturbo;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.List;

public class AppAdapter extends RecyclerView.Adapter<AppAdapter.ViewHolder> {

    public interface OnAppActionListener {
        void onToggleWhitelist(AppItem item, int position);
        void onForceStop(AppItem item);
    }

    private final List<AppItem> items;
    private final OnAppActionListener listener;

    public AppAdapter(List<AppItem> items, OnAppActionListener listener) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AppItem item = items.get(position);
        holder.ivIcon.setImageDrawable(item.icon);
        holder.tvName.setText(item.name);
        holder.tvPkg.setText(item.packageName);

        if (item.whitelisted) {
            holder.btnLock.setText("Đã khóa");
            holder.btnLock.setTextColor(Color.parseColor("#00E676"));
            holder.btnStop.setEnabled(false);
            holder.btnStop.setAlpha(0.4f);
        } else {
            holder.btnLock.setText("Khóa");
            holder.btnLock.setTextColor(Color.parseColor("#94A3B8"));
            holder.btnStop.setEnabled(true);
            holder.btnStop.setAlpha(1.0f);
        }

        holder.btnLock.setOnClickListener(v -> listener.onToggleWhitelist(item, holder.getAdapterPosition()));
        holder.btnStop.setOnClickListener(v -> listener.onForceStop(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivIcon;
        TextView tvName;
        TextView tvPkg;
        MaterialButton btnLock;
        MaterialButton btnStop;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivIcon = itemView.findViewById(R.id.ivAppIcon);
            tvName = itemView.findViewById(R.id.tvAppName);
            tvPkg = itemView.findViewById(R.id.tvAppPkg);
            btnLock = itemView.findViewById(R.id.btnLockApp);
            btnStop = itemView.findViewById(R.id.btnForceStop);
        }
    }
}
