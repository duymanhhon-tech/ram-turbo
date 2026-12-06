package com.duymanh.ramturbo;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private TextView tvStatus, tvRam, tvBrightVal, tvLog;
    private SeekBar seekBright;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Shizuku.OnBinderReceivedListener binderListener = this::updateStatus;
    private final Shizuku.OnRequestPermissionResultListener permListener = (code, res) -> updateStatus();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Shizuku.addBinderReceivedListenerSticky(binderListener);
        Shizuku.addRequestPermissionResultListener(permListener);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0D1117"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 60, 40, 60);
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("⚡ RAM TURBO v3.0 PRO");
        title.setTextColor(Color.parseColor("#00E5FF"));
        title.setTextSize(22);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("by Duy Mạnh • Shizuku Direct Shell");
        sub.setTextColor(Color.parseColor("#8B949E"));
        sub.setPadding(0, 0, 0, 30);
        root.addView(sub);

        // Status Card
        tvStatus = makeCard(root, "Đang kiểm tra Shizuku...", "#161B22");
        Button btnCheck = makeBtn("Kiểm tra / Cấp quyền Shizuku", "#1F6FEB");
        btnCheck.setOnClickListener(v -> requestShizuku());
        root.addView(btnCheck);

        // RAM Card
        tvRam = makeCard(root, "RAM: Đang đọc...", "#161B22");
        Button btnClean = makeBtn("⚡ DỌN RAM & CACHE NGAY", "#238636");
        btnClean.setOnClickListener(v -> runCmd("am kill-all && pm trim-caches 999G", "Dọn RAM & Cache"));
        root.addView(btnClean);

        // Refresh Rate Section
        addLabel(root, "TẦN SỐ QUÉT MÀN HÌNH (Hz)");
        LinearLayout hzRow = new LinearLayout(this);
        hzRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(hzRow);
        addSmallBtn(hzRow, "60Hz", () -> setHz("60"));
        addSmallBtn(hzRow, "90Hz", () -> setHz("90"));
        addSmallBtn(hzRow, "120Hz", () -> setHz("120"));
        addSmallBtn(hzRow, "Auto", () -> runCmd("settings delete system min_refresh_rate; settings delete system peak_refresh_rate; settings delete system user_refresh_rate", "Tần số quét Mặc định"));

        // Brightness Section
        addLabel(root, "ĐỘ SÁNG MÀN HÌNH");
        tvBrightVal = new TextView(this);
        tvBrightVal.setText("Độ sáng: 50% (128/255)");
        tvBrightVal.setTextColor(Color.WHITE);
        root.addView(tvBrightVal);

        seekBright = new SeekBar(this);
        seekBright.setMax(255);
        seekBright.setProgress(128);
        seekBright.setPadding(0, 20, 0, 20);
        seekBright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int pct = (p * 100) / 255;
                tvBrightVal.setText("Độ sáng: " + pct + "% (" + p + "/255)");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                int val = Math.max(5, s.getProgress());
                runCmd("settings put system screen_brightness_mode 0 && settings put system screen_brightness " + val, "Chỉnh độ sáng " + val);
            }
        });
        root.addView(seekBright);

        LinearLayout brRow = new LinearLayout(this);
        brRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(brRow);
        addSmallBtn(brRow, "Tự động", () -> runCmd("settings put system screen_brightness_mode 1", "Bật độ sáng tự động"));
        addSmallBtn(brRow, "Thủ công", () -> runCmd("settings put system screen_brightness_mode 0", "Tắt độ sáng tự động"));

        // Log box
        addLabel(root, "NHẬT KÝ LỆNH");
        tvLog = makeCard(root, "Sẵn sàng.\n", "#010409");
        tvLog.setTextSize(12);

        setContentView(scroll);
        updateStatus();
        updateRam();
    }

    private void setHz(String hz) {
        runCmd("settings put system min_refresh_rate " + hz + " && settings put system peak_refresh_rate " + hz + " && settings put system user_refresh_rate " + hz, "Ép " + hz + "Hz");
    }

    private void requestShizuku() {
        if (!Shizuku.pingBinder()) {
            log("Shizuku chưa chạy! Hãy mở Shizuku-Next và bấm Bắt đầu.");
            updateStatus();
            return;
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(100);
        } else {
            log("Đã có quyền Shizuku (UID: " + Shizuku.getUid() + ").");
            updateStatus();
        }
    }

    private void updateStatus() {
        ui.post(() -> {
            if (!Shizuku.pingBinder()) {
                tvStatus.setText("🔴 Shizuku chưa kết nối (Hãy bật Shizuku-Next)");
                tvStatus.setTextColor(Color.parseColor("#FF7B72"));
            } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                tvStatus.setText("🟡 Đã thấy Shizuku - Chưa cấp quyền");
                tvStatus.setTextColor(Color.parseColor("#D29922"));
            } else {
                tvStatus.setText("🟢 Shizuku đã kết nối (UID: " + Shizuku.getUid() + ")");
                tvStatus.setTextColor(Color.parseColor("#3FB950"));
            }
        });
    }

    private void updateRam() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        long total = mi.totalMem / (1024 * 1024);
        long avail = mi.availMem / (1024 * 1024);
        long used = total - avail;
        tvRam.setText("RAM đang dùng: " + used + " MB / " + total + " MB (Trống: " + avail + " MB)");
    }

    private void runCmd(String cmd, String label) {
        if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            log("❌ Lỗi: Chưa kết nối hoặc chưa cấp quyền Shizuku!");
            return;
        }
        new Thread(() -> {
            try {
                Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
                m.setAccessible(true);
                Process p = (Process) m.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
                BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                StringBuilder out = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) out.append(line).append("\n");
                int code = p.waitFor();
                ui.post(() -> {
                    log((code == 0 ? "✅ " : "⚠️ ") + label + " (exit " + code + ")");
                    updateRam();
                });
            } catch (Throwable t) {
                ui.post(() -> log("❌ Lỗi thực thi: " + t.getMessage()));
            }
        }).start();
    }

    private void log(String msg) {
        tvLog.append("> " + msg + "\n");
    }

    private TextView makeCard(LinearLayout parent, String text, String bg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setPadding(30, 30, 30, 30);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bg));
        gd.setCornerRadius(20);
        tv.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 15, 0, 15);
        tv.setLayoutParams(lp);
        parent.addView(tv);
        return tv;
    }

    private Button makeBtn(String text, String color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(color));
        gd.setCornerRadius(20);
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 10, 0, 20);
        b.setLayoutParams(lp);
        return b;
    }

    private void addSmallBtn(LinearLayout row, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor("#21262D"));
        gd.setCornerRadius(16);
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(8, 10, 8, 10);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        row.addView(b);
    }

    private void addLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#58A6FF"));
        tv.setPadding(0, 25, 0, 10);
        parent.addView(tv);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Shizuku.removeBinderReceivedListener(binderListener);
        Shizuku.removeRequestPermissionResultListener(permListener);
    }
}
