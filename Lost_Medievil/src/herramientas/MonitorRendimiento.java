package herramientas; // [DEV-ADMIN]

import java.awt.*;
import java.awt.event.KeyEvent;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

public class MonitorRendimiento { // [DEV-ADMIN]

    private static volatile boolean activo = false;

    // Medición de FPS y tiempos de fotograma
    private static long ultimoTickFpsNs = System.nanoTime();
    private static int framesAcumulados = 0;
    private static int fpsActuales = 0;
    private static int fpsMinimos = 0;
    private static int fpsObjetivo = 60;
    private static double frameTimeMs = 0.0;

    private static final int MAX_MUESTRAS_FPS = 60;
    private static final int[] historialFps = new int[MAX_MUESTRAS_FPS];
    private static int indiceHistorial = 0;

    // Medición de CPU
    private static double cpuJuegoPorcentaje = 0.0;
    private static double cpuSistemaPorcentaje = 0.0;
    private static int nucleosDisponibles = Runtime.getRuntime().availableProcessors();
    private static int hilosActivos = 0;
    private static boolean tercerHiloPlusUltraActivo = false;

    // Medición de RAM y GC
    private static long ramUsadaMB = 0;
    private static long ramAsignadaMB = 0;
    private static long ramMaximaMB = 0;
    private static long totalRecoleccionesGC = 0;

    // Medición de GPU / Renderizado 3D
    private static long inicioRenderNs = 0;
    private static double renderMsSuavizado = 0.0;
    private static double gpuRenderCargaPorcentaje = 0.0;
    private static int poligonosEnEscena = 0;
    private static int particulasEnEscena = 0;
    private static String calidadActiva = "Normal";
    private static String infoPipelineGpu = detectarPipelineGrafico();

    private static long ultimoMuestreoHardwareNs = 0;

    private static final OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
    private static Method metodoProcessCpuLoad;
    private static Method metodoSystemCpuLoad;

