package com.duymanh.ramturbo;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.io.BufferedReader;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

public class MainActivity extends AppCompatActivity {

    private static final int SHIZUKU_PERMISSION_CODE = 1001;
    private static final String PREFS_NAME = "ram_turbo_prefs";
    private static final String KEY_WHITELIST = "whitelisted_packages";

    private static final int MODE_FAST = 0;
    private static final int MODE_DEEP = 1;
    private static final int MODE_GAMING = 2;

    private int currentMode = MODE_DEEP;
    private boolean isCleaning = false;

    private RamGaugeView ramGaugeView;
    private TextView tvShizukuStatus;
    private TextView tvShizukuSub;
    private View dotShizuku;
    private MaterialButton btnShizuku;
    private MaterialButton btnCleanNow;
    private MaterialButton btnModeFast;
    private MaterialButton btnModeDeep;
    private MaterialButton btnModeGaming;
    private TextView tvDeviceInfo;
    private TextView tvRamDetail;
    private TextView tvZramDetail;
    private TextView tvTerminal;
    private ScrollView scrollTerminal;
    private TextView tvAppListHeader;
    private RecyclerView rvApps;

    private final List<AppItem> appList = new ArrayList<>();
    private AppAdapter appAdapter;
    private Set<String> whitelistedPackages = new HashSet<>();
    private SharedPreferences prefs;

    private IShellService shellService = null;
    private boolean isServiceBound = false;
    private Shizuku.UserServiceArgs userServiceArgs;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final StringBuilder logBuffer = new StringBuilder();

