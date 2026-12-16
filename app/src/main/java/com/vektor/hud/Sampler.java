package com.vektor.hud;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads CPU, GPU, RAM and temperature on a worker thread and publishes on the main thread. */
public final class Sampler {
    public interface Listener { void onSample(); }

    public static final int N = 90;
    private static Sampler instance;

    public static synchronized Sampler get(Context c) {
        if (instance == null) instance = new Sampler(c.getApplicationContext());
        return instance;
    }

    private final Context ctx;
    private final ActivityManager am;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Handler bg;
    private final List<Listener> listeners = new ArrayList<>();
    private boolean running;
    private volatile int rate = 1000;

    // published state (main thread)
    public final float[] hCpu = new float[N], hGpu = new float[N], hRam = new float[N];
    public int count;
    public float cpu, gpu = -1, ram, temp = -1;
    public long ramUsed, ramTotal;
    public int cpuMhz, gpuMhz = -1;
    public final int cores;
    public final int cpuMaxMhz;
    public boolean cpuEstimated, gpuEstimated;
    public final String gpuSource;

    // worker state
    private long pIdle = -1, pTotal;
    private boolean statOk = true;
    private final long[] maxF;
    private String gpuLoadPath, gpuFreqPath;
    private long gpuMaxHz;
    private float cpuSmooth = -1;

    private Sampler(Context c) {
        ctx = c;
        am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        HandlerThread t = new HandlerThread("vektor-sampler");
        t.start();
        bg = new Handler(t.getLooper());
        cores = countCores();
        maxF = new long[cores];
        long top = 0;
        for (int i = 0; i < cores; i++) {
            maxF[i] = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            top = Math.max(top, maxF[i]);
        }
        cpuMaxMhz = (int) (top / 1000);
        gpuSource = probeGpu();
    }

    public void setRate(int ms) { rate = ms; }

    public void add(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
        if (!running) {
            running = true;
            bg.removeCallbacks(tick);
            bg.post(tick);
        }
    }

    public void remove(Listener l) {
        listeners.remove(l);
        if (listeners.isEmpty()) {
            running = false;
            bg.removeCallbacks(tick);
        }
    }