    static {
        try {
            Class<?> sunOsClass = Class.forName("com.sun.management.OperatingSystemMXBean");
            if (sunOsClass.isInstance(osBean)) {
                metodoProcessCpuLoad = sunOsClass.getMethod("getProcessCpuLoad");
                try {
                    metodoSystemCpuLoad = sunOsClass.getMethod("getCpuLoad");
                } catch (NoSuchMethodException e) {
                    metodoSystemCpuLoad = sunOsClass.getMethod("getSystemCpuLoad");
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void alternar() {
        activo = !activo;
        if (activo) {
            ultimoTickFpsNs = System.nanoTime();
            framesAcumulados = 0;
            actualizarMetricasHardware();
        }
    }

    public static boolean isActivo() {
        return activo;
    }

    public static boolean esAtajoActivacion(KeyEvent e) {
        boolean altIzquierdo = e.isAltDown() && !e.isAltGraphDown();
        if (!altIzquierdo) return false;
        return esTeclaEnye(e);
    }

    public static boolean esTeclaEnye(KeyEvent e) {
        char c = Character.toLowerCase(e.getKeyChar());
        if (c == 'ñ') return true;

        int ext = e.getExtendedKeyCode();
        int code = e.getKeyCode();
        return ext == KeyEvent.getExtendedKeyCodeForChar('ñ')
            || ext == KeyEvent.getExtendedKeyCodeForChar('Ñ')
            || code == 0x00D1
            || code == 0x00F1;
    }

    public static void inicioRender() {
        if (!activo) return;
        inicioRenderNs = System.nanoTime();
    }

    public static void finRender(int poligonos, int particulas, String calidad, boolean tercerHiloActivo) {
        finRender(poligonos, particulas, calidad, tercerHiloActivo, fpsObjetivo);
    }

    public static void finRender(int poligonos, int particulas, String calidad, boolean tercerHiloActivo, int objetivoFps) {
        if (!activo) return;

        fpsObjetivo = (objetivoFps == 90) ? 90 : 60;
        double presupuestoFrameMs = 1000.0 / fpsObjetivo;

        long ahora = System.nanoTime();
        if (inicioRenderNs > 0) {
            double msActual = (ahora - inicioRenderNs) / 1_000_000.0;
            renderMsSuavizado = (renderMsSuavizado == 0.0) ? msActual : (renderMsSuavizado * 0.8 + msActual * 0.2);
            gpuRenderCargaPorcentaje = Math.min(100.0, (renderMsSuavizado / presupuestoFrameMs) * 100.0);
        }

        poligonosEnEscena = poligonos;
        particulasEnEscena = particulas;
        calidadActiva = (calidad != null) ? calidad : "Normal";
        tercerHiloPlusUltraActivo = tercerHiloActivo;

        framesAcumulados++;
        long transcurridoNs = ahora - ultimoTickFpsNs;
        if (transcurridoNs >= 250_000_000L) {
            double segundos = transcurridoNs / 1_000_000_000.0;
            fpsActuales = (int) Math.round(framesAcumulados / segundos);
            frameTimeMs = (framesAcumulados > 0) ? (segundos * 1000.0) / framesAcumulados : 0.0;

            historialFps[indiceHistorial] = fpsActuales;
            indiceHistorial = (indiceHistorial + 1) % MAX_MUESTRAS_FPS;

            int min = Integer.MAX_VALUE;
            for (int f : historialFps) {
                if (f > 0 && f < min) min = f;
            }
            fpsMinimos = (min == Integer.MAX_VALUE) ? fpsActuales : min;

            framesAcumulados = 0;
            ultimoTickFpsNs = ahora;
        }

        if (ahora - ultimoMuestreoHardwareNs >= 500_000_000L) {
            actualizarMetricasHardware();
            ultimoMuestreoHardwareNs = ahora;
        }
    }

    private static void actualizarMetricasHardware() {
        Runtime rt = Runtime.getRuntime();
        long total = rt.totalMemory();
        long libre = rt.freeMemory();
        long max = rt.maxMemory();
        ramUsadaMB = (total - libre) / (1024L * 1024L);
        ramAsignadaMB = total / (1024L * 1024L);
        ramMaximaMB = max / (1024L * 1024L);

        long gcs = 0;
        List<GarbageCollectorMXBean> gcBeans = ManagementFactory.getGarbageCollectorMXBeans();
        for (GarbageCollectorMXBean gc : gcBeans) {
            long c = gc.getCollectionCount();
            if (c > 0) gcs += c;
        }
        totalRecoleccionesGC = gcs;

        nucleosDisponibles = rt.availableProcessors();
        hilosActivos = Thread.activeCount();

        try {
            if (metodoProcessCpuLoad != null) {
                double pLoad = (double) metodoProcessCpuLoad.invoke(osBean);
                if (pLoad >= 0) cpuJuegoPorcentaje = Math.min(100.0, pLoad * 100.0);
            }
            if (metodoSystemCpuLoad != null) {
                double sLoad = (double) metodoSystemCpuLoad.invoke(osBean);
                if (sLoad >= 0) cpuSistemaPorcentaje = Math.min(100.0, sLoad * 100.0);
            } else {
                double loadAvg = osBean.getSystemLoadAverage();
                if (loadAvg >= 0) {
                    cpuSistemaPorcentaje = Math.min(100.0, (loadAvg / Math.max(1, nucleosDisponibles)) * 100.0);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static String detectarPipelineGrafico() {
        try {
            GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
            long vramBytes = gd.getAvailableAcceleratedMemory();
            String pipeline = "Java2D HW";
            if ("true".equalsIgnoreCase(System.getProperty("sun.java2d.d3d"))) {
                pipeline = "Direct3D";
            } else if ("true".equalsIgnoreCase(System.getProperty("sun.java2d.opengl"))) {
                pipeline = "OpenGL";
            } else if ("true".equalsIgnoreCase(System.getProperty("sun.java2d.metal"))) {
                pipeline = "Metal";
            }
            if (vramBytes > 0) {
                return pipeline + " (" + (vramBytes / (1024L * 1024L)) + " MB VRAM)";
            }
            return pipeline;
        } catch (Exception e) {
            return "Software 2D";
        }
    }

    public static void dibujarHUD(Graphics2D g2, int anchoPantalla, int altoPantalla) {
        if (!activo) return;

        int x = 20;
        int y = 226;
        int w = 282;
        int h = 258;

        g2.setColor(new Color(12, 14, 20, 222));
        g2.fillRoundRect(x, y, w, h, 12, 12);

        g2.setStroke(new BasicStroke(1.5f));
        g2.setColor(new Color(90, 210, 245, 190));
        g2.drawRoundRect(x, y, w, h, 12, 12);

        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        g2.setColor(new Color(110, 225, 255));
        g2.drawString("MONITOR DE RENDIMIENTO", x + 12, y + 20);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g2.setColor(new Color(165, 175, 190));
        g2.drawString("[Alt + Ñ]", x + w - 58, y + 20);

        g2.setColor(new Color(65, 80, 100, 150));
        g2.drawLine(x + 10, y + 27, x + w - 10, y + 27);

        // --- BLOQUE 1: FPS + GRÁFICA EN VIVO ---
        int umbralAlto = (int) (fpsObjetivo * 0.83);
        int umbralMedio = (int) (fpsObjetivo * 0.50);
        Color colorFps = fpsActuales >= umbralAlto ? new Color(95, 235, 130)
                       : fpsActuales >= umbralMedio ? new Color(245, 205, 75)
                       : new Color(245, 80, 75);

        g2.setFont(new Font("Monospaced", Font.BOLD, 13));
        g2.setColor(colorFps);
        g2.drawString(String.format(Locale.US, "FPS: %d/%d (%.1fms)", fpsActuales, fpsObjetivo, frameTimeMs), x + 12, y + 46);

        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g2.setColor(new Color(185, 195, 210));
        g2.drawString("Mín: " + fpsMinimos, x + 204, y + 46);

        int gx = x + 12;
        int gy = y + 53;
        int gw = w - 24;
        int gh = 30;
        g2.setColor(new Color(22, 26, 36));
        g2.fillRect(gx, gy, gw, gh);
        g2.setColor(new Color(55, 65, 82));
        g2.drawRect(gx, gy, gw, gh);

        double escalaGrafica = fpsObjetivo * 1.12;
        for (int i = 0; i < MAX_MUESTRAS_FPS; i++) {
            int idx = (indiceHistorial + i) % MAX_MUESTRAS_FPS;
            int val = historialFps[idx];
            if (val <= 0) continue;
            int barraH = Math.min(gh - 2, (int) ((val / escalaGrafica) * (gh - 2)));
            int bx = gx + 2 + (i * (gw - 4)) / MAX_MUESTRAS_FPS;
            g2.setColor(val >= umbralAlto ? new Color(80, 220, 120)
                      : val >= umbralMedio ? new Color(240, 195, 65)
                      : new Color(235, 70, 65));
            g2.fillRect(bx, gy + gh - 1 - barraH, 3, barraH);
        }

        // --- BLOQUE 2: CPU ---
        int yCpu = y + 101;
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(new Color(230, 235, 245));
        g2.drawString(String.format(Locale.US, "CPU Juego: %4.1f%% | Sist: %4.1f%%", cpuJuegoPorcentaje, cpuSistemaPorcentaje), x + 12, yCpu);
        dibujarBarraProgreso(g2, x + 12, yCpu + 5, w - 24, 7, cpuJuegoPorcentaje / 100.0, new Color(95, 195, 255));

        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g2.setColor(new Color(175, 185, 200));
        String txtHilos = "Núcleos: " + nucleosDisponibles + " | Hilos: " + hilosActivos
                + (tercerHiloPlusUltraActivo ? " [3er CPU ON]" : "");
        g2.drawString(txtHilos, x + 12, yCpu + 24);

        // --- BLOQUE 3: RAM ---
        int yRam = y + 143;
        double ratioRam = (ramAsignadaMB > 0) ? (double) ramUsadaMB / ramAsignadaMB : 0.0;
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(new Color(230, 235, 245));
        g2.drawString(String.format(Locale.US, "RAM: %d / %d MB (Máx %d)", ramUsadaMB, ramAsignadaMB, ramMaximaMB), x + 12, yRam);
        dibujarBarraProgreso(g2, x + 12, yRam + 5, w - 24, 7, ratioRam, new Color(175, 130, 255));

        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g2.setColor(new Color(175, 185, 200));
        g2.drawString(String.format(Locale.US, "Uso Heap: %.0f%% | Ciclos GC: %d", ratioRam * 100.0, totalRecoleccionesGC), x + 12, yRam + 24);

        // --- BLOQUE 4: GPU / RENDERIZADO ---
        int yGpu = y + 185;
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(new Color(230, 235, 245));
        g2.drawString(String.format(Locale.US, "GPU/Render: %4.1f%% (%.2f ms)", gpuRenderCargaPorcentaje, renderMsSuavizado), x + 12, yGpu);
        dibujarBarraProgreso(g2, x + 12, yGpu + 5, w - 24, 7, gpuRenderCargaPorcentaje / 100.0, new Color(255, 165, 70));

        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g2.setColor(new Color(175, 185, 200));
        g2.drawString("Pipeline: " + infoPipelineGpu, x + 12, yGpu + 24);
        g2.drawString("Modo: " + calidadActiva + " | Polys: " + poligonosEnEscena + " | Part: " + particulasEnEscena, x + 12, yGpu + 39);
    }

    private static void dibujarBarraProgreso(Graphics2D g2, int x, int y, int w, int h, double ratio, Color colorBase) {
        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        g2.setColor(new Color(32, 36, 48));
        g2.fillRect(x, y, w, h);

        Color relleno = clamped > 0.85 ? new Color(240, 75, 70)
                      : clamped > 0.65 ? new Color(245, 195, 65)
                      : colorBase;
        g2.setColor(relleno);
        g2.fillRect(x, y, (int) (w * clamped), h);
    }
}