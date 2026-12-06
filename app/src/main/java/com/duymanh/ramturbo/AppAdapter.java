package com.duymanh.ramturbo;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class AppAdapter extends RecyclerView.Adapter<AppAdapter.ViewHolder> {

    public interface AppActionListener {
        void onToggleLock(AppItem item);
        void onToggleSelect(AppItem item);
        void onQuickKill(AppItem item);
    }

    private final List<AppItem> items = new ArrayList<>();
    private final AppActionListener listener;

    public AppAdapter(AppActionListener listener) {
        this.listener = listener;
    }

    public void setItems(List<AppItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        AppItem item = items.get(position);
        h.tvAppName.setText(item.appName);
        h.tvPackageName.setText(item.packageName);

        if (item.icon != null) {
            h.ivAppIcon.setImageDrawable(item.icon);
        } else {
            h.ivAppIcon.setImageResource(R.mipmap.ic_launcher);
        }

        if (item.isRunning) {
            h.vRunningDot.setBackgroundResource(R.drawable.bg_dot_green);
            h.tvAppStatus.setText(item.isLocked ? "Đang chạy • 🔒 Đã bảo vệ" : "Đang chạy nền");
            h.tvAppStatus.setTextColor(item.isLocked ? Color.parseColor("#FFB020") : Color.parseColor("#00E5A0"));
            h.tvAppRam.setText(item.ramMb + " MB");
            if (item.ramMb >= 300) {
                h.tvAppRam.setTextColor(Color.parseColor("#FF4D6A"));
            } else if (item.ramMb >= 100) {
                h.tvAppRam.setTextColor(Color.parseColor("#FFB020"));
            } else {
                h.tvAppRam.setTextColor(Color.parseColor("#00C8FF"));
            }
            h.btnQuickKill.setVisibility(item.isLocked ? View.GONE : View.VISIBLE);
        } else {
            h.vRunningDot.setBackgroundResource(R.drawable.bg_dot_gray);
            h.tvAppStatus.setText(item.isLocked ? "Đã dừng • 🔒 Đã bảo vệ" : "Không chạy");
            h.tvAppStatus.setTextColor(Color.parseColor("#526275"));
            h.tvAppRam.setText("0 MB");
            h.tvAppRam.setTextColor(Color.parseColor("#526275"));
            h.btnQuickKill.setVisibility(View.GONE);
        }

        h.cbSelect.setOnCheckedChangeListener(null);
        h.cbSelect.setEnabled(!item.isLocked);
        h.cbSelect.setChecked(!item.isLocked && item.isSelected);
        h.cbSelect.setOnCheckedChangeListener((buttonView, isChecked) -> {
            item.isSelected = isChecked;
            if (listener != null) listener.onToggleSelect(item);
        });

        h.btnLock.setText(item.isLocked ? "🔒" : "🔓");
        h.btnLock.setBackgroundResource(item.isLocked ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        h.btnLock.setOnClickListener(v -> {
            if (listener != null) listener.onToggleLock(item);
        });

        h.btnQuickKill.setOnClickListener(v -> {
            if (listener != null) listener.onQuickKill(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        CheckBox cbSelect;
        ImageView ivAppIcon;
        View vRunningDot;
        TextView tvAppName, tvPackageName, tvAppStatus, tvAppRam, btnQuickKill, btnLock;

        ViewHolder(@NonNull View v) {
            super(v);
            cbSelect = v.findViewById(R.id.cbSelect);
            ivAppIcon = v.findViewById(R.id.ivAppIcon);
            vRunningDot = v.findViewById(R.id.vRunningDot);
            tvAppName = v.findViewById(R.id.tvAppName);
            tvPackageName = v.findViewById(R.id.tvPackageName);
            tvAppStatus = v.findViewById(R.id.tvAppStatus);
            tvAppRam = v.findViewById(R.id.tvAppRam);
            btnQuickKill = v.findViewById(R.id.btnQuickKill);
            btnLock = v.findViewById(R.id.btnLock);
        }
    }
}
