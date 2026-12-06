package com.duymanh.ramturbo;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;

import rikka.shizuku.Shizuku;

public class ShellManager {

    public interface StatusListener {
        void onShellStatusChanged(boolean connected, int uid, String message);
    }

    private static volatile IShellService shellService;
    private static boolean binding = false;
    private static StatusListener listener;

    private static final Shizuku.UserServiceArgs USER_SERVICE_ARGS =
            new Shizuku.UserServiceArgs(new ComponentName(BuildConfig.APPLICATION_ID, ShellUserService.class.getName()))
                    .daemon(false)
                    .processNameSuffix("shell_service")
                    .debuggable(BuildConfig.DEBUG)
                    .version(BuildConfig.VERSION_CODE);

    private static final ServiceConnection CONNECTION = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            binding = false;
            if (binder != null && binder.pingBinder()) {
                shellService = IShellService.Stub.asInterface(binder);
                int uid = -1;
                try {
                    uid = shellService.getUid();
                } catch (Exception ignored) {
                }
                if (listener != null) {
                    listener.onShellStatusChanged(true, uid, "Đã kết nối Shell Service (UID " + uid + ")");
                }
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binding = false;
            shellService = null;
            if (listener != null) {
                listener.onShellStatusChanged(false, -1, "Shell Service đã ngắt kết nối");
            }
        }
    };

    public static void setStatusListener(StatusListener l) {
        listener = l;
    }

    public static boolean isShizukuAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasPermission() {
        try {
            return isShizukuAlive() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isConnected() {
        return shellService != null && shellService.asBinder().pingBinder();
    }

    public static void bindIfReady() {
        if (!hasPermission()) return;
        if (isConnected() || binding) return;
        try {
            binding = true;
            Shizuku.bindUserService(USER_SERVICE_ARGS, CONNECTION);
        } catch (Throwable t) {
            binding = false;
            if (listener != null) {
                listener.onShellStatusChanged(false, -1, "Lỗi bind Shizuku: " + t.getMessage());
            }
        }
    }

    public static void unbind() {
        try {
            if (isShizukuAlive()) {
                Shizuku.unbindUserService(USER_SERVICE_ARGS, CONNECTION, true);
            }
        } catch (Throwable ignored) {
        }
        shellService = null;
        binding = false;
    }

    public static String exec(String command) {
        if (!isConnected()) {
            return "";
        }
        try {
            String res = shellService.exec(command);
            return res == null ? "" : res;
        } catch (Throwable t) {
            return "ERR: " + t.getMessage();
        }
    }
}
