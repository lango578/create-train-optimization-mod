package com.createtrain.optimization.monitor;

import com.createtrain.optimization.config.ModConfig;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.management.OperatingSystemMXBean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Single low-priority background daemon thread collecting CPU, JVM Heap, GC,
 * system RAM, and (opt-in) Windows PDH GPU/VRAM metrics completely off the render thread.
 * All native PDH handles are opened, polled, and closed exclusively by {@code workerThread}
 * so shutdown hooks can never race with native {@code pdh.dll} calls.
 */
public final class AsyncHardwareMonitor {
    private static final Logger LOGGER = LoggerFactory.getLogger("CreateTrainOptimization-HW");
    private static final boolean IS_WINDOWS = System.getProperty("os.name", "").toLowerCase().contains("win");

    public record Snapshot(
            double systemCpuPercent,
            double processCpuPercent,
            long heapUsedMb,
            long heapCommittedMb,
            long heapMaxMb,
            long sysRamUsedMb,
            long sysRamTotalMb,
            long gcCount,
            long gcTimeMs,
            double gpuUtilPercent,
            long vramUsedMb,
            long vramTotalMb
    ) {
        public static final Snapshot EMPTY = new Snapshot(-1, -1, 0, 0, 0, 0, 0, 0, 0, -1, 0, 0);
    }

    public static volatile Snapshot latestSnapshot = Snapshot.EMPTY;
    private static volatile String activeGpuRenderer = "";
    private static volatile boolean running = false;
    private static volatile Thread workerThread;

    // Windows PDH handles (owned exclusively by workerThread)
    private static Pointer gpuUtilQuery = null;
    private static final List<Pointer> gpuUtilCounters = new ArrayList<>();
    private static boolean gpuUtilInitialized = false;
    private static boolean gpuUtilFailed = false;

    private static Pointer vramQuery = null;
    private static final List<Pointer> vramCounters = new ArrayList<>();
    private static boolean vramInitialized = false;
    private static boolean vramFailed = false;
    private static long detectedTotalVramBytes = 0L;

    private interface Pdh extends Library {
        Pdh INSTANCE = Native.load("pdh", Pdh.class);
        int PDH_FMT_DOUBLE = 0x00000200;
        int PDH_CSTATUS_VALID_DATA = 0x00000000;
        int PDH_CSTATUS_NEW_DATA = 0x00000001;

        int PdhOpenQueryW(Pointer szDataSource, long dwUserData, PointerByReference phQuery);
        int PdhAddEnglishCounterW(Pointer hQuery, WString szFullCounterPath, long dwUserData, PointerByReference phCounter);
        int PdhCollectQueryData(Pointer hQuery);
        int PdhGetFormattedCounterValue(Pointer hCounter, int dwFormat, IntByReference lpdwType, PDH_FMT_COUNTERVALUE pValue);
        int PdhCloseQuery(Pointer hQuery);
        int PdhExpandWildCardPathW(Pointer szDataSource, WString szWildCardPath, char[] mszExpandedPathList, IntByReference pcchPathListLength, int dwFlags);
    }

    public static final class PDH_FMT_COUNTERVALUE extends Structure {
        public int CStatus;
        public double doubleValue;

        @Override
        protected List<String> getFieldOrder() {
            return Arrays.asList("CStatus", "doubleValue");
        }
    }

    private AsyncHardwareMonitor() {}

    public static void setActiveGpuRenderer(String renderer) {
        if (renderer != null && !renderer.isBlank()) {
            activeGpuRenderer = renderer;
        }
    }

    public static String getActiveGpuRenderer() {
        return activeGpuRenderer.isBlank() ? "未知" : activeGpuRenderer;
    }

    public static synchronized void start() {
        if (running) return;
        running = true;
        Thread t = new Thread(AsyncHardwareMonitor::runLoop, "CreateTrain-HW-Monitor");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        workerThread = t;
        t.start();
        Runtime.getRuntime().addShutdownHook(new Thread(AsyncHardwareMonitor::shutdown, "CreateTrain-HW-Shutdown"));
    }