    public boolean hasGpu() { return gpuLoadPath != null || (gpuFreqPath != null && gpuMaxHz > 0); }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            sample();
            if (running) bg.postDelayed(this, rate);
        }
    };

    private void sample() {
        int[] mhz = new int[1];
        float c = readCpu(mhz);
        int gm = readGpuMhz();
        float g = readGpuLoad(gm);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        long used = mi.totalMem - mi.availMem;
        float r = mi.totalMem > 0 ? used * 100f / mi.totalMem : 0;
        float t = -1;
        try {
            Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                int raw = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                if (raw != Integer.MIN_VALUE) t = raw / 10f;
            }
        } catch (Exception ignored) { }
        final float ft = t;
        final long total = mi.totalMem;
        main.post(() -> {
            cpu = c; gpu = g; ram = r; temp = ft; ramUsed = used; ramTotal = total;
            cpuMhz = mhz[0]; gpuMhz = gm;
            push(hCpu, c); push(hGpu, Math.max(0, g)); push(hRam, r);
            if (count < N) count++;
            for (Listener l : new ArrayList<>(listeners)) l.onSample();
        });
    }

    private static void push(float[] a, float v) {
        System.arraycopy(a, 1, a, 0, a.length - 1);
        a[a.length - 1] = v;
    }

    // ---------- CPU ----------
    private float readCpu(int[] mhzOut) {
        long cur = 0, max = 0, top = 0;
        for (int i = 0; i < cores; i++) {
            long f = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (f > 0) { cur += f; top = Math.max(top, f); }
            max += maxF[i];
        }
        mhzOut[0] = (int) (top / 1000);
        float freqLoad = max > 0 ? Math.min(100f, cur * 100f / max) : 0;

        if (statOk) {
            String l = readLine("/proc/stat");
            if (l != null && l.startsWith("cpu")) {
                try {
                    String[] t = l.trim().split("\\s+");
                    long tot = 0;
                    for (int i = 1; i < t.length && i <= 8; i++) tot += Long.parseLong(t[i]);
                    long idle = Long.parseLong(t[4]) + Long.parseLong(t[5]);
                    boolean first = pIdle < 0;
                    float v = 0;
                    if (!first && tot > pTotal) v = 100f * (1f - (idle - pIdle) / (float) (tot - pTotal));
                    pIdle = idle; pTotal = tot;
                    cpuEstimated = false;
                    return first ? freqLoad : clamp(v);
                } catch (Exception e) { statOk = false; }
            } else statOk = false;
        }
        cpuEstimated = true;
        cpuSmooth = cpuSmooth < 0 ? freqLoad : cpuSmooth * 0.45f + freqLoad * 0.55f;
        return clamp(cpuSmooth);
    }

    private static int countCores() {
        File[] f = new File("/sys/devices/system/cpu/").listFiles((d, n) -> n.matches("cpu\\d+"));
        int n = f == null ? 0 : f.length;
        return Math.max(n, Runtime.getRuntime().availableProcessors());
    }

    // ---------- GPU ----------
    private String probeGpu() {
        List<String> load = new ArrayList<>(java.util.Arrays.asList(
                "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
                "/sys/class/kgsl/kgsl-3d0/gpubusy",
                "/sys/kernel/gpu/gpu_busy",
                "/sys/kernel/ged/hal/gpu_utilization",
                "/sys/module/ged/parameters/gpu_loading",
                "/sys/class/misc/mali0/device/utilization",
                "/proc/mali/utilization",
                "/sys/devices/platform/gpu/utilization"));
        List<String> freq = new ArrayList<>(java.util.Arrays.asList(
                "/sys/class/kgsl/kgsl-3d0/gpuclk",
                "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
                "/sys/kernel/gpu/gpu_clock",
                "/sys/kernel/ged/hal/current_freqency",
                "/sys/class/misc/mali0/device/clock"));
        File[] plat = new File("/sys/devices/platform/").listFiles();
        if (plat != null) for (File d : plat) {
            String n = d.getName().toLowerCase();
            if (n.contains("mali") || n.contains("gpu")) {
                load.add(d.getPath() + "/utilization");
                freq.add(d.getPath() + "/clock");
            }
        }
        File[] dev = new File("/sys/class/devfreq/").listFiles();
        if (dev != null) for (File d : dev) {
            String n = d.getName().toLowerCase();
            if (n.contains("gpu") || n.contains("mali") || n.contains("kgsl") || n.contains("g3d")) {
                freq.add(d.getPath() + "/cur_freq");
            }
        }
        for (String p : load) if (parseGpu(p, readLine(p)) >= 0) { gpuLoadPath = p; break; }
        for (String p : freq) if (toMhz(readFirst(p)) > 0) { gpuFreqPath = p; break; }
        if (gpuFreqPath != null) {
            String dir = new File(gpuFreqPath).getParent();
            for (String m : new String[]{"/max_gpuclk", "/max_freq", "/devfreq/max_freq"}) {
                long v = readFirst(dir + m);
                if (v > 0) { gpuMaxHz = v; break; }
            }
        }
        String vendor = "";
        String key = (gpuLoadPath != null ? gpuLoadPath : gpuFreqPath != null ? gpuFreqPath : "").toLowerCase();
        if (key.contains("kgsl")) vendor = "Adreno";
        else if (key.contains("ged")) vendor = "MediaTek GED";
        else if (key.contains("mali")) vendor = "Mali";
        else if (key.contains("kernel/gpu")) vendor = "Exynos";
        else if (!key.isEmpty()) vendor = "Generic";
        if (gpuLoadPath != null) return vendor + " · live counters";
        if (gpuFreqPath != null && gpuMaxHz > 0) { gpuEstimated = true; return vendor + " · clock model"; }
        return "Locked by vendor";
    }

    private float readGpuLoad(int mhz) {
        if (gpuLoadPath != null) return parseGpu(gpuLoadPath, readLine(gpuLoadPath));
        if (mhz > 0 && gpuMaxHz > 0) return clamp(mhz * 100f / toMhz(gpuMaxHz));
        return -1;
    }

    private int readGpuMhz() { return gpuFreqPath == null ? -1 : toMhz(readFirst(gpuFreqPath)); }

    private static final Pattern NUM = Pattern.compile("\\d+");

    private static float parseGpu(String path, String s) {
        if (s == null) return -1;
        Matcher m = NUM.matcher(s);
        long[] n = new long[2];
        int k = 0;
        while (k < 2 && m.find()) n[k++] = Long.parseLong(m.group());
        if (k == 0) return -1;
        if (path.endsWith("gpubusy")) return k == 2 && n[1] > 0 ? clamp(n[0] * 100f / n[1]) : 0;
        return n[0] > 100 ? -1 : clamp(n[0]);
    }

    private static int toMhz(long v) {
        if (v <= 0) return -1;
        if (v > 10_000_000L) return (int) (v / 1_000_000L);
        if (v > 10_000L) return (int) (v / 1000L);
        return (int) v;
    }

    // ---------- io ----------
    private static String readLine(String p) {
        try (BufferedReader r = new BufferedReader(new FileReader(p), 256)) {
            return r.readLine();
        } catch (Exception e) {
            return null;
        }
    }

    private static long readLong(String p) {
        String s = readLine(p);
        if (s == null) return 0;
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }

    private static long readFirst(String p) {
        String s = readLine(p);
        if (s == null) return 0;
        Matcher m = NUM.matcher(s);
        return m.find() ? Long.parseLong(m.group()) : 0;
    }

    private static float clamp(float v) { return Math.max(0, Math.min(100, v)); }
}