    private final Runnable ramRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            updateRamMetrics();
            mainHandler.postDelayed(this, 1500);
        }
    };

    private final ServiceConnection userServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (binder != null && binder.pingBinder()) {
                shellService = IShellService.Stub.asInterface(binder);
                isServiceBound = true;
                mainHandler.post(() -> {
                    updateShizukuUI();
                    appendLog("[SHIZUKU] Đã kết nối Shell Service (UID " + safeGetShizukuUid() + ")");
                });
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            shellService = null;
            isServiceBound = false;
            mainHandler.post(() -> {
                updateShizukuUI();
                appendLog("[SHIZUKU] Mất kết nối Shell Service.");
            });
        }
    };

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = () -> mainHandler.post(() -> {
        updateShizukuUI();
        if (hasShizukuPermission() && !isServiceBound) {
            bindShellService();
        }
    });

    private final Shizuku.OnBinderDeadListener binderDeadListener = () -> mainHandler.post(() -> {
        shellService = null;
        isServiceBound = false;
        updateShizukuUI();
        appendLog("[SHIZUKU] Dịch vụ Shizuku đã dừng.");
    });

    private final Shizuku.OnRequestPermissionResultListener permissionResultListener = (requestCode, grantResult) -> {
        if (requestCode == SHIZUKU_PERMISSION_CODE) {
            mainHandler.post(() -> {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "Đã cấp quyền Shizuku thành công!", Toast.LENGTH_SHORT).show();
                    appendLog("[SHIZUKU] Người dùng đã cấp quyền thành công!");
                    bindShellService();
                } else {
                    Toast.makeText(this, "Bạn đã từ chối quyền Shizuku.", Toast.LENGTH_SHORT).show();
                    appendLog("[SHIZUKU] Quyền Shizuku bị từ chối.");
                }
                updateShizukuUI();
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        whitelistedPackages = new HashSet<>(prefs.getStringSet(KEY_WHITELIST, new HashSet<>()));

        initViews();
        setupUserServiceArgs();
        setupListeners();
        loadHardwareInfo();
        updateModeButtons();
        updateRamMetrics();
        loadInstalledAppsAsync();

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
        Shizuku.addBinderDeadListener(binderDeadListener);
        Shizuku.addRequestPermissionResultListener(permissionResultListener);

        updateShizukuUI();
        appendLog("[SYSTEM] RAM Turbo sẵn sàng. Tự động đọc thông số RAM thật của máy.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateShizukuUI();
        if (Shizuku.pingBinder() && hasShizukuPermission() && !isServiceBound) {
            bindShellService();
        }
        mainHandler.removeCallbacks(ramRefreshRunnable);
        mainHandler.post(ramRefreshRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(ramRefreshRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacks(ramRefreshRunnable);
        Shizuku.removeBinderReceivedListener(binderReceivedListener);
        Shizuku.removeBinderDeadListener(binderDeadListener);
        Shizuku.removeRequestPermissionResultListener(permissionResultListener);
        if (isServiceBound && Shizuku.pingBinder()) {
            try {
                Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true);
            } catch (Exception ignored) {
            }
        }
        executor.shutdownNow();
    }

    private void initViews() {
        ramGaugeView = findViewById(R.id.ramGaugeView);
        tvShizukuStatus = findViewById(R.id.tvShizukuStatus);
        tvShizukuSub = findViewById(R.id.tvShizukuSub);
        dotShizuku = findViewById(R.id.dotShizuku);
        btnShizuku = findViewById(R.id.btnShizuku);
        btnCleanNow = findViewById(R.id.btnCleanNow);
        btnModeFast = findViewById(R.id.btnModeFast);
        btnModeDeep = findViewById(R.id.btnModeDeep);
        btnModeGaming = findViewById(R.id.btnModeGaming);
        tvDeviceInfo = findViewById(R.id.tvDeviceInfo);
        tvRamDetail = findViewById(R.id.tvRamDetail);
        tvZramDetail = findViewById(R.id.tvZramDetail);
        tvTerminal = findViewById(R.id.tvTerminal);
        scrollTerminal = findViewById(R.id.scrollTerminal);
        tvAppListHeader = findViewById(R.id.tvAppListHeader);
        rvApps = findViewById(R.id.rvApps);

        rvApps.setLayoutManager(new LinearLayoutManager(this));
        rvApps.setNestedScrollingEnabled(false);
        appAdapter = new AppAdapter(appList, new AppAdapter.OnAppActionListener() {
            @Override
            public void onToggleWhitelist(AppItem item, int position) {
                item.whitelisted = !item.whitelisted;
                if (item.whitelisted) {
                    whitelistedPackages.add(item.packageName);
                    appendLog("[LOCK] Đã khóa bảo vệ: " + item.name);
                } else {
                    whitelistedPackages.remove(item.packageName);
                    appendLog("[UNLOCK] Đã mở khóa: " + item.name);
                }
                prefs.edit().putStringSet(KEY_WHITELIST, new HashSet<>(whitelistedPackages)).apply();
                if (position >= 0 && position < appList.size()) {
                    appAdapter.notifyItemChanged(position);
                }
            }

            @Override
            public void onForceStop(AppItem item) {
                forceStopSingleApp(item);
            }
        });
        rvApps.setAdapter(appAdapter);
    }

    private void setupUserServiceArgs() {
        userServiceArgs = new Shizuku.UserServiceArgs(
                new ComponentName(BuildConfig.APPLICATION_ID, ShellUserService.class.getName()))
                .daemon(false)
                .processNameSuffix("shizuku_service")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE);
    }

    private void setupListeners() {
        btnShizuku.setOnClickListener(v -> handleShizukuButtonClick());

        btnModeFast.setOnClickListener(v -> {
            currentMode = MODE_FAST;
            updateModeButtons();
        });
        btnModeDeep.setOnClickListener(v -> {
            currentMode = MODE_DEEP;
            updateModeButtons();
        });
        btnModeGaming.setOnClickListener(v -> {
            currentMode = MODE_GAMING;
            updateModeButtons();
        });

        btnCleanNow.setOnClickListener(v -> {
            if (!isCleaning) {
                runRamClean();
            }
        });
    }

    private void updateModeButtons() {
        styleModeButton(btnModeFast, currentMode == MODE_FAST);
        styleModeButton(btnModeDeep, currentMode == MODE_DEEP);
        styleModeButton(btnModeGaming, currentMode == MODE_GAMING);
    }

    private void styleModeButton(MaterialButton button, boolean selected) {
        if (selected) {
            button.setBackgroundColor(Color.parseColor("#00E5FF"));
            button.setTextColor(Color.parseColor("#0B0F19"));
        } else {
            button.setBackgroundColor(Color.parseColor("#1E293B"));
            button.setTextColor(Color.parseColor("#CBD5E1"));
        }
    }

    private boolean hasShizukuPermission() {
        try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                return false;
            }
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }

    private int safeGetShizukuUid() {
        try {
            return Shizuku.getUid();
        } catch (Exception e) {
            return -1;
        }
    }

    private void handleShizukuButtonClick() {
        if (!Shizuku.pingBinder()) {
            appendLog("[SHIZUKU] Không thấy Shizuku đang chạy. Đang mở app Shizuku...");
            Intent launchIntent = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (launchIntent != null) {
                startActivity(launchIntent);
                Toast.makeText(this, "Hãy bấm 'Khởi chạy' trong Shizuku rồi quay lại!", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Chưa cài Shizuku hoặc Shizuku chưa chạy!", Toast.LENGTH_LONG).show();
            }
            return;
        }

        if (Shizuku.isPreV11()) {
            Toast.makeText(this, "Vui lòng cập nhật Shizuku lên bản v11 trở lên.", Toast.LENGTH_LONG).show();
            return;
        }

        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            appendLog("[SHIZUKU] Đang gửi yêu cầu cấp quyền Shizuku...");
            Shizuku.requestPermission(SHIZUKU_PERMISSION_CODE);
        } else if (!isServiceBound) {
            appendLog("[SHIZUKU] Đang kết nối lại Shell Service...");
            bindShellService();
        } else {
            Toast.makeText(this, "Shizuku đã được cấp quyền và hoạt động!", Toast.LENGTH_SHORT).show();
        }
    }

    private void bindShellService() {
        try {
            Shizuku.bindUserService(userServiceArgs, userServiceConnection);
        } catch (Exception e) {
            appendLog("[SHIZUKU] Lỗi bind service: " + e.getMessage());
        }
    }

    private void setStatusDotColor(String hex) {
        ViewCompat.setBackgroundTintList(dotShizuku, ColorStateList.valueOf(Color.parseColor(hex)));
    }

    private void updateShizukuUI() {
        boolean alive = false;
        try {
            alive = Shizuku.pingBinder();
        } catch (Exception ignored) {
        }

        if (!alive) {
            setStatusDotColor("#FF4D6D");
            tvShizukuStatus.setText("Shizuku chưa chạy");
            tvShizukuSub.setText("Mở Shizuku và bật dịch vụ trước khi cấp quyền");
            btnShizuku.setText("Mở Shizuku");
            btnShizuku.setBackgroundColor(Color.parseColor("#FF4D6D"));
            btnShizuku.setTextColor(Color.WHITE);
        } else if (!hasShizukuPermission()) {
            setStatusDotColor("#FFB703");
            tvShizukuStatus.setText("Chưa cấp quyền Shizuku");
            tvShizukuSub.setText("Bấm nút bên cạnh để hiện popup cấp quyền thật");
            btnShizuku.setText("Cấp quyền");
            btnShizuku.setBackgroundColor(Color.parseColor("#FFB703"));
            btnShizuku.setTextColor(Color.parseColor("#0B0F19"));
        } else if (!isServiceBound) {
            setStatusDotColor("#00E5FF");
            tvShizukuStatus.setText("Đang kết nối Shizuku...");
            tvShizukuSub.setText("Đã có quyền, đang khởi tạo shell");
            btnShizuku.setText("Kết nối lại");
            btnShizuku.setBackgroundColor(Color.parseColor("#00E5FF"));
            btnShizuku.setTextColor(Color.parseColor("#0B0F19"));
        } else {
            int uid = safeGetShizukuUid();
            String modeLabel = (uid == 0) ? "ROOT (UID 0)" : "ADB SHELL (UID " + uid + ")";
            setStatusDotColor("#00E676");
            tvShizukuStatus.setText("Shizuku đã cấp quyền");
            tvShizukuSub.setText("Sẵn sàng dọn sâu - " + modeLabel);
            btnShizuku.setText("Đã bật");
            btnShizuku.setBackgroundColor(Color.parseColor("#1E293B"));
            btnShizuku.setTextColor(Color.parseColor("#00E676"));
        }
    }

    private void loadHardwareInfo() {
        String brand = Build.MANUFACTURER != null ? Build.MANUFACTURER.toUpperCase(Locale.ROOT) : "";
        String model = Build.MODEL != null ? Build.MODEL : "Android";
        String deviceName = model.toUpperCase(Locale.ROOT).startsWith(brand) ? model : (brand + " " + model);
        int cores = Runtime.getRuntime().availableProcessors();
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) ? Build.SUPPORTED_ABIS[0] : "arm64";

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        double exactGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
        int nominalGb = estimateNominalRamGb(exactGb);

        String info = String.format(Locale.US,
                "Máy: %s  •  Android %s\nCPU: %d nhân (%s)  •  RAM thật: %d GB (%.2f GB khả dụng phần cứng)",
                deviceName.trim(), Build.VERSION.RELEASE, cores, abi, nominalGb, exactGb);
        tvDeviceInfo.setText(info);
    }

    private int estimateNominalRamGb(double exactGb) {
        int[] tiers = {2, 3, 4, 6, 8, 12, 16, 18, 24};
        for (int tier : tiers) {
            if (exactGb <= tier + 0.35) {
                return tier;
            }
        }
        return (int) Math.ceil(exactGb);
    }

    private void updateRamMetrics() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);

        long totalBytes = mi.totalMem;
        long availBytes = mi.availMem;
        long usedBytes = Math.max(0, totalBytes - availBytes);

        float usedPercent = totalBytes > 0 ? (usedBytes * 100f / totalBytes) : 0f;
        double usedGb = usedBytes / (1024.0 * 1024.0 * 1024.0);
        double totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0);
        double availGb = availBytes / (1024.0 * 1024.0 * 1024.0);

        String sub = String.format(Locale.US, "%.2f / %.2f GB", usedGb, totalGb);
        ramGaugeView.setRamData(usedPercent, sub);

        tvRamDetail.setText(String.format(Locale.US,
                "Đang dùng: %.2f GB  |  Trống: %.2f GB", usedGb, availGb));

        long[] swapAndCache = readProcMemInfo();
        long cachedMb = swapAndCache[0] / 1024;
        long swapTotalMb = swapAndCache[1] / 1024;
        long swapUsedMb = Math.max(0, swapAndCache[1] - swapAndCache[2]) / 1024;

        tvZramDetail.setText(String.format(Locale.US,
                "Cache hệ thống: %d MB  |  ZRAM/Swap: %d / %d MB", cachedMb, swapUsedMb, swapTotalMb));
    }

    private long[] readProcMemInfo() {
        long cachedKb = 0;
        long swapTotalKb = 0;
        long swapFreeKb = 0;
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("Cached:")) {
                    cachedKb = parseMemValueKb(line);
                } else if (line.startsWith("SwapTotal:")) {
                    swapTotalKb = parseMemValueKb(line);
                } else if (line.startsWith("SwapFree:")) {
                    swapFreeKb = parseMemValueKb(line);
                }
            }
        } catch (Exception ignored) {
        }
        return new long[]{cachedKb, swapTotalKb, swapFreeKb};
    }

    private long parseMemValueKb(String line) {
        try {
            String digits = line.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? 0 : Long.parseLong(digits);
        } catch (Exception e) {
            return 0;
        }
    }

    private void loadInstalledAppsAsync() {
        executor.execute(() -> {
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> installed = pm.getInstalledApplications(PackageManager.GET_META_DATA);
            List<AppItem> result = new ArrayList<>();
            String selfPkg = getPackageName();

            for (ApplicationInfo info : installed) {
                if (info.packageName.equals(selfPkg)) continue;
                if (info.packageName.equals("moe.shizuku.privileged.api")) continue;

                boolean isSystem = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                boolean isUpdatedSystem = (info.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                if (isSystem && !isUpdatedSystem) continue;

                if (pm.getLaunchIntentForPackage(info.packageName) == null) continue;

                String label = pm.getApplicationLabel(info).toString();
                Drawable icon = pm.getApplicationIcon(info);
                boolean locked = whitelistedPackages.contains(info.packageName);
                result.add(new AppItem(label, info.packageName, icon, locked));
            }

            Collections.sort(result, (a, b) -> a.name.compareToIgnoreCase(b.name));

            mainHandler.post(() -> {
                appList.clear();
                appList.addAll(result);
                appAdapter.notifyDataSetChanged();
                tvAppListHeader.setText("Ứng dụng người dùng (" + appList.size() + ") - Khóa app quan trọng");
            });
        });
    }

    private void forceStopSingleApp(AppItem item) {
        if (item.whitelisted) {
            Toast.makeText(this, "App này đang được khóa bảo vệ!", Toast.LENGTH_SHORT).show();
            return;
        }
        executor.execute(() -> {
            if (isServiceBound && shellService != null) {
                try {
                    shellService.runCommand("am force-stop " + item.packageName);
                    mainHandler.post(() -> {
                        appendLog("[STOP] Đã buộc dừng (Shizuku): " + item.name);
                        Toast.makeText(this, "Đã dừng " + item.name, Toast.LENGTH_SHORT).show();
                        updateRamMetrics();
                    });
                    return;
                } catch (Exception e) {
                    mainHandler.post(() -> appendLog("[ERR] Lỗi dừng " + item.name + ": " + e.getMessage()));
                }
            }
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            am.killBackgroundProcesses(item.packageName);
            mainHandler.post(() -> {
                appendLog("[STOP-BASIC] Đã dọn nền cơ bản: " + item.name + " (Cấp Shizuku để dừng triệt để)");
                Toast.makeText(this, "Đã dọn nền " + item.name + " (chưa có Shizuku)", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void runRamClean() {
        isCleaning = true;
        btnCleanNow.setEnabled(false);
        btnCleanNow.setText("ĐANG DỌN RAM...");

        final int mode = currentMode;
        final List<AppItem> snapshotApps = new ArrayList<>(appList);

        executor.execute(() -> {
            long beforeAvailMb = getAvailableRamMb();
            String modeName = (mode == MODE_FAST) ? "DỌN NHANH" : (mode == MODE_DEEP ? "DỌN SÂU" : "GAMING 120 FPS");
            mainHandler.post(() -> appendLog("=== BẮT ĐẦU: " + modeName + " ==="));

            boolean usedShizuku = false;
            int stoppedCount = 0;

            if (isServiceBound && shellService != null) {
                usedShizuku = true;
                try {
                    mainHandler.post(() -> appendLog("$ am kill-all"));
                    shellService.runCommand("am kill-all");

                    String cacheCmd = (mode == MODE_FAST) ? "pm trim-caches 128G" : "pm trim-caches 999G";
                    mainHandler.post(() -> appendLog("$ " + cacheCmd));
                    shellService.runCommand(cacheCmd);

                    if (mode == MODE_DEEP || mode == MODE_GAMING) {
                        for (AppItem app : snapshotApps) {
                            if (app.whitelisted) continue;
                            if (isProtectedPackage(app.packageName)) continue;
                            shellService.runCommand("am force-stop " + app.packageName);
                            stoppedCount++;
                        }
                        int finalStopped = stoppedCount;
                        mainHandler.post(() -> appendLog("$ am force-stop -> Đã dừng triệt để " + finalStopped + " ứng dụng ngầm."));
                    }

                    if (mode == MODE_GAMING) {
                        mainHandler.post(() -> appendLog("$ cmd activity kill-all && sync"));
                        shellService.runCommand("cmd activity kill-all");
                        shellService.runCommand("sync");
                    }
                } catch (Exception e) {
                    mainHandler.post(() -> appendLog("[ERR] Lỗi Shizuku: " + e.getMessage()));
                }
            } else {
                mainHandler.post(() -> appendLog("[CẢNH BÁO] Chưa có quyền Shizuku -> Đang chạy chế độ dọn cơ bản Android."));
                ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                for (AppItem app : snapshotApps) {
                    if (app.whitelisted || isProtectedPackage(app.packageName)) continue;
                    am.killBackgroundProcesses(app.packageName);
                    stoppedCount++;
                }
                System.gc();
            }

            try {
                Thread.sleep(1100);
            } catch (InterruptedException ignored) {
            }

            long afterAvailMb = getAvailableRamMb();
            long freedMb = afterAvailMb - beforeAvailMb;

            final boolean finalShizuku = usedShizuku;
            final int finalCount = stoppedCount;

            mainHandler.post(() -> {
                updateRamMetrics();
                String resultText;
                if (freedMb > 0) {
                    resultText = "Xong! Giải phóng +" + freedMb + " MB RAM thật";
                } else {
                    resultText = "Xong! Hệ thống đã tối ưu (" + finalCount + " app đã xử lý)";
                }
                appendLog("[KẾT QUẢ] " + resultText + (finalShizuku ? " [SHIZUKU]" : " [CƠ BẢN]"));
                Toast.makeText(MainActivity.this, resultText, Toast.LENGTH_LONG).show();

                btnCleanNow.setEnabled(true);
                btnCleanNow.setText("DỌN RAM NGAY");
                isCleaning = false;
            });
        });
    }

    private boolean isProtectedPackage(String pkg) {
        return pkg.equals(getPackageName())
                || pkg.equals("moe.shizuku.privileged.api")
                || pkg.equals("com.termux")
                || pkg.contains("inputmethod")
                || pkg.contains("keyboard")
                || pkg.contains("launcher");
    }

    private long getAvailableRamMb() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem / (1024 * 1024);
    }

    private void appendLog(String msg) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        logBuffer.append("[").append(time).append("] ").append(msg).append("\n");
        if (logBuffer.length() > 4000) {
            logBuffer.delete(0, logBuffer.length() - 3500);
        }
        tvTerminal.setText(logBuffer.toString());
        scrollTerminal.post(() -> scrollTerminal.fullScroll(View.FOCUS_DOWN));
    }
}