    /** Signals workerThread to stop and self-close PDH handles cleanly (never closes PDH cross-thread). */
    public static void shutdown() {
        running = false;
        Thread t = workerThread;
        if (t != null) {
            t.interrupt();
        }
    }

    private static void runLoop() {
        OperatingSystemMXBean osBean = null;
        try {
            var bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof OperatingSystemMXBean sunBean) {
                osBean = sunBean;
            }
        } catch (Throwable ignored) {
        }

        try {
            while (running) {
                try {
                    boolean active = ModConfig.enableHud || System.getProperty("createtrain.bench.out") != null;
                    if (!active) {
                        Thread.sleep(2000L);
                        continue;
                    }

                    double sysCpu = -1.0;
                    double procCpu = -1.0;
                    long sysTotalMb = 0L;
                    long sysUsedMb = 0L;

                    if (osBean != null) {
                        try {
                            double load = osBean.getCpuLoad();
                            if (load >= 0.0) sysCpu = Math.min(100.0, load * 100.0);
                        } catch (Throwable ignored) {}
                        try {
                            double pLoad = osBean.getProcessCpuLoad();
                            if (pLoad >= 0.0) procCpu = Math.min(100.0, pLoad * 100.0);
                        } catch (Throwable ignored) {}
                        try {
                            long total = osBean.getTotalMemorySize();
                            long free = osBean.getFreeMemorySize();
                            if (total > 0) {
                                sysTotalMb = total / 1048576L;
                                sysUsedMb = (total - free) / 1048576L;
                            }
                        } catch (Throwable ignored) {}
                    }

                    Runtime rt = Runtime.getRuntime();
                    long heapCommitted = rt.totalMemory();
                    long heapUsed = heapCommitted - rt.freeMemory();
                    long heapMax = rt.maxMemory();

                    long gcCount = 0L;
                    long gcTimeMs = 0L;
                    try {
                        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
                            String name = gc.getName();
                            if (name != null && name.toLowerCase().contains("cycles")) {
                                continue;
                            }
                            long c = gc.getCollectionCount();
                            long t = gc.getCollectionTime();
                            if (c > 0) gcCount += c;
                            if (t > 0) gcTimeMs += t;
                        }
                    } catch (Throwable ignored) {}

                    double gpuUtil = -1.0;
                    long vramUsedMb = 0L;
                    long vramTotalMb = 0L;

                    if (IS_WINDOWS && ModConfig.enableHud && ModConfig.showGpu && running) {
                        gpuUtil = sampleGpuUtil();
                        vramUsedMb = sampleVramUsedBytes() / 1048576L;
                        vramTotalMb = detectedTotalVramBytes / 1048576L;
                    }

                    latestSnapshot = new Snapshot(
                            sysCpu,
                            procCpu,
                            heapUsed / 1048576L,
                            heapCommitted / 1048576L,
                            heapMax / 1048576L,
                            sysUsedMb,
                            sysTotalMb,
                            gcCount,
                            gcTimeMs,
                            gpuUtil,
                            vramUsedMb,
                            vramTotalMb
                    );

                    Thread.sleep(1000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Throwable t) {
                    LOGGER.debug("Hardware monitor tick error", t);
                    try {
                        Thread.sleep(2000L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        } finally {
            closePdhQueries();
        }
    }

    private static void closeGpuUtilQuery() {
        try {
            if (gpuUtilQuery != null) {
                Pdh.INSTANCE.PdhCloseQuery(gpuUtilQuery);
                gpuUtilQuery = null;
            }
        } catch (Throwable ignored) {}
        gpuUtilCounters.clear();
        gpuUtilInitialized = false;
    }

    private static void closeVramQuery() {
        try {
            if (vramQuery != null) {
                Pdh.INSTANCE.PdhCloseQuery(vramQuery);
                vramQuery = null;
            }
        } catch (Throwable ignored) {}
        vramCounters.clear();
        vramInitialized = false;
    }

    private static void closePdhQueries() {
        closeGpuUtilQuery();
        closeVramQuery();
    }

    private static double sampleGpuUtil() {
        if (gpuUtilFailed) return -1.0;
        if (!gpuUtilInitialized) {
            initGpuUtilPdh();
            if (gpuUtilFailed || !gpuUtilInitialized) return -1.0;
        }
        try {
            if (Pdh.INSTANCE.PdhCollectQueryData(gpuUtilQuery) != 0) {
                return latestSnapshot.gpuUtilPercent();
            }
            double max = 0.0;
            IntByReference type = new IntByReference();
            PDH_FMT_COUNTERVALUE val = new PDH_FMT_COUNTERVALUE();
            for (Pointer counter : gpuUtilCounters) {
                int r = Pdh.INSTANCE.PdhGetFormattedCounterValue(counter, Pdh.PDH_FMT_DOUBLE, type, val);
                if (r == 0 && (val.CStatus == Pdh.PDH_CSTATUS_VALID_DATA || val.CStatus == Pdh.PDH_CSTATUS_NEW_DATA)) {
                    if (val.doubleValue > max) max = val.doubleValue;
                }
            }
            return Math.min(100.0, Math.max(0.0, max));
        } catch (Throwable t) {
            gpuUtilFailed = true;
            closeGpuUtilQuery();
            return -1.0;
        }
    }

    private static void initGpuUtilPdh() {
        try {
            PointerByReference queryRef = new PointerByReference();
            if (Pdh.INSTANCE.PdhOpenQueryW(null, 0, queryRef) != 0) {
                gpuUtilFailed = true;
                return;
            }
            gpuUtilQuery = queryRef.getValue();

            String[] paths = expandWildcard("\\GPU Engine(*)\\Utilization Percentage");
            for (String p : paths) {
                if (p.isBlank() || !p.toLowerCase().contains("engtype_3d")) continue;
                PointerByReference counterRef = new PointerByReference();
                if (Pdh.INSTANCE.PdhAddEnglishCounterW(gpuUtilQuery, new WString(p), 0, counterRef) == 0) {
                    gpuUtilCounters.add(counterRef.getValue());
                }
            }
            if (gpuUtilCounters.isEmpty()) {
                gpuUtilFailed = true;
                closeGpuUtilQuery();
                return;
            }
            Pdh.INSTANCE.PdhCollectQueryData(gpuUtilQuery);
            gpuUtilInitialized = true;
        } catch (Throwable t) {
            gpuUtilFailed = true;
            closeGpuUtilQuery();
            LOGGER.debug("Windows PDH GPU utilization init unavailable: {}", t.getMessage());
        }
    }

    private static long sampleVramUsedBytes() {
        if (vramFailed) return 0L;
        if (!vramInitialized) {
            initVramPdh();
            if (vramFailed || !vramInitialized) return 0L;
        }
        try {
            if (Pdh.INSTANCE.PdhCollectQueryData(vramQuery) != 0) {
                return latestSnapshot.vramUsedMb() * 1048576L;
            }
            long maxBytes = 0L;
            IntByReference type = new IntByReference();
            PDH_FMT_COUNTERVALUE val = new PDH_FMT_COUNTERVALUE();
            for (Pointer counter : vramCounters) {
                int r = Pdh.INSTANCE.PdhGetFormattedCounterValue(counter, Pdh.PDH_FMT_DOUBLE, type, val);
                if (r == 0 && (val.CStatus == Pdh.PDH_CSTATUS_VALID_DATA || val.CStatus == Pdh.PDH_CSTATUS_NEW_DATA)) {
                    long bytes = (long) val.doubleValue;
                    if (bytes > maxBytes) maxBytes = bytes;
                }
            }
            return maxBytes;
        } catch (Throwable t) {
            vramFailed = true;
            closeVramQuery();
            return 0L;
        }
    }

    private static void initVramPdh() {
        try {
            detectedTotalVramBytes = detectMatchedAdapterVramBytes(activeGpuRenderer);
            PointerByReference queryRef = new PointerByReference();
            if (Pdh.INSTANCE.PdhOpenQueryW(null, 0, queryRef) != 0) {
                vramFailed = true;
                return;
            }
            vramQuery = queryRef.getValue();

            String[] paths = expandWildcard("\\GPU Adapter Memory(*)\\Dedicated Usage");
            for (String p : paths) {
                if (p.isBlank()) continue;
                PointerByReference counterRef = new PointerByReference();
                if (Pdh.INSTANCE.PdhAddEnglishCounterW(vramQuery, new WString(p), 0, counterRef) == 0) {
                    vramCounters.add(counterRef.getValue());
                }
            }
            if (vramCounters.isEmpty()) {
                vramFailed = true;
                closeVramQuery();
                return;
            }
            Pdh.INSTANCE.PdhCollectQueryData(vramQuery);
            vramInitialized = true;
        } catch (Throwable t) {
            vramFailed = true;
            closeVramQuery();
            LOGGER.debug("Windows PDH VRAM init unavailable: {}", t.getMessage());
        }
    }

    private static String[] expandWildcard(String wildcard) {
        IntByReference size = new IntByReference(0);
        Pdh.INSTANCE.PdhExpandWildCardPathW(null, new WString(wildcard), null, size, 0);
        if (size.getValue() <= 0) return new String[0];
        char[] buf = new char[size.getValue()];
        if (Pdh.INSTANCE.PdhExpandWildCardPathW(null, new WString(wildcard), buf, size, 0) != 0) {
            return new String[0];
        }
        return new String(buf).split("\0");
    }

    /**
     * Scans Windows display adapter class keys 0000..0007 and matches the active OpenGL
     * renderer name (fixing dual-GPU laptops where 0000 is the integrated GPU).
     */
    private static long detectMatchedAdapterVramBytes(String glRenderer) {
        String base = "SYSTEM\\CurrentControlSet\\Control\\Class\\{4d36e968-e325-11ce-bfc1-08002be10318}\\";
        String needle = glRenderer == null ? "" : glRenderer.toLowerCase();
        long fallbackMax = 0L;
        for (int i = 0; i < 8; i++) {
            String keyPath = base + String.format("%04d", i);
            try {
                if (!Advapi32Util.registryKeyExists(WinReg.HKEY_LOCAL_MACHINE, keyPath)) continue;
                long vram = readRegistryVramValue(keyPath);
                if (vram <= 0) continue;
                if (vram > fallbackMax) fallbackMax = vram;

                String desc = "";
                if (Advapi32Util.registryValueExists(WinReg.HKEY_LOCAL_MACHINE, keyPath, "DriverDesc")) {
                    desc = String.valueOf(Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE, keyPath, "DriverDesc")).toLowerCase();
                }
                if (!needle.isEmpty() && !desc.isEmpty()) {
                    if (needle.contains(desc) || desc.contains(needle) || tokensMatch(needle, desc)) {
                        return vram;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return fallbackMax;
    }

    private static boolean tokensMatch(String a, String b) {
        int hits = 0;
        for (String tok : b.split("[\\s/(),-]+")) {
            if (tok.length() >= 3 && a.contains(tok)) {
                hits++;
                if (hits >= 2) return true;
            }
        }
        return false;
    }

    private static long readRegistryVramValue(String keyPath) {
        try {
            if (Advapi32Util.registryValueExists(WinReg.HKEY_LOCAL_MACHINE, keyPath, "HardwareInformation.qwMemorySize")) {
                Object val = Advapi32Util.registryGetValue(WinReg.HKEY_LOCAL_MACHINE, keyPath, "HardwareInformation.qwMemorySize");
                if (val instanceof Long l && l > 0) return l;
                if (val instanceof Integer iv) return Integer.toUnsignedLong(iv);
                if (val instanceof byte[] bytes && bytes.length >= 8) {
                    return ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();
                }
            }
        } catch (Throwable ignored) {
        }
        return 0L;
    }
}
