package com.duymanh.ramturbo;

import android.app.ActivityManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

public class MainActivity extends AppCompatActivity {

    private static final int SHIZUKU_REQ_CODE = 1001;

    private static final int MODE_FAST = 0;
    private static final int MODE_DEEP = 1;
    private static final int MODE_GAME = 2;
    private static final int MODE_FREEZE = 3;

    private static final int FILTER_RUNNING = 0;
    private static final int FILTER_ALL = 1;
    private static final int FILTER_LOCKED = 2;

    private int currentMode = MODE_DEEP;
    private int currentFilter = FILTER_RUNNING;
    private String searchQuery = "";
    private boolean isCleaning = false;

    private SharedPreferences prefs;
    private Set<String> lockedPackages = new HashSet<>();
    private final List<AppItem> allApps = new ArrayList<>();
    private AppAdapter appAdapter;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgExecutor = Executors.newFixedThreadPool(2);
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    // Tabs & Nav
    private View tabDashboard, tabApps, tabTools, tabSettings;
    private TextView navDashboard, navApps, navTools, navSettings;

    // Dashboard Views
    private TextView tvRamChipTop, tvShizukuTitle, tvShizukuDesc, btnShizukuAction;
    private View vShizukuDot;
    private RamGaugeView ramGauge;
    private RamGraphView ramGraph;
    private TextView tvRamMainStats, tvRamSubStats, tvModeDesc, btnCleanNow;
    private TextView btnModeFast, btnModeDeep, btnModeGame, btnModeFreeze;
    private TextView tvDashRunningCount, tvDashRunningRam, tvDashTotalFreed, tvDashAutoStatus;
    private TextView tvTerminalLog;
    private ScrollView svTerminal;

    // Apps Views
    private TextView tvAppsHeaderCount, tvAppsHeaderRam;
    private TextView chipFilterRunning, chipFilterAll, chipFilterLocked;
    private EditText etSearchApp;

    // Tools Views
    private SwitchCompat swAutoClean;
    private TextView tvAutoCleanDetail;
    private TextView btnInt15, btnInt30, btnInt60;
    private TextView btnThr75, btnThr80, btnThr85;
    private EditText etCustomCmd;
    private TextView tvCustomCmdOutput;

    // Settings Views
    private TextView tvStatCleanCount, tvStatTotalFreed, tvStatMaxFreed, tvHardwareInfo;
    private SwitchCompat swHaptic, swAutoProtect;

