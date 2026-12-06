package com.duymanh.ramturbo;

import android.content.Context;
import android.os.Process;
import androidx.annotation.Keep;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public class ShellUserService extends IShellService.Stub {

    @Keep
    public ShellUserService() {
    }

    @Keep
    public ShellUserService(Context context) {
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public int getUid() {
        return Process.myUid();
    }

    @Override
    public String exec(String command) {
        StringBuilder output = new StringBuilder();
        try {
            ProcessBuilder pb = new ProcessBuilder("sh", "-c", command);
            pb.redirectErrorStream(true);
            java.lang.Process process = pb.start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                int maxChars = 180000;
                while ((line = reader.readLine()) != null) {
                    if (output.length() < maxChars) {
                        output.append(line).append("\n");
                    }
                }
            }
            process.waitFor();
        } catch (Throwable t) {
            output.append("ERR: ").append(t.getMessage());
        }
        return output.toString().trim();
    }
}