    private final Shizuku.OnRequestPermissionResultListener permissionResultListener = (requestCode, grantResult) -> {
        if (requestCode == SHIZUKU_REQ_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                log("[SHIZUKU] Đã cấp quyền thành công!");
                ShellManager.bindIfReady();
            } else {
                log("[SHIZUKU] Người dùng từ chối quyền Shizuku.");
            }
            updateShizukuUi();
        }
    };

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = () -> {
        log("[SHIZUKU] Đã nhận Shizuku Binder.");
        ShellManager.bindIfReady();
        updateShizukuUi();
    };

    private final Shizuku.OnBinderDeadListener binderDeadListener = () -> {
        log("[SHIZUKU] Shizuku Binder đã dừng.");
        updateShizukuUi();
    };

    private final Runnable ramMonitorTask = new Runnable() {
        @Override
        public void run() {
            updateMemoryStats();
            uiHandler.postDelayed(this, 1800);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("ram_turbo_prefs", MODE_PRIVATE);
        loadLockedPackages();
        bindViews();
        setupListeners();
        setupShizuku();
        updateModeUi();
        updateAutoCleanUi();
        updateStatsUi();
        updateHardwareInfo();

        log("[SYSTEM] RAM Turbo v2.0 PRO sẵn sàng • by Duy Mạnh");
        uiHandler.post(ramMonitorTask);
        scanAppsAsync();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(ramMonitorTask);
        try {
            Shizuku.removeRequestPermissionResultListener(permissionResultListener);
            Shizuku.removeBinderReceivedListener(binderReceivedListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
        } catch (Throwable ignored) {
        }
        bgExecutor.shutdownNow();
        super.onDestroy();
    }

    private void loadLockedPackages() {
        Set<String> saved = prefs.getStringSet("locked_pkgs", null);
        lockedPackages = new HashSet<>();
        if (saved != null) {
            lockedPackages.addAll(saved);
        }
        if (prefs.getBoolean("auto_protect", true)) {
            lockedPackages.add(getPackageName());
            lockedPackages.add("moe.shizuku.privileged.api");
            lockedPackages.add("com.termux");
        }
    }

    private void saveLockedPackages() {
        prefs.edit().putStringSet("locked_pkgs", new HashSet<>(lockedPackages)).apply();
    }

    private void bindViews() {
        tabDashboard = findViewById(R.id.tabDashboard);
        tabApps = findViewById(R.id.tabApps);
        tabTools = findViewById(R.id.tabTools);
        tabSettings = findViewById(R.id.tabSettings);

        navDashboard = findViewById(R.id.navDashboard);
        navApps = findViewById(R.id.navApps);
        navTools = findViewById(R.id.navTools);
        navSettings = findViewById(R.id.navSettings);

        tvRamChipTop = findViewById(R.id.tvRamChipTop);
        vShizukuDot = findViewById(R.id.vShizukuDot);
        tvShizukuTitle = findViewById(R.id.tvShizukuTitle);
        tvShizukuDesc = findViewById(R.id.tvShizukuDesc);
        btnShizukuAction = findViewById(R.id.btnShizukuAction);

        ramGauge = findViewById(R.id.ramGauge);
        ramGraph = findViewById(R.id.ramGraph);
        tvRamMainStats = findViewById(R.id.tvRamMainStats);
        tvRamSubStats = findViewById(R.id.tvRamSubStats);
        tvModeDesc = findViewById(R.id.tvModeDesc);
        btnCleanNow = findViewById(R.id.btnCleanNow);

        btnModeFast = findViewById(R.id.btnModeFast);
        btnModeDeep = findViewById(R.id.btnModeDeep);
        btnModeGame = findViewById(R.id.btnModeGame);
        btnModeFreeze = findViewById(R.id.btnModeFreeze);

        tvDashRunningCount = findViewById(R.id.tvDashRunningCount);
        tvDashRunningRam = findViewById(R.id.tvDashRunningRam);
        tvDashTotalFreed = findViewById(R.id.tvDashTotalFreed);
        tvDashAutoStatus = findViewById(R.id.tvDashAutoStatus);

        tvTerminalLog = findViewById(R.id.tvTerminalLog);
        svTerminal = findViewById(R.id.svTerminal);

        tvAppsHeaderCount = findViewById(R.id.tvAppsHeaderCount);
        tvAppsHeaderRam = findViewById(R.id.tvAppsHeaderRam);
        chipFilterRunning = findViewById(R.id.chipFilterRunning);
        chipFilterAll = findViewById(R.id.chipFilterAll);
        chipFilterLocked = findViewById(R.id.chipFilterLocked);
        etSearchApp = findViewById(R.id.etSearchApp);

        RecyclerView rvApps = findViewById(R.id.rvApps);
        rvApps.setLayoutManager(new LinearLayoutManager(this));
        appAdapter = new AppAdapter(new AppAdapter.AppActionListener() {
            @Override
            public void onToggleLock(AppItem item) {
                item.isLocked = !item.isLocked;
                if (item.isLocked) {
                    item.isSelected = false;
                    lockedPackages.add(item.packageName);
                    log("[LOCK] Đã khóa bảo vệ: " + item.appName);
                } else {
                    lockedPackages.remove(item.packageName);
                    log("[UNLOCK] Đã mở khóa: " + item.appName);
                }
                saveLockedPackages();
                applyAppFilter();
            }

            @Override
            public void onToggleSelect(AppItem item) {
                // Handled in model
            }

            @Override
            public void onQuickKill(AppItem item) {
                quickKillApp(item);
            }
        });
        rvApps.setAdapter(appAdapter);

        swAutoClean = findViewById(R.id.swAutoClean);
        tvAutoCleanDetail = findViewById(R.id.tvAutoCleanDetail);
        btnInt15 = findViewById(R.id.btnInt15);
        btnInt30 = findViewById(R.id.btnInt30);
        btnInt60 = findViewById(R.id.btnInt60);
        btnThr75 = findViewById(R.id.btnThr75);
        btnThr80 = findViewById(R.id.btnThr80);
        btnThr85 = findViewById(R.id.btnThr85);
        etCustomCmd = findViewById(R.id.etCustomCmd);
        tvCustomCmdOutput = findViewById(R.id.tvCustomCmdOutput);

        tvStatCleanCount = findViewById(R.id.tvStatCleanCount);
        tvStatTotalFreed = findViewById(R.id.tvStatTotalFreed);
        tvStatMaxFreed = findViewById(R.id.tvStatMaxFreed);
        tvHardwareInfo = findViewById(R.id.tvHardwareInfo);
        swHaptic = findViewById(R.id.swHaptic);
        swAutoProtect = findViewById(R.id.swAutoProtect);

        swHaptic.setChecked(prefs.getBoolean("haptic_enabled", true));
        swAutoProtect.setChecked(prefs.getBoolean("auto_protect", true));
    }

    private void setupListeners() {
        navDashboard.setOnClickListener(v -> switchTab(0));
        navApps.setOnClickListener(v -> {
            switchTab(1);
            scanAppsAsync();
        });
        navTools.setOnClickListener(v -> switchTab(2));
        navSettings.setOnClickListener(v -> {
            switchTab(3);
            updateStatsUi();
            updateHardwareInfo();
        });

        findViewById(R.id.cardRunningSummary).setOnClickListener(v -> {
            switchTab(1);
            scanAppsAsync();
        });

        btnShizukuAction.setOnClickListener(v -> requestOrConnectShizuku());

        btnModeFast.setOnClickListener(v -> { currentMode = MODE_FAST; updateModeUi(); });
        btnModeDeep.setOnClickListener(v -> { currentMode = MODE_DEEP; updateModeUi(); });
        btnModeGame.setOnClickListener(v -> { currentMode = MODE_GAME; updateModeUi(); });
        btnModeFreeze.setOnClickListener(v -> { currentMode = MODE_FREEZE; updateModeUi(); });

        btnCleanNow.setOnClickListener(v -> runCleanNow());
        findViewById(R.id.btnClearLog).setOnClickListener(v -> tvTerminalLog.setText("[SYSTEM] Đã xóa nhật ký."));

        // Apps tab
        findViewById(R.id.btnRescanApps).setOnClickListener(v -> scanAppsAsync());
        chipFilterRunning.setOnClickListener(v -> { currentFilter = FILTER_RUNNING; updateFilterUi(); applyAppFilter(); });
        chipFilterAll.setOnClickListener(v -> { currentFilter = FILTER_ALL; updateFilterUi(); applyAppFilter(); });
        chipFilterLocked.setOnClickListener(v -> { currentFilter = FILTER_LOCKED; updateFilterUi(); applyAppFilter(); });

        etSearchApp.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().trim().toLowerCase(Locale.ROOT);
                applyAppFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        findViewById(R.id.btnSelectAllApps).setOnClickListener(v -> {
            for (AppItem item : allApps) {
                if (!item.isLocked && (currentFilter != FILTER_RUNNING || item.isRunning)) {
                    item.isSelected = true;
                }
            }
            applyAppFilter();
            toast("Đã chọn tất cả app không khóa");
        });

        findViewById(R.id.btnKillSelectedApps).setOnClickListener(v -> killSelectedAppsOnly());

        // Tools tab: Auto clean
        swAutoClean.setChecked(prefs.getBoolean("auto_clean_on", false));
        swAutoClean.setOnCheckedChangeListener((btn, isChecked) -> {
            prefs.edit().putBoolean("auto_clean_on", isChecked).apply();
            Intent svc = new Intent(this, AutoCleanService.class);
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
                log("[AUTO] Đã bật dịch vụ tự dọn RAM định kỳ.");
            } else {
                stopService(svc);
                log("[AUTO] Đã tắt tự dọn RAM định kỳ.");
            }
            updateAutoCleanUi();
        });

        btnInt15.setOnClickListener(v -> { prefs.edit().putInt("auto_interval", 15).apply(); updateAutoCleanUi(); });
        btnInt30.setOnClickListener(v -> { prefs.edit().putInt("auto_interval", 30).apply(); updateAutoCleanUi(); });
        btnInt60.setOnClickListener(v -> { prefs.edit().putInt("auto_interval", 60).apply(); updateAutoCleanUi(); });

        btnThr75.setOnClickListener(v -> { prefs.edit().putInt("auto_threshold", 75).apply(); updateAutoCleanUi(); });
        btnThr80.setOnClickListener(v -> { prefs.edit().putInt("auto_threshold", 80).apply(); updateAutoCleanUi(); });
        btnThr85.setOnClickListener(v -> { prefs.edit().putInt("auto_threshold", 85).apply(); updateAutoCleanUi(); });

        // Tools tab: One-tap tweaks
        findViewById(R.id.btnToolTrimCache).setOnClickListener(v ->
                runSingleShellTool("Xóa Cache hệ thống", "pm trim-caches 999G"));

        findViewById(R.id.btnToolDexopt).setOnClickListener(v ->
                runSingleShellTool("Biên dịch ART/Dalvik", "cmd package bg-dexopt-job"));

        findViewById(R.id.btnHz120).setOnClickListener(v ->
                runSingleShellTool("Ép 120Hz", "settings put system min_refresh_rate 120 && settings put system peak_refresh_rate 120 && settings put system user_refresh_rate 120"));

        findViewById(R.id.btnHzDefault).setOnClickListener(v ->
                runSingleShellTool("Khôi phục Hz mặc định", "settings delete system min_refresh_rate && settings delete system peak_refresh_rate && settings delete system user_refresh_rate"));

        findViewById(R.id.btnAnim025).setOnClickListener(v ->
                runSingleShellTool("Hiệu ứng 0.25x", "settings put global window_animation_scale 0.25 && settings put global transition_animation_scale 0.25 && settings put global animator_duration_scale 0.25"));

        findViewById(R.id.btnAnim05).setOnClickListener(v ->
                runSingleShellTool("Hiệu ứng 0.5x", "settings put global window_animation_scale 0.5 && settings put global transition_animation_scale 0.5 && settings put global animator_duration_scale 0.5"));

        findViewById(R.id.btnAnim10).setOnClickListener(v ->
                runSingleShellTool("Hiệu ứng 1.0x", "settings put global window_animation_scale 1.0 && settings put global transition_animation_scale 1.0 && settings put global animator_duration_scale 1.0"));

        findViewById(R.id.btnRunCustomCmd).setOnClickListener(v -> {
            String cmd = etCustomCmd.getText().toString().trim();
            if (cmd.isEmpty()) return;
            if (!ShellManager.isConnected()) {
                tvCustomCmdOutput.setText("❌ Chưa kết nối Shizuku!");
                return;
            }
            tvCustomCmdOutput.setText("$ " + cmd + "\nĐang chạy...");
            bgExecutor.execute(() -> {
                String out = ShellManager.exec(cmd);
                uiHandler.post(() -> tvCustomCmdOutput.setText("$ " + cmd + "\n" + (out.isEmpty() ? "(Xong - không có output)" : out)));
            });
        });

        // Settings tab
        swHaptic.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean("haptic_enabled", c).apply());
        swAutoProtect.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean("auto_protect", c).apply();
            loadLockedPackages();
            saveLockedPackages();
        });

        findViewById(R.id.btnResetStats).setOnClickListener(v -> {
            prefs.edit()
                    .putInt("stat_clean_count", 0)
                    .putLong("stat_total_freed", 0)
                    .putLong("stat_max_freed", 0)
                    .apply();
            updateStatsUi();
            toast("Đã đặt lại dữ liệu thống kê");
        });
    }

    private void switchTab(int idx) {
        tabDashboard.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        tabApps.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        tabTools.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
        tabSettings.setVisibility(idx == 3 ? View.VISIBLE : View.GONE);

        int active = Color.parseColor("#00E5A0");
        int inactive = Color.parseColor("#8B9CB0");
        navDashboard.setTextColor(idx == 0 ? active : inactive);
        navApps.setTextColor(idx == 1 ? active : inactive);
        navTools.setTextColor(idx == 2 ? active : inactive);
        navSettings.setTextColor(idx == 3 ? active : inactive);
    }

    private void setupShizuku() {
        try {
            Shizuku.addRequestPermissionResultListener(permissionResultListener);
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
        } catch (Throwable t) {
            log("[WARN] Không thể đăng ký Shizuku listener: " + t.getMessage());
        }

        ShellManager.setStatusListener((connected, uid, msg) -> uiHandler.post(() -> {
            log("[SHIZUKU] " + msg);
            updateShizukuUi();
            if (connected) {
                scanAppsAsync();
            }
        }));

        ShellManager.bindIfReady();
        updateShizukuUi();
    }

    private void requestOrConnectShizuku() {
        if (!ShellManager.isShizukuAlive()) {
            toast("Hãy mở ứng dụng Shizuku và khởi động dịch vụ trước!");
            log("[SHIZUKU] Chưa thấy dịch vụ Shizuku chạy nền.");
            return;
        }
        if (!ShellManager.hasPermission()) {
            log("[SHIZUKU] Đang gửi yêu cầu cấp quyền...");
            Shizuku.requestPermission(SHIZUKU_REQ_CODE);
        } else if (!ShellManager.isConnected()) {
            log("[SHIZUKU] Đang kết nối lại Shell Service...");
            ShellManager.bindIfReady();
        } else {
            toast("Shizuku đã kết nối sẵn sàng!");
        }
    }

    private void updateShizukuUi() {
        if (ShellManager.isConnected()) {
            vShizukuDot.setBackgroundResource(R.drawable.bg_dot_green);
            tvShizukuTitle.setText("Shizuku đã cấp quyền & kết nối");
            tvShizukuDesc.setText("Sẵn sàng đọc RAM thật từng app • ADB SHELL (UID 2000)");
            btnShizukuAction.setText("Đã bật ✓");
            btnShizukuAction.setBackgroundResource(R.drawable.bg_chip_active);
            btnShizukuAction.setTextColor(Color.parseColor("#00E5A0"));
        } else if (ShellManager.hasPermission()) {
            vShizukuDot.setBackgroundResource(R.drawable.bg_dot_amber);
            tvShizukuTitle.setText("Đã cấp quyền - Đang kết nối Shell...");
            tvShizukuDesc.setText("Bấm nút bên cạnh nếu kết nối chậm");
            btnShizukuAction.setText("Kết nối");
            btnShizukuAction.setBackgroundResource(R.drawable.bg_chip);
            btnShizukuAction.setTextColor(Color.parseColor("#FFB020"));
        } else if (ShellManager.isShizukuAlive()) {
            vShizukuDot.setBackgroundResource(R.drawable.bg_dot_amber);
            tvShizukuTitle.setText("Chưa cấp quyền Shizuku");
            tvShizukuDesc.setText("Bấm Cấp quyền để bật dọn sâu & đo RAM thật");
            btnShizukuAction.setText("Cấp quyền");
            btnShizukuAction.setBackgroundResource(R.drawable.bg_chip_active);
            btnShizukuAction.setTextColor(Color.parseColor("#00E5A0"));
        } else {
            vShizukuDot.setBackgroundResource(R.drawable.bg_dot_gray);
            tvShizukuTitle.setText("Shizuku chưa chạy");
            tvShizukuDesc.setText("Mở Shizuku / Shizuku-Next rồi bấm Kết nối lại");
            btnShizukuAction.setText("Kiểm tra");
            btnShizukuAction.setBackgroundResource(R.drawable.bg_chip);
            btnShizukuAction.setTextColor(Color.parseColor("#8B9CB0"));
        }
    }

    private void updateModeUi() {
        setChip(btnModeFast, currentMode == MODE_FAST);
        setChip(btnModeDeep, currentMode == MODE_DEEP);
        setChip(btnModeGame, currentMode == MODE_GAME);
        setChip(btnModeFreeze, currentMode == MODE_FREEZE);

        switch (currentMode) {
            case MODE_FAST:
                tvModeDesc.setText("Dọn Nhanh: Dọn tiến trình nền an toàn + xóa cache hệ thống (giữ nguyên app đang mở)");
                break;
            case MODE_DEEP:
                tvModeDesc.setText("Dọn Sâu: Ép dừng app đã chọn (bỏ qua app khóa) + am kill-all + trim-caches 999G");
                break;
            case MODE_GAME:
                tvModeDesc.setText("Chế độ Game: Ép dừng toàn bộ app ngốn RAM + xả cache tối đa + ép 120Hz mượt mà");
                break;
            case MODE_FREEZE:
                tvModeDesc.setText("Ngủ Đông: Đưa các app đã chọn về trạng thái App Standby / Idle chống tự chạy lại");
                break;
        }
    }

    private void updateFilterUi() {
        setChip(chipFilterRunning, currentFilter == FILTER_RUNNING);
        setChip(chipFilterAll, currentFilter == FILTER_ALL);
        setChip(chipFilterLocked, currentFilter == FILTER_LOCKED);
    }

    private void updateAutoCleanUi() {
        int interval = prefs.getInt("auto_interval", 30);
        int threshold = prefs.getInt("auto_threshold", 80);
        boolean on = prefs.getBoolean("auto_clean_on", false);

        setChip(btnInt15, interval == 15);
        setChip(btnInt30, interval == 30);
        setChip(btnInt60, interval == 60);

        setChip(btnThr75, threshold == 75);
        setChip(btnThr80, threshold == 80);
        setChip(btnThr85, threshold == 85);

        tvAutoCleanDetail.setText(on
                ? "ĐANG BẬT: Tự quét mỗi " + interval + " phút, dọn khi RAM > " + threshold + "%"
                : "Đang tắt • Chu kỳ: " + interval + " phút | Ngưỡng: > " + threshold + "%");
        tvDashAutoStatus.setText(on ? "Auto: Bật (" + interval + "p / >" + threshold + "%)" : "Auto-Clean: Tắt");
        tvDashAutoStatus.setTextColor(on ? Color.parseColor("#00E5A0") : Color.parseColor("#526275"));
    }

    private void setChip(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        tv.setTextColor(active ? Color.parseColor("#00E5A0") : Color.parseColor("#8B9CB0"));
    }

    private void updateMemoryStats() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (am == null) return;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);

        double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
        double availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0);
        double usedGb = Math.max(0, totalGb - availGb);
        float pct = totalGb > 0 ? (float) ((usedGb / totalGb) * 100.0) : 0f;

        int roundedRealGb = estimateNominalRamGb(totalGb);
        tvRamChipTop.setText(roundedRealGb + " GB");
        ramGauge.setProgress(pct, String.format(Locale.US, "%.2f / %.2f GB", usedGb, totalGb));
        ramGraph.addSample(pct);

        tvRamMainStats.setText(String.format(Locale.US, "Đang dùng: %.2f GB  |  Trống: %.2f GB", usedGb, availGb));

        Map<String, Long> meminfo = readProcMeminfo();
        long cachedMb = meminfo.getOrDefault("Cached", 0L) / 1024L;
        long swapTotalMb = meminfo.getOrDefault("SwapTotal", 0L) / 1024L;
        long swapFreeMb = meminfo.getOrDefault("SwapFree", 0L) / 1024L;
        long swapUsedMb = Math.max(0, swapTotalMb - swapFreeMb);
        float batTemp = getBatteryTemp();

        tvRamSubStats.setText(String.format(Locale.US,
                "Cache: %d MB  |  ZRAM: %d / %d MB  |  Pin: %.1f°C",
                cachedMb, swapUsedMb, swapTotalMb, batTemp));
    }

    private int estimateNominalRamGb(double usableGb) {
        int[] tiers = {2, 3, 4, 6, 8, 12, 16, 24};
        for (int t : tiers) {
            if (usableGb <= t + 0.2) return t;
        }
        return (int) Math.ceil(usableGb);
    }

    private Map<String, Long> readProcMeminfo() {
        Map<String, Long> map = new HashMap<>();
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split("[:\\s]+");
                if (parts.length >= 2) {
                    try {
                        map.put(parts[0], Long.parseLong(parts[1]));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return map;
    }

    private float getBatteryTemp() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return 0f;
        int temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        return temp / 10f;
    }

    private int getBatteryLevel() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return 0;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return scale > 0 ? (level * 100) / scale : 0;
    }

    private void scanAppsAsync() {
        bgExecutor.execute(() -> {
            PackageManager pm = getPackageManager();
            Set<String> userPackages = new HashSet<>();

            // 1. Lấy danh sách gói người dùng qua PackageManager
            try {
                List<ApplicationInfo> installed = pm.getInstalledApplications(PackageManager.GET_META_DATA);
                for (ApplicationInfo ai : installed) {
                    boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    boolean isUpdatedSystem = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                    if (!isSystem || isUpdatedSystem) {
                        userPackages.add(ai.packageName);
                    }
                }
            } catch (Throwable ignored) {
            }

            // 2. Lấy thêm qua Shizuku (vượt hạn chế ẩn danh sách app trên HyperOS/Android 14+)
            Map<String, Integer> rssMbMap = new HashMap<>();
            if (ShellManager.isConnected()) {
                String pkgOut = ShellManager.exec("pm list packages -3");
                for (String line : pkgOut.split("\n")) {
                    line = line.trim();
                    if (line.startsWith("package:")) {
                        userPackages.add(line.substring("package:".length()).trim());
                    }
                }

                // Đọc RAM thật (RSS KB) của toàn bộ tiến trình đang chạy
                String psOut = ShellManager.exec("ps -A -o RSS,NAME");
                for (String line : psOut.split("\n")) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("RSS")) continue;
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 2) {
                        try {
                            long rssKb = Long.parseLong(parts[0]);
                            String procName = parts[1];
                            int colon = procName.indexOf(':');
                            String basePkg = colon > 0 ? procName.substring(0, colon) : procName;
                            int mb = (int) Math.max(1, rssKb / 1024L);
                            rssMbMap.put(basePkg, rssMbMap.getOrDefault(basePkg, 0) + mb);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }

            List<AppItem> result = new ArrayList<>();
            int runningCount = 0;
            int totalUserRamMb = 0;

            for (String pkg : userPackages) {
                String label = pkg;
                Drawable icon = null;
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    CharSequence cs = pm.getApplicationLabel(ai);
                    if (cs != null) label = cs.toString();
                    icon = pm.getApplicationIcon(ai);
                } catch (Throwable ignored) {
                    int lastDot = pkg.lastIndexOf('.');
                    if (lastDot > 0 && lastDot < pkg.length() - 1) {
                        label = pkg.substring(lastDot + 1);
                    }
                }

                int ramMb = rssMbMap.getOrDefault(pkg, 0);
                boolean isRunning = ramMb > 0;
                if (isRunning) {
                    runningCount++;
                    totalUserRamMb += ramMb;
                }
                boolean locked = lockedPackages.contains(pkg);
                result.add(new AppItem(pkg, label, icon, ramMb, isRunning, locked));
            }

            // Sắp xếp: Đang chạy lên đầu -> RAM lớn nhất lên đầu -> Tên A-Z
            Collections.sort(result, (a, b) -> {
                if (a.isRunning != b.isRunning) return a.isRunning ? -1 : 1;
                if (a.ramMb != b.ramMb) return Integer.compare(b.ramMb, a.ramMb);
                return a.appName.compareToIgnoreCase(b.appName);
            });

            int finalRunningCount = runningCount;
            int finalTotalRam = totalUserRamMb;

            uiHandler.post(() -> {
                allApps.clear();
                allApps.addAll(result);
                tvAppsHeaderCount.setText("Ứng dụng người dùng (" + allApps.size() + ") • Đang chạy: " + finalRunningCount);
                tvAppsHeaderRam.setText("Tổng RAM app người dùng đang chiếm: " + finalTotalRam + " MB");
                tvDashRunningCount.setText(finalRunningCount + " app");
                tvDashRunningRam.setText("Đang ăn " + finalTotalRam + " MB • Bấm xem →");
                applyAppFilter();
            });
        });
    }

    private void applyAppFilter() {
        List<AppItem> filtered = new ArrayList<>();
        for (AppItem item : allApps) {
            if (currentFilter == FILTER_RUNNING && !item.isRunning) continue;
            if (currentFilter == FILTER_LOCKED && !item.isLocked) continue;
            if (!searchQuery.isEmpty()) {
                boolean matchName = item.appName.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean matchPkg = item.packageName.toLowerCase(Locale.ROOT).contains(searchQuery);
                if (!matchName && !matchPkg) continue;
            }
            filtered.add(item);
        }
        appAdapter.setItems(filtered);
    }

    private void quickKillApp(AppItem item) {
        if (!ShellManager.isConnected()) {
            toast("Cần kết nối Shizuku để ép dừng ứng dụng!");
            return;
        }
        bgExecutor.execute(() -> {
            ShellManager.exec("am force-stop " + item.packageName);
            uiHandler.post(() -> {
                log("$ am force-stop " + item.packageName + " (" + item.ramMb + " MB)");
                toast("Đã dừng " + item.appName);
                vibrateLight();
                scanAppsAsync();
                updateMemoryStats();
            });
        });
    }

    private void killSelectedAppsOnly() {
        if (!ShellManager.isConnected()) {
            toast("Cần kết nối Shizuku để ép dừng ứng dụng!");
            return;
        }
        List<AppItem> targets = new ArrayList<>();
        for (AppItem item : allApps) {
            if (item.isSelected && !item.isLocked) targets.add(item);
        }
        if (targets.isEmpty()) {
            toast("Chưa chọn ứng dụng nào để dừng!");
            return;
        }
        toast("Đang dừng " + targets.size() + " ứng dụng...");
        bgExecutor.execute(() -> {
            long beforeAvail = getAvailMemMb();
            for (AppItem item : targets) {
                ShellManager.exec("am force-stop " + item.packageName);
                uiHandler.post(() -> log("$ am force-stop " + item.packageName));
            }
            try { Thread.sleep(500); } catch (InterruptedException ignored) {}
            long freed = Math.max(0, getAvailMemMb() - beforeAvail);
            recordCleanStat(freed);
            uiHandler.post(() -> {
                log("[KẾT QUẢ] Đã dừng " + targets.size() + " app, giải phóng +" + freed + " MB RAM thật.");
                vibrateLight();
                updateStatsUi();
                updateMemoryStats();
                scanAppsAsync();
                toast("Xong! Giải phóng +" + freed + " MB RAM");
            });
        });
    }

    private void runCleanNow() {
        if (isCleaning) return;
        isCleaning = true;
        btnCleanNow.setText("⏳ ĐANG DỌN RAM...");

        bgExecutor.execute(() -> {
            long beforeAvail = getAvailMemMb();
            boolean hasShizuku = ShellManager.isConnected();

            String modeName = currentMode == MODE_FAST ? "DỌN NHANH"
                    : currentMode == MODE_DEEP ? "DỌN SÂU"
                    : currentMode == MODE_GAME ? "CHẾ ĐỘ GAME 120FPS"
                    : "NGỦ ĐÔNG ỨNG DỤNG";

            uiHandler.post(() -> log("=== BẮT ĐẦU: " + modeName + " ==="));

            if (hasShizuku) {
                if (currentMode == MODE_FAST) {
                    uiHandler.post(() -> log("$ am kill-all"));
                    ShellManager.exec("am kill-all");
                    uiHandler.post(() -> log("$ pm trim-caches 128G"));
                    ShellManager.exec("pm trim-caches 128G");
                } else if (currentMode == MODE_DEEP || currentMode == MODE_GAME) {
                    int killed = 0;
                    for (AppItem item : new ArrayList<>(allApps)) {
                        if (!item.isLocked && (item.isSelected || (currentMode == MODE_GAME && item.isRunning))) {
                            ShellManager.exec("am force-stop " + item.packageName);
                            killed++;
                            final String pkgLog = item.packageName + " (" + item.ramMb + " MB)";
                            uiHandler.post(() -> log("$ am force-stop " + pkgLog));
                        }
                    }
                    uiHandler.post(() -> log("$ am kill-all"));
                    ShellManager.exec("am kill-all");
                    uiHandler.post(() -> log("$ pm trim-caches 999G"));
                    ShellManager.exec("pm trim-caches 999G");
                    uiHandler.post(() -> log("$ cmd activity clear-debug-app"));
                    ShellManager.exec("cmd activity clear-debug-app");

                    if (currentMode == MODE_GAME) {
                        uiHandler.post(() -> log("$ settings put system peak_refresh_rate 120"));
                        ShellManager.exec("settings put system min_refresh_rate 120 && settings put system peak_refresh_rate 120");
                    }
                    final int finalKilled = killed;
                    uiHandler.post(() -> log("[INFO] Đã ép dừng " + finalKilled + " ứng dụng nền."));
                } else if (currentMode == MODE_FREEZE) {
                    int frozen = 0;
                    for (AppItem item : new ArrayList<>(allApps)) {
                        if (!item.isLocked && item.isSelected) {
                            ShellManager.exec("am set-inactive " + item.packageName + " true");
                            ShellManager.exec("am make-uid-idle " + item.packageName);
                            frozen++;
                            final String pkgLog = item.packageName;
                            uiHandler.post(() -> log("$ am set-inactive " + pkgLog + " true"));
                        }
                    }
                    final int finalFrozen = frozen;
                    uiHandler.post(() -> log("[INFO] Đã đưa " + finalFrozen + " ứng dụng vào trạng thái ngủ đông."));
                }
            } else {
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                if (am != null) {
                    for (AppItem item : new ArrayList<>(allApps)) {
                        if (!item.isLocked && item.isSelected) {
                            am.killBackgroundProcesses(item.packageName);
                        }
                    }
                }
                System.gc();
                uiHandler.post(() -> log("[FALLBACK] Đã chạy dọn cơ bản (chưa có Shizuku)."));
            }

            try { Thread.sleep(650); } catch (InterruptedException ignored) {}
            long freed = Math.max(0, getAvailMemMb() - beforeAvail);
            recordCleanStat(freed);

            uiHandler.post(() -> {
                isCleaning = false;
                btnCleanNow.setText("⚡ DỌN RAM NGAY");
                log("[KẾT QUẢ] Hoàn tất! Giải phóng +" + freed + " MB RAM thật" + (hasShizuku ? " [SHIZUKU]" : ""));
                vibrateLight();
                updateStatsUi();
                updateMemoryStats();
                scanAppsAsync();
                toast("Đã giải phóng +" + freed + " MB RAM!");
            });
        });
    }

    private void runSingleShellTool(String title, String cmd) {
        if (!ShellManager.isConnected()) {
            toast("Hãy cấp quyền & kết nối Shizuku trước!");
            return;
        }
        toast("Đang chạy: " + title + "...");
        log("[TOOL] " + title + " -> $ " + cmd);
        bgExecutor.execute(() -> {
            String res = ShellManager.exec(cmd);
            uiHandler.post(() -> {
                log("[TOOL] Xong: " + title + (res.isEmpty() ? "" : " | " + res));
                vibrateLight();
                toast("Hoàn tất: " + title);
            });
        });
    }

    private long getAvailMemMb() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (am == null) return 0;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem / (1024L * 1024L);
    }

    private void recordCleanStat(long freedMb) {
        int count = prefs.getInt("stat_clean_count", 0) + 1;
        long total = prefs.getLong("stat_total_freed", 0) + freedMb;
        long max = Math.max(prefs.getLong("stat_max_freed", 0), freedMb);
        prefs.edit()
                .putInt("stat_clean_count", count)
                .putLong("stat_total_freed", total)
                .putLong("stat_max_freed", max)
                .apply();
    }

    private void updateStatsUi() {
        int count = prefs.getInt("stat_clean_count", 0);
        long total = prefs.getLong("stat_total_freed", 0);
        long max = prefs.getLong("stat_max_freed", 0);

        String totalStr = total >= 1024
                ? String.format(Locale.US, "%.2f GB", total / 1024.0)
                : total + " MB";

        tvStatCleanCount.setText(String.valueOf(count));
        tvStatTotalFreed.setText(totalStr);
        tvStatMaxFreed.setText("Kỷ lục 1 lần dọn: " + max + " MB");
        tvDashTotalFreed.setText(totalStr);
    }

    private void updateHardwareInfo() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        double totalGb = 0;
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
        }
        long uptimeMin = SystemClock.elapsedRealtime() / 60000L;
        long upH = uptimeMin / 60;
        long upM = uptimeMin % 60;
        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown";

        String info = String.format(Locale.US,
                "• Thiết bị: %s %s\n" +
                "• Android: %s (API %d)\n" +
                "• CPU: %d nhân (%s)\n" +
                "• RAM: %d GB (%.2f GB khả dụng phần cứng)\n" +
                "• Pin: %d%% • Nhiệt độ: %.1f°C\n" +
                "• Thời gian hoạt động (Uptime): %d giờ %d phút",
                Build.MANUFACTURER.toUpperCase(Locale.ROOT), Build.MODEL,
                Build.VERSION.RELEASE, Build.VERSION.SDK_INT,
                Runtime.getRuntime().availableProcessors(), abi,
                estimateNominalRamGb(totalGb), totalGb,
                getBatteryLevel(), getBatteryTemp(),
                upH, upM
        );
        tvHardwareInfo.setText(info);
    }

    private void log(String msg) {
        String ts = timeFmt.format(new Date());
        tvTerminalLog.append("\n[" + ts + "] " + msg);
        svTerminal.post(() -> svTerminal.fullScroll(View.FOCUS_DOWN));
    }

    private void vibrateLight() {
        if (!prefs.getBoolean("haptic_enabled", true)) return;
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(35);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
