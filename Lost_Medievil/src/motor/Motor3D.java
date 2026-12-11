package motor;

import enemigos.Enemigo;
import enemigos.duende.Duende;
import enemigos.ogroligero.OgroLigero;
import enemigos.ogropesado.OgroPesado;
import entidades.Entidad;
import entidades.Personaje;
import escenario.Coliseo;
import herramientas.ModoAdminDev; // [DEV-ADMIN]
import herramientas.MonitorRendimiento; // [DEV-ADMIN]

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

public class Motor3D extends JPanel implements Runnable, KeyListener, MouseListener, MouseMotionListener, MouseWheelListener {

    public enum CalidadGrafica {
        PATATA("PATATA"),
        NORMAL("Normal"),
        PLUS_ULTRA("Plus Ultra");

        private final String nombre;

        CalidadGrafica(String nombre) {
            this.nombre = nombre;
        }

        public String getNombre() {
            return nombre;
        }
    }

    private final int ANCHO = 1024;
    private final int ALTO = 720;
    private final double FOV = 680.0;
    private final double Z_NEAR = 0.35;

    private CalidadGrafica calidadGrafica = CalidadGrafica.NORMAL;

    // Control de tasa de fotogramas objetivo (60 o 90 FPS)
    private static volatile int fpsObjetivoGlobal = 60;
    private volatile int fpsObjetivo = 60;

    private Coliseo coliseo;
    private ControladorPersonaje controladorJugador;
    private Personaje jugador;
    private List<Entidad> enemigos = new ArrayList<>();
    private Random random = new Random();

    // Control de estado, oleadas y navegación con el Menú
    private volatile boolean enEjecucion = false;
    private Runnable alVolverAlMenu;
    private String personajeActualId = "caballero";

    // Tercer hilo de CPU (activo ÚNICAMENTE en CalidadGrafica.PLUS_ULTRA)
    private volatile boolean tercerHiloActivo = false;
    private Thread hiloPlusUltra;
    private final AtomicReference<List<Poligono3D>> mallaColiseoPlusUltra = new AtomicReference<>(null);
    private final List<Particula> colaChispasHilo3 = new ArrayList<>();
    private volatile EstadoCamaraSnapshot snapshotCamara;

    // Texturas procedurales exclusivas de Plus Ultra
    private boolean texturasCargadas = false;
    private TexturePaint texturaArena;
    private TexturePaint texturaPiedraMuro;
    private TexturePaint texturaMarmolColumna;
    private TexturePaint texturaMadera;
    private TexturePaint texturaTelaEstandarte;

    private int oleadaActual = 1;
    private int bajasEnOleada = 0;
    private int bajasParaSiguienteOleada = 3;
    private String anuncioOleada = "";
    private double tiempoAnuncioOleada = 0.0;

    private double temporizadorSpawnDuende = 0.0;
    private double temporizadorSpawnOgro = 0.0;
    private double temporizadorSpawnOgroPesado = 0.0;
    private int enemigosDerrotados = 0;

    // Cámara orbital siempre enfocada al jugador
    private double camX, camY, camZ;
    private double camYaw = 0.0;
    private double camPitch = 0.36;
    private double distanciaCamara = 7.2;
    private double sacudidaCamara = 0.0;

    // Base ortogonal de la cámara
    private double camFx, camFy, camFz;
    private double camRx, camRy, camRz;
    private double camUx, camUy, camUz;

    // Control de teclado y ratón
    private boolean[] teclas = new boolean[256];
    private boolean clicDerechoMantenido = false;
    private int ultimoRatonX = -1;
    private int ultimoRatonY = -1;
    private boolean miradaFijaCamara = false;
    private boolean ctrlIzquierdoPresionado = false;
    private boolean bloqueoAltEnye = false; // [DEV-ADMIN]

    // Bloqueo y centrado de ratón para cámara libre
    private Robot robotRaton;
    private Cursor cursorInvisible;
    private boolean ignorandoSaltoRaton = false;

    // Animaciones globales, partículas y ondas de impacto
    private double tiempoGlobal = 0.0;
    private List<Particula> particulas = new ArrayList<>();
    private List<OndaChoque> ondas = new ArrayList<>();

    private static class EstadoCamaraSnapshot {
        final double camX, camY, camZ;
        final double camFx, camFy, camFz;
        final double camRx, camRy, camRz;
        final double camUx, camUy, camUz;
        final double tiempo;

        EstadoCamaraSnapshot(double camX, double camY, double camZ,
                             double camFx, double camFy, double camFz,
                             double camRx, double camRy, double camRz,
                             double camUx, double camUy, double camUz,
                             double tiempo) {
            this.camX = camX; this.camY = camY; this.camZ = camZ;
            this.camFx = camFx; this.camFy = camFy; this.camFz = camFz;
            this.camRx = camRx; this.camRy = camRy; this.camRz = camRz;
            this.camUx = camUx; this.camUy = camUy; this.camUz = camUz;
            this.tiempo = tiempo;
        }
    }

    public static class Poligono3D {
        Polygon poly;
        Color color;
        Color colorBorde;
        Paint textura;
        double profundidadMedia;

        public Poligono3D(Polygon poly, Color color, Color colorBorde, double profundidadMedia) {
            this(poly, color, colorBorde, null, profundidadMedia);
        }

        public Poligono3D(Polygon poly, Color color, Color colorBorde, Paint textura, double profundidadMedia) {
            this.poly = poly;
            this.color = color;
            this.colorBorde = colorBorde;
            this.textura = textura;
            this.profundidadMedia = profundidadMedia;
        }
    }

    public static class Particula {
        double x, y, z, vx, vy, vz;
        double vida, vidaMax, tamano;
        Color color;
        boolean gravedad;

        public Particula(double x, double y, double z, double vx, double vy, double vz,
                         double vidaMax, double tamano, Color color, boolean gravedad) {
            this.x = x; this.y = y; this.z = z;
            this.vx = vx; this.vy = vy; this.vz = vz;
            this.vida = vidaMax; this.vidaMax = vidaMax;
            this.tamano = tamano; this.color = color; this.gravedad = gravedad;
        }
    }

    public static class OndaChoque {
        double x, z, radio, radioMax, vida, vidaMax;
        Color color;

        public OndaChoque(double x, double z, double radioMax, double vidaMax, Color color) {
            this.x = x; this.z = z;
            this.radio = 0.5; this.radioMax = radioMax;
            this.vida = vidaMax; this.vidaMax = vidaMax;
            this.color = color;
        }
    }

    public Motor3D() {
        setPreferredSize(new Dimension(ANCHO, ALTO));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);
        addMouseWheelListener(this);

        try {
            robotRaton = new Robot();
        } catch (AWTException e) {
            robotRaton = null;
        }

        BufferedImage imgCursor = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        cursorInvisible = Toolkit.getDefaultToolkit().createCustomCursor(
                imgCursor, new Point(0, 0), "cursorInvisible");

        addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                if (miradaFijaCamara) {
                    setMiradaFija(false);
                }
            }
        });

        coliseo = new Coliseo();
        controladorJugador = new Motor3DCaballero(this, 0, 0);
        jugador = controladorJugador.getPersonaje();
        inicializarMotasAmbientales();
    }

    public static void setFpsObjetivoGlobal(int fps) {
        fpsObjetivoGlobal = (fps == 90) ? 90 : 60;
    }

    public void setFpsObjetivo(int fps) {
        this.fpsObjetivo = (fps == 90) ? 90 : 60;
        fpsObjetivoGlobal = this.fpsObjetivo;
    }

    public int getFpsObjetivo() {
        return fpsObjetivo;
    }

    public void setCalidadGrafica(CalidadGrafica calidadGrafica) {
        this.calidadGrafica = (calidadGrafica != null) ? calidadGrafica : CalidadGrafica.NORMAL;
        if (this.calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            inicializarTexturasPlusUltra();
        }
    }

    public CalidadGrafica getCalidadGrafica() {
        return calidadGrafica;
    }

    public boolean isTercerHiloActivo() {
        return tercerHiloActivo && hiloPlusUltra != null && hiloPlusUltra.isAlive();
    }

    public void setAlVolverAlMenu(Runnable alVolverAlMenu) {
        this.alVolverAlMenu = alVolverAlMenu;
    }

    // --- GENERACIÓN DE TEXTURAS PROCEDURALES (SOLO PLUS ULTRA) ---

    private synchronized void inicializarTexturasPlusUltra() {
        if (texturasCargadas) return;

        Random rngTex = new Random(2026L);

        BufferedImage imgArena = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB);
        Graphics2D ga = imgArena.createGraphics();
        for (int y = 0; y < 96; y += 2) {
            for (int x = 0; x < 96; x += 2) {
                int v = rngTex.nextInt(3);
                if (v == 0) {
                    ga.setColor(new Color(255, 238, 185, 34));
                } else if (v == 1) {
                    ga.setColor(new Color(145, 112, 62, 36));
                } else {
                    ga.setColor(new Color(195, 160, 102, 20));
                }
                ga.fillRect(x, y, 2, 2);
            }
        }
        ga.setColor(new Color(120, 92, 52, 48));
        for (int i = 0; i < 42; i++) {
            ga.fillOval(rngTex.nextInt(94), rngTex.nextInt(94), 3, 2);
        }
        ga.dispose();
        texturaArena = new TexturePaint(imgArena, new Rectangle(0, 0, 96, 96));

        BufferedImage imgPiedra = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gp = imgPiedra.createGraphics();
        for (int y = 0; y < 96; y += 3) {
            for (int x = 0; x < 96; x += 3) {
                gp.setColor(rngTex.nextBoolean() ? new Color(255, 248, 232, 24) : new Color(65, 55, 42, 28));
                gp.fillRect(x, y, 3, 3);
            }
        }
        gp.setColor(new Color(52, 42, 32, 72));
        for (int fila = 0; fila < 4; fila++) {
            int yLinea = fila * 24;
            gp.drawLine(0, yLinea, 96, yLinea);
            int offset = (fila % 2 == 0) ? 0 : 24;
            gp.drawLine(offset, yLinea, offset, yLinea + 24);
            gp.drawLine((offset + 48) % 96, yLinea, (offset + 48) % 96, yLinea + 24);
        }
        gp.dispose();
        texturaPiedraMuro = new TexturePaint(imgPiedra, new Rectangle(0, 0, 96, 96));

        BufferedImage imgMarmol = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gm = imgMarmol.createGraphics();
        for (int x = 0; x < 64; x += 8) {
            gm.setColor(new Color(70, 62, 54, 52));
            gm.fillRect(x, 0, 2, 64);
            gm.setColor(new Color(255, 250, 240, 42));
            gm.fillRect(x + 2, 0, 3, 64);
        }
        gm.setColor(new Color(130, 120, 108, 38));
        gm.drawLine(4, 0, 18, 64);
        gm.drawLine(42, 0, 29, 64);
        gm.dispose();
        texturaMarmolColumna = new TexturePaint(imgMarmol, new Rectangle(0, 0, 64, 64));

        BufferedImage imgMadera = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gmad = imgMadera.createGraphics();
        for (int x = 0; x < 64; x += 4) {
            gmad.setColor((x % 8 == 0) ? new Color(35, 20, 10, 58) : new Color(150, 105, 62, 32));
            gmad.fillRect(x, 0, 2, 64);
        }
        gmad.dispose();
        texturaMadera = new TexturePaint(imgMadera, new Rectangle(0, 0, 64, 64));

        BufferedImage imgTela = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gt = imgTela.createGraphics();
        gt.setColor(new Color(255, 215, 95, 36));
        for (int i = 0; i < 32; i += 4) {
            gt.drawLine(i, 0, i, 32);
            gt.drawLine(0, i, 32, i);
        }
        gt.dispose();
        texturaTelaEstandarte = new TexturePaint(imgTela, new Rectangle(0, 0, 32, 32));

        texturasCargadas = true;
    }

    // --- MÉTODOS PUENTE PARA MÓDULOS DE PERSONAJES ---

    public double getTiempoGlobal() {
        return tiempoGlobal;
    }

    public void setSacudidaCamara(double intensidad) {
        this.sacudidaCamara = intensidad;
    }

    public void agregarParticula(Particula p) {
        if (calidadGrafica == CalidadGrafica.PATATA) {
            if (particulas.size() >= 18 || random.nextInt(3) != 0) {
                return;
            }
            this.particulas.add(p);
            return;
        }

        this.particulas.add(p);

        if (calidadGrafica == CalidadGrafica.PLUS_ULTRA && particulas.size() < 260 && random.nextBoolean()) {
            this.particulas.add(new Particula(
                p.x + (random.nextDouble() - 0.5) * 0.25,
                p.y + (random.nextDouble() - 0.5) * 0.25,
                p.z + (random.nextDouble() - 0.5) * 0.25,
                p.vx * 0.75 + (random.nextDouble() - 0.5) * 0.6,
                p.vy * 0.85 + 0.2,
                p.vz * 0.75 + (random.nextDouble() - 0.5) * 0.6,
                p.vidaMax * 0.85,
                p.tamano * 0.75,
                p.color.brighter(),
                p.gravedad
            ));
        }
    }

    public void agregarOnda(OndaChoque o) {
        this.ondas.add(o);
    }

    private void inicializarMotasAmbientales() {
        particulas.clear();
        if (calidadGrafica == CalidadGrafica.PATATA) {
            return;
        }

        int cantidadMotas = (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 85 : 35;
        for (int i = 0; i < cantidadMotas; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            double dist = random.nextDouble() * 20.0;
            particulas.add(new Particula(
                Math.cos(ang) * dist, 0.5 + random.nextDouble() * 4.5, Math.sin(ang) * dist,
                (random.nextDouble() - 0.5) * 0.3, 0.05 + random.nextDouble() * 0.1, (random.nextDouble() - 0.5) * 0.3,
                5.0 + random.nextDouble() * 5.0,
                (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 0.075 : 0.06,
                new Color(255, 240, 200, (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 180 : 140),
                false
            ));
        }
    }

    public void iniciarPartida(String idPersonaje, CalidadGrafica calidad, int fpsObjetivo) {
        setFpsObjetivo(fpsObjetivo);
        iniciarPartida(idPersonaje, calidad);
    }

    public void iniciarPartida(String idPersonaje, CalidadGrafica calidad) {
        setCalidadGrafica(calidad);
        iniciarPartida(idPersonaje);
    }

    public void iniciarPartida(String idPersonaje) {
        detener();
        this.personajeActualId = idPersonaje;
        this.fpsObjetivo = fpsObjetivoGlobal;

        if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            inicializarTexturasPlusUltra();
        }

        switch (idPersonaje) {
            case "arquera":
            case "arquero":
                controladorJugador = new Motor3DArquera(this, 0, 0);
                break;
            case "caballero":
            default:
                controladorJugador = new Motor3DCaballero(this, 0, 0);
                break;
        }
        jugador = controladorJugador.getPersonaje();

        enemigos.clear();
        ondas.clear();
        synchronized (colaChispasHilo3) {
            colaChispasHilo3.clear();
        }
        inicializarMotasAmbientales();

        enemigosDerrotados = 0;
        oleadaActual = 1;
        bajasEnOleada = 0;
        bajasParaSiguienteOleada = 3;
        mostrarAnuncioOleada("OLEADA 1", 2.5);

        intentarSpawnearDuende();
        temporizadorSpawnDuende = 4.5;
        temporizadorSpawnOgro = 1.5;
        temporizadorSpawnOgroPesado = 2.0;

        teclas = new boolean[256];
        clicDerechoMantenido = false;
        ultimoRatonX = -1;
        ultimoRatonY = -1;
        setMiradaFija(false);
        ctrlIzquierdoPresionado = false;
        bloqueoAltEnye = false; // [DEV-ADMIN]
        camYaw = 0.0;
        camPitch = 0.36;
        distanciaCamara = 7.2;
        sacudidaCamara = 0.0;

        actualizarCamaraOrbital();
        enEjecucion = true;

        Thread hiloJuego = new Thread(this, "LostMedievil-CPU2-Simulacion");
        hiloJuego.start();

        if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            tercerHiloActivo = true;
            hiloPlusUltra = new Thread(this::bucleTercerHiloPlusUltra, "LostMedievil-CPU3-PlusUltra");
            hiloPlusUltra.setDaemon(true);
            hiloPlusUltra.start();
        } else {
            tercerHiloActivo = false;
            hiloPlusUltra = null;
            mallaColiseoPlusUltra.set(null);
        }
    }

    public void detener() {
        enEjecucion = false;
        tercerHiloActivo = false;
        if (miradaFijaCamara) {
            setMiradaFija(false);
        }
        if (hiloPlusUltra != null) {
            hiloPlusUltra.interrupt();
            hiloPlusUltra = null;
        }
        mallaColiseoPlusUltra.set(null);
    }

    private void bucleTercerHiloPlusUltra() {
        Random rngHilo3 = new Random();
        int contadorCiclos = 0;

        while (enEjecucion && tercerHiloActivo && calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            EstadoCamaraSnapshot snap = snapshotCamara;
            if (snap != null) {
                List<Poligono3D> loteColiseo = new ArrayList<>(1800);
                construirColiseoPlusUltraConSnapshot(loteColiseo, snap);
                loteColiseo.sort(Comparator.comparingDouble((Poligono3D p) -> p.profundidadMedia).reversed());
                mallaColiseoPlusUltra.set(loteColiseo);

                contadorCiclos++;
                if (contadorCiclos % 4 == 0) {
                    int seg = coliseo.segmentosMuro;
                    double rAnt = coliseo.radioArena - 0.45;
                    int idx = rngHilo3.nextInt(seg / 2) * 2;
                    double aMid = (2 * Math.PI / seg) * (idx + 0.5);
                    Particula brasa = new Particula(
                        Math.cos(aMid) * rAnt,
                        4.25,
                        Math.sin(aMid) * rAnt,
                        (rngHilo3.nextDouble() - 0.5) * 0.45,
                        0.9 + rngHilo3.nextDouble() * 0.9,
                        (rngHilo3.nextDouble() - 0.5) * 0.45,
                        1.4,
                        0.08,
                        new Color(255, 165, 55, 210),
                        false
                    );
                    synchronized (colaChispasHilo3) {
                        if (colaChispasHilo3.size() < 40) {
                            colaChispasHilo3.add(brasa);
                        }
                    }
                }
            }

            try {
                Thread.sleep(fpsObjetivo >= 90 ? 10 : 14);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void mostrarAnuncioOleada(String texto, double duracion) {
        this.anuncioOleada = texto;
        this.tiempoAnuncioOleada = duracion;
    }

    @Override
    public void run() {
        long ultimoTiempo = System.nanoTime();
        while (enEjecucion) {
            long inicioFrameNs = System.nanoTime();
            double deltaTiempo = Math.min(0.05, (inicioFrameNs - ultimoTiempo) / 1_000_000_000.0);
            ultimoTiempo = inicioFrameNs;

            actualizar(deltaTiempo);
            repaint();

            long nsPorFrame = 1_000_000_000L / Math.max(30, fpsObjetivo);
            long tiempoTranscurridoNs = System.nanoTime() - inicioFrameNs;
            long esperaNs = nsPorFrame - tiempoTranscurridoNs;

            if (esperaNs > 0) {
                long esperaMs = esperaNs / 1_000_000L;
                if (esperaMs > 1) {
                    try {
                        Thread.sleep(esperaMs - 1);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                while (enEjecucion && (System.nanoTime() - inicioFrameNs) < nsPorFrame) {
                    Thread.yield();
                }
            }
        }
    }

    private int getMaxEnemigosSimultaneos() {
        return oleadaActual;
    }

    private int contarEnemigosActivos() {
        int cuenta = 0;
        for (Entidad e : enemigos) {
            if (e instanceof Enemigo && ((Enemigo) e).estaVivo()) {
                cuenta++;
            }
        }
        return cuenta;
    }

    private int contarDuendesActivos() {
        int cuenta = 0;
        for (Entidad e : enemigos) {
            if (e instanceof Duende && ((Duende) e).estaVivo()) cuenta++;
        }
        return cuenta;
    }

    private int contarOgrosActivos() {
        int cuenta = 0;
        for (Entidad e : enemigos) {
            if (e instanceof OgroLigero && ((OgroLigero) e).estaVivo()) cuenta++;
        }
        return cuenta;
    }

    private int contarOgrosPesadosActivos() {
        int cuenta = 0;
        for (Entidad e : enemigos) {
            if (e instanceof OgroPesado && ((OgroPesado) e).estaVivo()) cuenta++;
        }
        return cuenta;
    }

    private OgroPesado obtenerMinibossActivo() {
        OgroPesado masCercano = null;
        double minDist = Double.MAX_VALUE;
        for (Entidad e : enemigos) {
            if (e instanceof OgroPesado && ((OgroPesado) e).estaVivo()) {
                double d = jugador.distanciaA(e);
                if (d < minDist) {
                    minDist = d;
                    masCercano = (OgroPesado) e;
                }
            }
        }
        return masCercano;
    }

    private void actualizar(double dt) {
        tiempoGlobal += dt;
        if (tiempoAnuncioOleada > 0) {
            tiempoAnuncioOleada -= dt;
        }

        if (jugador.estaVivo()) {
            if (bajasEnOleada >= bajasParaSiguienteOleada) {
                int hpCurados = controladorJugador.curarFinOleada(0.15);

                oleadaActual++;
                bajasEnOleada = 0;
                bajasParaSiguienteOleada = 3 + (oleadaActual - 1) * 2;

                String textoCura = (hpCurados > 0) ? " (+" + hpCurados + " HP)" : " (Vida completa)";
                if (oleadaActual == 4) {
                    mostrarAnuncioOleada("¡OLEADA 4 - OGROS LIGEROS!" + textoCura, 3.2);
                    temporizadorSpawnOgro = 1.0;
                    temporizadorSpawnDuende = Math.max(temporizadorSpawnDuende, 2.5);
                } else if (oleadaActual == 7) {
                    mostrarAnuncioOleada("¡OLEADA 7 - MINIBOSS: OGRO PESADO!" + textoCura, 3.6);
                    temporizadorSpawnOgroPesado = 1.2;
                } else if (oleadaActual == 15) {
                    mostrarAnuncioOleada("¡OLEADA 15 - HORDAS DE OGROS PESADOS!" + textoCura, 3.6);
                    temporizadorSpawnOgroPesado = 1.2;
                } else if (oleadaActual > 7 && oleadaActual % 2 == 1) {
                    mostrarAnuncioOleada("OLEADA " + oleadaActual + " - OGRO PESADO" + textoCura, 3.0);
                    temporizadorSpawnOgroPesado = 1.5;
                } else {
                    mostrarAnuncioOleada("OLEADA " + oleadaActual + textoCura, 2.8);
                }
            }

            temporizadorSpawnDuende -= dt;
            if (temporizadorSpawnDuende <= 0) {
                intentarSpawnearDuende();
                temporizadorSpawnDuende = Math.max(1.8, 4.5 - (oleadaActual - 1) * 0.25);
            }

            if (oleadaActual >= 4) {
                temporizadorSpawnOgro -= dt;
                if (temporizadorSpawnOgro <= 0) {
                    intentarSpawnearOgroLigero();
                    temporizadorSpawnOgro = Math.max(3.2, 6.2 - (oleadaActual - 4) * 0.4);
                }
            }

            if (oleadaActual >= OgroPesado.OLEADA_APARICION && oleadaActual % 2 == 1) {
                temporizadorSpawnOgroPesado -= dt;
                if (temporizadorSpawnOgroPesado <= 0) {
                    intentarSpawnearOgroPesado();
                    temporizadorSpawnOgroPesado = Math.max(4.5, 7.5 - (oleadaActual - 7) * 0.25);
                }
            }
        }

        controladorJugador.actualizar(teclas, camYaw, coliseo, dt);

        if (jugador.estaVivo() && miradaFijaCamara) {
            jugador.rotacionY = camYaw;
        } else if (!jugador.estaVivo() && miradaFijaCamara) {
            setMiradaFija(false);
        }

        actualizarEnemigos(dt);
        controladorJugador.actualizarPostEnemigos(enemigos, dt);

        if (tercerHiloActivo) {
            synchronized (colaChispasHilo3) {
                if (!colaChispasHilo3.isEmpty()) {
                    particulas.addAll(colaChispasHilo3);
                    colaChispasHilo3.clear();
                }
            }
        }

        actualizarParticulasYOndas(dt);

        if (sacudidaCamara > 0) {
            sacudidaCamara = Math.max(0, sacudidaCamara - dt * 2.5);
        }

        actualizarCamaraOrbital();
    }

    private double[] obtenerPosicionPuertaAleatoria() {
        int puerta = random.nextInt(8) * 3;
        double angulo = (2 * Math.PI / coliseo.segmentosMuro) * (puerta + 0.5);
        double radioSpawn = coliseo.radioArena - 1.5;
        return new double[]{Math.cos(angulo) * radioSpawn, Math.sin(angulo) * radioSpawn};
    }

    private void intentarSpawnearDuende() {
        if (contarEnemigosActivos() >= getMaxEnemigosSimultaneos()) return;
        if (contarDuendesActivos() >= Duende.MAX_EN_ARENA) return;

        double[] pos = obtenerPosicionPuertaAleatoria();
        Duende nuevo = new Duende(pos[0], pos[1]);
        nuevo.rotacionY = Math.atan2(jugador.x - pos[0], jugador.z - pos[1]);
        enemigos.add(nuevo);

        if (calidadGrafica != CalidadGrafica.PATATA) {
            int cant = (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 10 : 6;
            for (int i = 0; i < cant; i++) {
                particulas.add(new Particula(
                    pos[0], 0.3 + random.nextDouble() * 0.6, pos[1],
                    (random.nextDouble() - 0.5) * 1.5, 0.5 + random.nextDouble(), (random.nextDouble() - 0.5) * 1.5,
                    0.5, 0.14, new Color(195, 170, 125, 180), true
                ));
            }
        }
    }

    private void intentarSpawnearOgroLigero() {
        if (oleadaActual < 4) return;
        if (contarEnemigosActivos() >= getMaxEnemigosSimultaneos()) return;
        if (contarOgrosActivos() >= OgroLigero.MAX_EN_ARENA) return;

        double[] pos = obtenerPosicionPuertaAleatoria();
        OgroLigero ogro = new OgroLigero(pos[0], pos[1]);
        ogro.rotacionY = Math.atan2(jugador.x - pos[0], jugador.z - pos[1]);
        enemigos.add(ogro);

        if (calidadGrafica != CalidadGrafica.PATATA) {
            int cant = (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 16 : 10;
            for (int i = 0; i < cant; i++) {
                particulas.add(new Particula(
                    pos[0], 0.4 + random.nextDouble() * 0.9, pos[1],
                    (random.nextDouble() - 0.5) * 2.0, 0.7 + random.nextDouble() * 1.2, (random.nextDouble() - 0.5) * 2.0,
                    0.65, 0.18, new Color(200, 140, 110, 190), true
                ));
            }
        }
    }

    private void intentarSpawnearOgroPesado() {
        int maxPermitido = OgroPesado.getMaxEnArena(oleadaActual);
        if (maxPermitido <= 0) return;
        if (contarEnemigosActivos() >= getMaxEnemigosSimultaneos()) return;
        if (contarOgrosPesadosActivos() >= maxPermitido) return;

        double[] pos = obtenerPosicionPuertaAleatoria();
        OgroPesado ogroPesado = new OgroPesado(pos[0], pos[1]);
        ogroPesado.rotacionY = Math.atan2(jugador.x - pos[0], jugador.z - pos[1]);
        enemigos.add(ogroPesado);

        sacudidaCamara = Math.max(sacudidaCamara, 0.45);
        ondas.add(new OndaChoque(pos[0], pos[1], 3.4, 0.55, new Color(215, 150, 65)));

        int cant = (calidadGrafica == CalidadGrafica.PATATA) ? 4
                 : (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 28 : 18;
        for (int i = 0; i < cant; i++) {
            particulas.add(new Particula(
                pos[0], 0.5 + random.nextDouble() * 1.1, pos[1],
                (random.nextDouble() - 0.5) * 2.5, 0.9 + random.nextDouble() * 1.5, (random.nextDouble() - 0.5) * 2.5,
                0.8, 0.22, new Color(145, 155, 95, 210), true
            ));
        }
    }

    private void actualizarEnemigos(double dt) {
        Iterator<Entidad> it = enemigos.iterator();
        while (it.hasNext()) {
            Entidad e = it.next();
            if (e instanceof Enemigo) {
                Enemigo enemigo = (Enemigo) e;

                if (!enemigo.estaVivo()) {
                    enemigosDerrotados++;
                    bajasEnOleada++;
                    controladorJugador.registrarBajaEnemigo();

                    Color colParticula;
                    int cantParticulas = 14;
                    if (enemigo instanceof OgroPesado) {
                        colParticula = new Color(135, 155, 80, 230);
                        cantParticulas = 28;
                        sacudidaCamara = Math.max(sacudidaCamara, 0.65);
                        ondas.add(new OndaChoque(enemigo.x, enemigo.z, 4.5, 0.6, new Color(235, 185, 70)));
                    } else if (enemigo instanceof OgroLigero) {
                        colParticula = new Color(185, 65, 55, 220);
                    } else {
                        colParticula = new Color(120, 155, 105, 220);
                    }

                    if (calidadGrafica == CalidadGrafica.PATATA) {
                        cantParticulas = Math.max(3, cantParticulas / 5);
                    } else if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
                        cantParticulas = (int) (cantParticulas * 1.6);
                    }

                    for (int i = 0; i < cantParticulas; i++) {
                        particulas.add(new Particula(
                            enemigo.x, 0.7 + random.nextDouble() * 0.9, enemigo.z,
                            (random.nextDouble() - 0.5) * 3.8, 1.2 + random.nextDouble() * 2.4, (random.nextDouble() - 0.5) * 3.8,
                            0.75, 0.17, colParticula, true
                        ));
                    }
                    it.remove();
                    continue;
                }

                enemigo.actualizarIA(jugador, enemigos, dt);

                if (enemigo instanceof OgroPesado) {
                    OgroPesado op = (OgroPesado) enemigo;
                    procesarEventosMiniboss(op);
                } else {
                    coliseo.resolverColisiones(enemigo);
                }
            }
        }
    }

    private void procesarEventosMiniboss(OgroPesado op) {
        boolean esPatata = (calidadGrafica == CalidadGrafica.PATATA);
        boolean esPlus = (calidadGrafica == CalidadGrafica.PLUS_ULTRA);

        if (op.consumirEventoEnfurecer()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.75);
            ondas.add(new OndaChoque(op.x, op.z, 5.0, 0.65, new Color(235, 65, 45)));
            int cant = esPatata ? 6 : (esPlus ? 42 : 28);
            for (int i = 0; i < cant; i++) {
                double ang = (2 * Math.PI / cant) * i;
                double vel = 1.5 + random.nextDouble() * 3.2;
                particulas.add(new Particula(
                    op.x + Math.cos(ang) * 0.5, 0.4 + random.nextDouble() * 1.6, op.z + Math.sin(ang) * 0.5,
                    Math.cos(ang) * vel, 1.8 + random.nextDouble() * 2.0, Math.sin(ang) * vel,
                    0.8, 0.18, new Color(245, 85, 45, 235), false
                ));
            }
        }

        if (op.consumirEventoGolpeTajo()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.40);
            if (!esPatata) {
                double impX = op.x + Math.sin(op.rotacionY) * 1.8;
                double impZ = op.z + Math.cos(op.rotacionY) * 1.8;
                int cant = esPlus ? 16 : 10;
                for (int i = 0; i < cant; i++) {
                    particulas.add(new Particula(
                        impX, 1.1, impZ,
                        (random.nextDouble() - 0.5) * 3.0, 0.8 + random.nextDouble() * 1.5, (random.nextDouble() - 0.5) * 3.0,
                        0.45, 0.14, new Color(210, 180, 120, 210), true
                    ));
                }
            }
        }

        if (op.consumirEventoAplastamiento()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.85);
            ondas.add(new OndaChoque(op.x, op.z, OgroPesado.RADIO_APLASTAMIENTO, 0.55, new Color(240, 145, 50)));
            if (op.isEnfurecido()) {
                ondas.add(new OndaChoque(op.x, op.z, OgroPesado.RADIO_APLASTAMIENTO + 1.1, 0.70, new Color(235, 65, 45)));
            }
            int cant = esPatata ? 6 : (esPlus ? 38 : 26);
            for (int i = 0; i < cant; i++) {
                double ang = random.nextDouble() * Math.PI * 2;
                double vel = 2.0 + random.nextDouble() * 4.2;
                particulas.add(new Particula(
                    op.x + Math.cos(ang) * 0.8, 0.2, op.z + Math.sin(ang) * 0.8,
                    Math.cos(ang) * vel, 1.5 + random.nextDouble() * 2.8, Math.sin(ang) * vel,
                    0.65, 0.19, new Color(195, 165, 110, 230), true
                ));
            }
        }

        if (!esPatata && op.getEstado() == OgroPesado.EstadoMiniboss.EMBESTIDA) {
            particulas.add(new Particula(
                op.x + (random.nextDouble() - 0.5) * 0.8, 0.15, op.z + (random.nextDouble() - 0.5) * 0.8,
                (random.nextDouble() - 0.5) * 1.5, 0.6 + random.nextDouble(), (random.nextDouble() - 0.5) * 1.5,
                0.45, 0.18, new Color(205, 175, 120, 200), true
            ));
        }

        if (!esPatata && op.isEnfurecido() && random.nextDouble() < (esPlus ? 0.75 : 0.45)) {
            double ang = random.nextDouble() * Math.PI * 2;
            particulas.add(new Particula(
                op.x + Math.cos(ang) * 0.65, 0.4 + random.nextDouble() * 1.8, op.z + Math.sin(ang) * 0.65,
                0, 1.2 + random.nextDouble(), 0,
                0.55, 0.12, new Color(245, 80, 40, 215), false
            ));
        }

        double[] empuje = op.consumirEmpujeJugador();
        if (empuje != null && jugador.estaVivo()) {
            jugador.x += empuje[0];
            jugador.z += empuje[1];
            coliseo.resolverColisiones(jugador);
        }

        double distCentroAntes = Math.hypot(op.x, op.z);
        coliseo.resolverColisiones(op);
        double distCentroDespues = Math.hypot(op.x, op.z);
        if (distCentroAntes - distCentroDespues > 0.02) {
            op.notificarChoqueMuro();
        }

        if (op.consumirEventoChoqueMuro()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.70);
            ondas.add(new OndaChoque(op.x, op.z, 3.2, 0.45, new Color(215, 190, 145)));
            if (!esPatata) {
                int cant = esPlus ? 26 : 18;
                for (int i = 0; i < cant; i++) {
                    particulas.add(new Particula(
                        op.x, 0.5 + random.nextDouble() * 1.5, op.z,
                        (random.nextDouble() - 0.5) * 3.5, 1.0 + random.nextDouble() * 2.2, (random.nextDouble() - 0.5) * 3.5,
                        0.6, 0.18, new Color(185, 170, 145, 225), true
                    ));
                }
            }
        }
    }

    private void actualizarCamaraOrbital() {
        double targetX = jugador.x;
        double targetY = jugador.y + 1.35;
        double targetZ = jugador.z;

        double horizDist = distanciaCamara * Math.cos(camPitch);
        camX = targetX - Math.sin(camYaw) * horizDist;
        camZ = targetZ - Math.cos(camYaw) * horizDist;
        camY = targetY + Math.sin(camPitch) * distanciaCamara;

        if (sacudidaCamara > 0) {
            camX += (random.nextDouble() - 0.5) * sacudidaCamara * 0.45;
            camY += (random.nextDouble() - 0.5) * sacudidaCamara * 0.45;
        }

        camFx = Math.sin(camYaw) * Math.cos(camPitch);
        camFy = -Math.sin(camPitch);
        camFz = Math.cos(camYaw) * Math.cos(camPitch);

        camRx = Math.cos(camYaw);
        camRy = 0.0;
        camRz = -Math.sin(camYaw);

        camUx = Math.sin(camYaw) * Math.sin(camPitch);
        camUy = Math.cos(camPitch);
        camUz = Math.cos(camYaw) * Math.sin(camPitch);

        snapshotCamara = new EstadoCamaraSnapshot(
            camX, camY, camZ,
            camFx, camFy, camFz,
            camRx, camRy, camRz,
            camUx, camUy, camUz,
            tiempoGlobal
        );
    }

    private void actualizarParticulasYOndas(double dt) {
        Iterator<Particula> it = particulas.iterator();
        while (it.hasNext()) {
            Particula p = it.next();
            p.vida -= dt;
            if (p.vida <= 0) {
                it.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            if (p.gravedad) {
                p.vy -= 6.5 * dt;
                if (p.y < 0.04) {
                    p.y = 0.04;
                    p.vx *= 0.6;
                    p.vz *= 0.6;
                }
            }
        }

        if (calidadGrafica != CalidadGrafica.PATATA) {
            int minimoMotas = (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 65 : 25;
            if (particulas.size() < minimoMotas) {
                double ang = random.nextDouble() * Math.PI * 2;
                double dist = random.nextDouble() * 20.0;
                particulas.add(new Particula(
                    Math.cos(ang) * dist, 0.6 + random.nextDouble() * 4.0, Math.sin(ang) * dist,
                    (random.nextDouble() - 0.5) * 0.25, 0.08, (random.nextDouble() - 0.5) * 0.25,
                    6.0,
                    (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 0.075 : 0.06,
                    new Color(255, 242, 205, (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 170 : 130),
                    false
                ));
            }
        }

        Iterator<OndaChoque> itO = ondas.iterator();
        while (itO.hasNext()) {
            OndaChoque o = itO.next();
            o.vida -= dt;
            if (o.vida <= 0) {
                itO.remove();
            } else {
                double t = 1.0 - (o.vida / o.vidaMax);
                o.radio = 0.5 + o.radioMax * t;
            }
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        MonitorRendimiento.inicioRender(); // [DEV-ADMIN]

        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;

        if (calidadGrafica == CalidadGrafica.PATATA) {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
        } else if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        } else {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        }

        dibujarCieloYSol(g2);

        List<Poligono3D> listaRender = new ArrayList<>();

        if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            List<Poligono3D> precalculado = mallaColiseoPlusUltra.get();
            if (precalculado != null) {
                listaRender.addAll(precalculado);
            } else {
                EstadoCamaraSnapshot snap = (snapshotCamara != null)
                        ? snapshotCamara
                        : new EstadoCamaraSnapshot(camX, camY, camZ, camFx, camFy, camFz, camRx, camRy, camRz, camUx, camUy, camUz, tiempoGlobal);
                construirColiseoPlusUltraConSnapshot(listaRender, snap);
            }
        } else {
            construirColiseo3D(listaRender);
        }

        construirOndas3D(listaRender);
        controladorJugador.construirModelo3D(listaRender);

        for (Entidad e : enemigos) {
            if (e instanceof Duende) {
                construirDuende3D(listaRender, (Duende) e);
            } else if (e instanceof OgroLigero) {
                construirOgroLigero3D(listaRender, (OgroLigero) e);
            } else if (e instanceof OgroPesado) {
                construirOgroPesado3D(listaRender, (OgroPesado) e);
            }
        }

        construirParticulas3D(listaRender);

        listaRender.sort(Comparator.comparingDouble((Poligono3D p) -> p.profundidadMedia).reversed());

        boolean dibujarBordes = (calidadGrafica != CalidadGrafica.PATATA);
        boolean aplicarTexturas = (calidadGrafica == CalidadGrafica.PLUS_ULTRA);

        for (Poligono3D p : listaRender) {
            g2.setColor(p.color);
            g2.fillPolygon(p.poly);

            if (aplicarTexturas && p.textura != null) {
                g2.setPaint(p.textura);
                g2.fillPolygon(p.poly);
            }

            if (dibujarBordes && p.colorBorde != null) {
                g2.setColor(p.colorBorde);
                g2.drawPolygon(p.poly);
            }
        }

        if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            dibujarAtmosferaPlusUltra(g2);
        }

        dibujarBarrasEnemigos(g2);

        MonitorRendimiento.finRender( // [DEV-ADMIN]
            listaRender.size(), // [DEV-ADMIN]
            particulas.size(), // [DEV-ADMIN]
            calidadGrafica.getNombre(), // [DEV-ADMIN]
            isTercerHiloActivo(), // [DEV-ADMIN]
            fpsObjetivo // [DEV-ADMIN]
        ); // [DEV-ADMIN]

        dibujarHUD(g2);
    }

    private void dibujarAtmosferaPlusUltra(Graphics2D g2) {
        Paint anterior = g2.getPaint();
        GradientPaint bordeSup = new GradientPaint(0, 0, new Color(15, 10, 8, 65), 0, 90, new Color(15, 10, 8, 0));
        g2.setPaint(bordeSup);
        g2.fillRect(0, 0, ANCHO, 90);

        GradientPaint bordeInf = new GradientPaint(0, ALTO - 110, new Color(15, 10, 8, 0), 0, ALTO, new Color(15, 10, 8, 85));
        g2.setPaint(bordeInf);
        g2.fillRect(0, ALTO - 110, ANCHO, 110);
        g2.setPaint(anterior);
    }

    private void dibujarBarrasEnemigos(Graphics2D g2) {
        for (Entidad e : enemigos) {
            if (e instanceof Enemigo) {
                Enemigo en = (Enemigo) e;
                double alturaBarra;
                int anchoBarra;
                if (en instanceof OgroPesado) {
                    alturaBarra = 2.95;
                    anchoBarra = 86;
                } else if (en instanceof OgroLigero) {
                    alturaBarra = 2.35;
                    anchoBarra = 62;
                } else {
                    alturaBarra = 1.55;
                    anchoBarra = 48;
                }

                double[] pos = proyectarPunto(en.x, alturaBarra, en.z);
                if (pos != null && pos[2] < 24.0) {
                    int bx = (int) pos[0] - anchoBarra / 2;
                    int by = (int) pos[1];

                    g2.setColor(new Color(0, 0, 0, 185));
                    g2.fillRect(bx - 2, by - 2, anchoBarra + 4, (en instanceof OgroPesado) ? 9 : 7);

                    if (en instanceof OgroPesado) {
                        OgroPesado op = (OgroPesado) en;
                        g2.setColor(op.isEnfurecido() ? new Color(245, 75, 45) : new Color(225, 180, 70));
                        g2.drawRect(bx - 2, by - 2, anchoBarra + 3, 8);
                    }

                    g2.setColor(new Color(210, 45, 45));
                    int vidaPx = (int) (anchoBarra * ((double) en.getVidaActual() / en.getVidaMaxima()));
                    g2.fillRect(bx, by, vidaPx, (en instanceof OgroPesado) ? 6 : 5);
                }
            }
        }
    }

    private void construirDuende3D(List<Poligono3D> lista, Duende d) {
        boolean esPatata = (calidadGrafica == CalidadGrafica.PATATA);
        double x = d.x;
        double y = d.y;
        double z = d.z;
        double rot = d.rotacionY;

        double vel = d.getVelocidadVisual();
        double ciclo = d.getCicloCaminata();
        double idle = d.getTiempoIdle();
        double progAtaque = d.getProgresoAtaque();
        boolean flash = d.estaRecibiendoDanio();

        Color piel = flash ? new Color(235, 95, 95) : new Color(108, 128, 102);
        Color pielOscura = flash ? new Color(200, 70, 70) : new Color(88, 106, 84);
        Color pantalon = flash ? new Color(190, 80, 70) : new Color(105, 72, 42);
        Color dagaColor = new Color(215, 225, 235);

        construirDiscoSuelo(lista, x, z, 0.45, 8, new Color(0, 0, 0, 80));

        double bob = Math.abs(Math.sin(ciclo)) * 0.06 * vel + Math.sin(idle * 4.0) * 0.015;
        double yBase = y + bob;

        double angPiernaIzq = Math.sin(ciclo) * 0.85 * vel;
        double angPiernaDer = -Math.sin(ciclo) * 0.85 * vel;

        construirParteArticulada(lista, x, yBase, z, rot, -0.12, 0.42, 0, angPiernaIzq, 0, 0, 0, -0.16, 0, 0.14, 0.30, 0.15, pantalon);
        construirParteArticulada(lista, x, yBase, z, rot, 0.12, 0.42, 0, angPiernaDer, 0, 0, 0, -0.16, 0, 0.14, 0.30, 0.15, pantalon);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, -0.12, 0.42, 0, angPiernaIzq, 0, 0, 0, -0.35, 0.04, 0.15, 0.10, 0.22, pielOscura);
            construirParteArticulada(lista, x, yBase, z, rot, 0.12, 0.42, 0, angPiernaDer, 0, 0, 0, -0.35, 0.04, 0.15, 0.10, 0.22, pielOscura);
            construirParteArticulada(lista, x, yBase, z, rot, 0, 0.48, 0, 0, 0, 0, 0, 0, 0, 0.44, 0.18, 0.30, pantalon);
        }

        construirParteArticulada(lista, x, yBase, z, rot, 0, 0.75, 0.03, 0.18, 0, 0, 0, 0, 0, 0.42, 0.42, 0.28, piel);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.10, 0.08, 0.05, 0, 0, 0, 0, 0, 0.36, 0.34, 0.34, piel);

        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, -0.24, 1.12, 0.06, 0, 0.35, -0.2, 0, 0, 0, 0.22, 0.08, 0.06, pielOscura);
            construirParteArticulada(lista, x, yBase, z, rot, 0.24, 1.12, 0.06, 0, -0.35, 0.2, 0, 0, 0, 0.22, 0.08, 0.06, pielOscura);
            construirParteArticulada(lista, x, yBase, z, rot, -0.09, 1.13, 0.26, 0, 0, 0, 0, 0, 0, 0.07, 0.05, 0.03, new Color(245, 220, 60));
            construirParteArticulada(lista, x, yBase, z, rot, 0.09, 1.13, 0.26, 0, 0, 0, 0, 0, 0, 0.07, 0.05, 0.03, new Color(245, 220, 60));
        }

        double pitchIzq = angPiernaDer * 0.7 - 0.25;
        construirParteArticulada(lista, x, yBase, z, rot, -0.28, 0.88, 0.03, pitchIzq, 0, 0, 0, -0.18, 0, 0.12, 0.36, 0.12, pielOscura);

        double pitchDer = angPiernaIzq * 0.7 - 0.35;
        if (progAtaque > 0) {
            double estocada = Math.sin(progAtaque * Math.PI);
            pitchDer = -0.35 - estocada * 1.45;
        }
        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.88, 0.03, pitchDer, 0, 0, 0, -0.18, 0, 0.12, 0.36, 0.12, pielOscura);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.88, 0.03, pitchDer, 0, 0, 0, -0.36, 0.05, 0.06, 0.07, 0.14, new Color(75, 48, 28));
        }
        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.88, 0.03, pitchDer, 0, 0, 0, -0.36, 0.28, 0.06, 0.04, 0.38, dagaColor);
    }

    private void construirOgroLigero3D(List<Poligono3D> lista, OgroLigero ogro) {
        boolean esPatata = (calidadGrafica == CalidadGrafica.PATATA);
        double x = ogro.x;
        double y = ogro.y;
        double z = ogro.z;
        double rot = ogro.rotacionY;

        double vel = ogro.getVelocidadVisual();
        double ciclo = ogro.getCicloCaminata();
        double idle = ogro.getTiempoIdle();
        double progAtaque = ogro.getProgresoAtaque();
        boolean flash = ogro.estaRecibiendoDanio();

        Color pielRoja = flash ? new Color(255, 145, 135) : new Color(176, 52, 46);
        Color pielRojaOscura = flash ? new Color(235, 110, 100) : new Color(142, 38, 34);
        Color taparrabos = new Color(62, 50, 42);
        Color armaduraLigera = new Color(105, 112, 122);
        Color remache = new Color(185, 150, 70);
        Color mangoHacha = new Color(85, 55, 32);
        Color filoHacha = new Color(210, 220, 230);

        construirDiscoSuelo(lista, x, z, 0.74, 10, new Color(0, 0, 0, 85));

        double bob = Math.abs(Math.sin(ciclo)) * 0.07 * vel + Math.sin(idle * 2.8) * 0.025;
        double yBase = y + bob;

        double angPiernaIzq = Math.sin(ciclo) * 0.65 * vel;
        double angPiernaDer = -Math.sin(ciclo) * 0.65 * vel;

        construirParteArticulada(lista, x, yBase, z, rot, -0.20, 0.74, 0, angPiernaIzq, 0, 0, 0, -0.26, 0, 0.25, 0.52, 0.26, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, 0.20, 0.74, 0, angPiernaDer, 0, 0, 0, -0.26, 0, 0.25, 0.52, 0.26, pielRoja);

        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, -0.20, 0.74, 0, angPiernaIzq, 0, 0, 0, -0.58, 0.03, 0.26, 0.22, 0.34, pielRojaOscura);
            construirParteArticulada(lista, x, yBase, z, rot, 0.20, 0.74, 0, angPiernaDer, 0, 0, 0, -0.58, 0.03, 0.26, 0.22, 0.34, pielRojaOscura);
            construirParteArticulada(lista, x, yBase, z, rot, 0, 0.66, 0.21, 0, 0, 0, 0, 0, 0, 0.34, 0.26, 0.08, taparrabos.darker());
        }

        construirParteArticulada(lista, x, yBase, z, rot, 0, 0.80, 0, 0, 0, 0, 0, 0, 0, 0.72, 0.22, 0.46, taparrabos);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.24, 0.02, 0.08, 0, 0, 0, 0, 0, 0.78, 0.74, 0.48, pielRoja);

        construirParteArticulada(lista, x, yBase, z, rot, -0.49, 1.52, 0, 0, 0.22, 0, 0, 0, 0, 0.32, 0.24, 0.42, armaduraLigera);
        construirParteArticulada(lista, x, yBase, z, rot, 0.49, 1.52, 0, 0, -0.22, 0, 0, 0, 0, 0.32, 0.24, 0.42, armaduraLigera);

        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, -0.53, 1.58, 0, 0, 0.22, 0, 0, 0, 0, 0.14, 0.10, 0.24, remache);
            construirParteArticulada(lista, x, yBase, z, rot, 0.53, 1.58, 0, 0, -0.22, 0, 0, 0, 0, 0.14, 0.10, 0.24, remache);
        }

        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.80, 0.05, 0, 0, 0, 0, 0, 0, 0.44, 0.44, 0.44, pielRoja);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, 0, 1.66, 0.12, 0, 0, 0, 0, 0, 0, 0.40, 0.14, 0.36, pielRojaOscura);
            construirParteArticulada(lista, x, yBase, z, rot, -0.13, 1.74, 0.28, 0, 0, 0, 0, 0, 0, 0.05, 0.11, 0.05, new Color(240, 235, 215));
            construirParteArticulada(lista, x, yBase, z, rot, 0.13, 1.74, 0.28, 0, 0, 0, 0, 0, 0, 0.05, 0.11, 0.05, new Color(240, 235, 215));
            construirParteArticulada(lista, x, yBase, z, rot, -0.10, 1.84, 0.27, 0, 0, 0, 0, 0, 0, 0.08, 0.05, 0.04, new Color(255, 210, 50));
            construirParteArticulada(lista, x, yBase, z, rot, 0.10, 1.84, 0.27, 0, 0, 0, 0, 0, 0, 0.08, 0.05, 0.04, new Color(255, 210, 50));
        }

        double pitchIzq = angPiernaDer * 0.6 - 0.35;
        double pitchDer = angPiernaIzq * 0.6 - 0.35;
        double yawIzq = 0.0;
        double yawDer = 0.0;

        if (progAtaque > 0) {
            double golpe = Math.sin(progAtaque * Math.PI);
            pitchIzq = -0.4 - golpe * 1.65;
            pitchDer = -0.4 - golpe * 1.65;
            yawIzq = -0.35 * golpe;
            yawDer = 0.35 * golpe;
        }

        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.27, 0, 0.22, 0.56, 0.22, pielRoja);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.38, 0, 0.26, 0.28, 0.26, armaduraLigera);
        }
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.54, 0.22, 0.07, 0.07, 0.78, mangoHacha);
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.54, 0.50, 0.06, 0.34, 0.26, filoHacha);

        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.27, 0, 0.22, 0.56, 0.22, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.54, 0.22, 0.07, 0.07, 0.78, mangoHacha);
        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.54, 0.50, 0.06, 0.34, 0.26, filoHacha);
    }

    private void construirOgroPesado3D(List<Poligono3D> lista, OgroPesado ogro) {
        boolean esPatata = (calidadGrafica == CalidadGrafica.PATATA);
        boolean esPlus = (calidadGrafica == CalidadGrafica.PLUS_ULTRA);

        double x = ogro.x;
        double y = ogro.y;
        double z = ogro.z;
        double rot = ogro.rotacionY;

        double vel = ogro.getVelocidadVisual();
        double ciclo = ogro.getCicloCaminata();
        double idle = ogro.getTiempoIdle();
        boolean flash = ogro.estaRecibiendoDanio();
        boolean furia = ogro.isEnfurecido();
        OgroPesado.EstadoMiniboss estado = ogro.getEstado();
        double progEstado = ogro.getProgresoEstado();

        if (estado == OgroPesado.EstadoMiniboss.PREP_APLASTAMIENTO) {
            double rWarn = OgroPesado.RADIO_APLASTAMIENTO * progEstado;
            construirDiscoSuelo(lista, x, z, OgroPesado.RADIO_APLASTAMIENTO, 20, new Color(235, 55, 40, 55));
            construirDiscoSuelo(lista, x, z, rWarn, 20, new Color(255, 165, 45, 110));
        }

        Color pielOliva = flash ? new Color(245, 155, 125)
                : (furia ? new Color(148, 122, 58) : new Color(126, 144, 72));
        Color pielOlivaOscura = flash ? new Color(210, 120, 95)
                : (furia ? new Color(118, 92, 42) : new Color(102, 118, 56));
        Color cueroMarron = new Color(84, 54, 38);
        Color botaMarron = new Color(68, 44, 32);
        Color placaTerracota = furia ? new Color(215, 55, 38) : new Color(172, 68, 48);
        Color bordeAcero = new Color(148, 156, 166);
        Color pinchoHueso = furia ? new Color(255, 210, 140) : new Color(205, 162, 118);
        Color oroHebilla = new Color(215, 175, 72);
        Color filoAcero = new Color(138, 146, 156);
        Color biselFilo = furia ? new Color(255, 145, 85) : new Color(205, 195, 168);

        if (furia) {
            construirDiscoSuelo(lista, x, z, 1.35 + Math.sin(tiempoGlobal * 7.0) * 0.12, 14, new Color(235, 65, 40, 95));
            if (esPlus) {
                construirDiscoSuelo(lista, x, z, 1.75 + Math.cos(tiempoGlobal * 5.0) * 0.14, 18, new Color(255, 120, 45, 55));
            }
        }
        construirDiscoSuelo(lista, x, z, 1.05, 12, new Color(0, 0, 0, 95));

        double bob = Math.abs(Math.sin(ciclo)) * 0.06 * vel + Math.sin(idle * 2.2) * 0.025;
        double agachado = (estado == OgroPesado.EstadoMiniboss.PREP_EMBESTIDA || estado == OgroPesado.EstadoMiniboss.ATURDIDO) ? -0.14 : 0.0;
        double yBase = y + bob + agachado;

        double angPiernaIzq = Math.sin(ciclo) * 0.52 * vel;
        double angPiernaDer = -Math.sin(ciclo) * 0.52 * vel;

        construirParteArticulada(lista, x, yBase, z, rot, -0.28, 0.92, 0, angPiernaIzq, 0, 0, 0, -0.26, 0, 0.34, 0.52, 0.34, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, -0.28, 0.92, 0, angPiernaIzq, 0, 0, 0, -0.66, 0.05, 0.38, 0.36, 0.46, botaMarron);

        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.92, 0, angPiernaDer, 0, 0, 0, -0.26, 0, 0.34, 0.52, 0.34, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.92, 0, angPiernaDer, 0, 0, 0, -0.66, 0.05, 0.38, 0.36, 0.46, botaMarron);

        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.00, 0, 0, 0, 0, 0, 0, 0, 0.98, 0.26, 0.64, cueroMarron);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, 0, 1.00, 0.34, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.06, oroHebilla);
            construirParteArticulada(lista, x, yBase, z, rot, 0, 0.78, 0.32, 0, 0, 0, 0, 0, 0, 0.32, 0.34, 0.08, placaTerracota);
            construirParteArticulada(lista, x, yBase, z, rot, -0.52, 0.82, 0.0, 0, 0.12, 0, 0, 0, 0, 0.10, 0.34, 0.42, placaTerracota);
            construirParteArticulada(lista, x, yBase, z, rot, 0.52, 0.82, 0.0, 0, -0.12, 0, 0, 0, 0, 0.10, 0.34, 0.42, placaTerracota);
        }

        double pitchTorso = 0.05;
        double yawTorso = 0.0;
        if (estado == OgroPesado.EstadoMiniboss.PREP_EMBESTIDA || estado == OgroPesado.EstadoMiniboss.EMBESTIDA) {
            pitchTorso = 0.38;
            yawTorso = 0.42;
        } else if (estado == OgroPesado.EstadoMiniboss.ATURDIDO) {
            pitchTorso = 0.30;
        }

        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.56, 0.02, pitchTorso, 0, yawTorso, 0, 0, 0, 1.06, 0.92, 0.64, pielOliva);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, 0, 1.58, 0.34, pitchTorso, -0.55, yawTorso, 0, 0, 0, 1.05, 0.16, 0.06, cueroMarron);
        }

        construirParteArticulada(lista, x, yBase, z, rot, -0.68, 1.98, 0, pitchTorso, 0.25, yawTorso, 0, 0, 0, 0.38, 0.26, 0.50, placaTerracota);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, -0.66, 1.92, 0, pitchTorso, 0.25, yawTorso, 0, 0, 0, 0.50, 0.34, 0.64, bordeAcero);
            construirParteArticulada(lista, x, yBase, z, rot, -0.74, 2.15, 0.0, pitchTorso, 0.25, yawTorso, 0, 0, 0, 0.10, 0.16, 0.10, pinchoHueso);
            construirParteArticulada(lista, x, yBase, z, rot, -0.70, 2.12, 0.17, pitchTorso + 0.2, 0.25, yawTorso, 0, 0, 0, 0.09, 0.14, 0.09, pinchoHueso);
            construirParteArticulada(lista, x, yBase, z, rot, -0.70, 2.12, -0.17, pitchTorso - 0.2, 0.25, yawTorso, 0, 0, 0, 0.09, 0.14, 0.09, pinchoHueso);
        }

        Color colorOjos = furia ? new Color(255, 95, 35) : new Color(40, 38, 28);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 2.22, 0.08, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.56, 0.54, 0.56, pielOliva);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, 0, 2.38, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.10, 0.20, 0.03, placaTerracota);
            construirParteArticulada(lista, x, yBase, z, rot, 0, 2.28, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.44, 0.07, 0.05, pielOlivaOscura);
            construirParteArticulada(lista, x, yBase, z, rot, -0.13, 2.22, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.08, 0.05, 0.03, colorOjos);
            construirParteArticulada(lista, x, yBase, z, rot, 0.13, 2.22, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.08, 0.05, 0.03, colorOjos);
            construirParteArticulada(lista, x, yBase, z, rot, 0, 2.04, 0.14, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.50, 0.16, 0.48, pielOlivaOscura);
            construirParteArticulada(lista, x, yBase, z, rot, -0.16, 2.14, 0.38, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.06, 0.13, 0.06, new Color(242, 236, 215));
            construirParteArticulada(lista, x, yBase, z, rot, 0.16, 2.14, 0.38, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.06, 0.13, 0.06, new Color(242, 236, 215));
        }

        double pitchIzq = angPiernaDer * 0.45 - 0.15;
        double pitchDer = angPiernaIzq * 0.45 - 0.45;
        double yawDer = 0.0;
        double rollDer = -0.08;

        if (estado == OgroPesado.EstadoMiniboss.PREP_TAJO) {
            pitchDer = -1.45;
            yawDer = 1.25 * progEstado;
            rollDer = -0.65;
        } else if (estado == OgroPesado.EstadoMiniboss.EJECUTANDO_TAJO) {
            pitchDer = -1.45;
            yawDer = 1.25 - progEstado * 2.55;
            rollDer = -0.65;
            Color colEstela = furia ? new Color(255, 95, 50, 215) : new Color(235, 200, 110, 185);
            dibujarEstelaCorte3D(lista, x, yBase + 1.45, z, rot, 2.75, progEstado, colEstela);
        } else if (estado == OgroPesado.EstadoMiniboss.PREP_APLASTAMIENTO) {
            pitchDer = -0.5 - progEstado * 2.35;
            pitchIzq = -0.3 - progEstado * 2.10;
        } else if (estado == OgroPesado.EstadoMiniboss.PREP_EMBESTIDA || estado == OgroPesado.EstadoMiniboss.EMBESTIDA) {
            pitchIzq = -0.85;
            pitchDer = 0.45;
        } else if (estado == OgroPesado.EstadoMiniboss.ATURDIDO) {
            pitchIzq = 0.25;
            pitchDer = 0.35;
        }

        construirParteArticulada(lista, x, yBase, z, rot, -0.68, 1.76, 0, pitchIzq, 0.10, 0, 0, -0.34, 0, 0.32, 0.72, 0.32, pielOliva);
        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, -0.68, 1.76, 0, pitchIzq, 0.10, 0, -0.04, -0.46, 0, 0.36, 0.34, 0.36, bordeAcero);
        }

        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.34, 0, 0.32, 0.72, 0.32, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, 0.28, 0.10, 0.10, 1.35, cueroMarron);
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, 0.82, 0.08, 0.72, 0.36, filoAcero);

        if (!esPatata) {
            construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.48, 0, 0.35, 0.26, 0.35, cueroMarron);
            construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, -0.42, 0.14, 0.14, 0.12, bordeAcero);
            construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, 0.82, 0.18, 0.22, 0.26, oroHebilla);
            construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.30, 0.82, 0.07, 0.14, 0.44, biselFilo);
            construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -1.06, 0.82, 0.07, 0.14, 0.44, biselFilo);
        }
    }

    private void dibujarCieloYSol(Graphics2D g2) {
        if (calidadGrafica == CalidadGrafica.PATATA) {
            g2.setColor(new Color(135, 182, 222));
            g2.fillRect(0, 0, ANCHO, ALTO);

            double[] solPos = proyectarPunto(camX + 80, camY + 55, camZ + 120);
            if (solPos != null) {
                g2.setColor(new Color(255, 245, 195));
                g2.fillOval((int) solPos[0] - 24, (int) solPos[1] - 24, 48, 48);
            }
            return;
        }

        if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            GradientPaint cielo = new GradientPaint(
                0, 0, new Color(42, 108, 198),
                0, ALTO * 0.68f, new Color(250, 212, 150)
            );
            g2.setPaint(cielo);
            g2.fillRect(0, 0, ANCHO, ALTO);

            GradientPaint horizonte = new GradientPaint(
                0, ALTO * 0.42f, new Color(255, 220, 160, 0),
                0, ALTO * 0.72f, new Color(255, 200, 125, 105)
            );
            g2.setPaint(horizonte);
            g2.fillRect(0, (int) (ALTO * 0.42), ANCHO, (int) (ALTO * 0.30));

            double[] solPos = proyectarPunto(camX + 80, camY + 55, camZ + 120);
            if (solPos != null) {
                int sx = (int) solPos[0];
                int sy = (int) solPos[1];

                g2.setColor(new Color(255, 238, 175, 22));
                for (int r = 0; r < 6; r++) {
                    double angRayo = r * (Math.PI / 6.0) + Math.sin(tiempoGlobal * 0.3) * 0.05;
                    int dx = (int) (Math.cos(angRayo) * 320);
                    int dy = (int) (Math.sin(angRayo) * 320);
                    Polygon rayo = new Polygon();
                    rayo.addPoint(sx - 12, sy - 12);
                    rayo.addPoint(sx + 12, sy + 12);
                    rayo.addPoint(sx + dx + 55, sy + dy + 55);
                    rayo.addPoint(sx + dx - 55, sy + dy - 55);
                    g2.fillPolygon(rayo);
                }

                g2.setColor(new Color(255, 225, 145, 42));
                g2.fillOval(sx - 135, sy - 135, 270, 270);
                g2.setColor(new Color(255, 240, 170, 90));
                g2.fillOval(sx - 75, sy - 75, 150, 150);
                g2.setColor(new Color(255, 252, 225, 240));
                g2.fillOval(sx - 30, sy - 30, 60, 60);
            }

            double[] alturasNubes = {36.0, 42.0, 38.0, 44.0, 35.0, 40.0};
            for (int n = 0; n < 6; n++) {
                double angNube = n * (Math.PI / 3.0) + tiempoGlobal * 0.018;
                double nx = camX + Math.cos(angNube) * 95.0;
                double nz = camZ + Math.sin(angNube) * 95.0;
                double[] pNube = proyectarPunto(nx, camY + alturasNubes[n], nz);
                if (pNube != null) {
                    int cx = (int) pNube[0];
                    int cy = (int) pNube[1];
                    g2.setColor(new Color(245, 238, 228, 85));
                    g2.fillRoundRect(cx - 85, cy - 12, 170, 24, 18, 18);
                    g2.setColor(new Color(255, 250, 242, 115));
                    g2.fillRoundRect(cx - 55, cy - 22, 110, 24, 18, 18);
                }
            }
            return;
        }

        GradientPaint cielo = new GradientPaint(
            0, 0, new Color(75, 145, 215),
            0, ALTO * 0.65f, new Color(245, 222, 175)
        );
        g2.setPaint(cielo);
        g2.fillRect(0, 0, ANCHO, ALTO);

        double[] solPos = proyectarPunto(camX + 80, camY + 55, camZ + 120);
        if (solPos != null) {
            int sx = (int) solPos[0];
            int sy = (int) solPos[1];
            g2.setColor(new Color(255, 240, 170, 70));
            g2.fillOval(sx - 65, sy - 65, 130, 130);
            g2.setColor(new Color(255, 250, 210, 210));
            g2.fillOval(sx - 28, sy - 28, 56, 56);
        }
    }

    private void construirColiseoPlusUltraConSnapshot(List<Poligono3D> lista, EstadoCamaraSnapshot snap) {
        int seg = coliseo.segmentosMuro;
        double r = coliseo.radioArena;
        double h = coliseo.alturaMuro;
        double tGlobal = snap.tiempo;

        double[] radios = {0.0, 3.2, 5.5, 11.5, 17.5, r};
        for (int anillo = 0; anillo < radios.length - 1; anillo++) {
            double rIn = radios[anillo];
            double rOut = radios[anillo + 1];

            for (int i = 0; i < seg; i++) {
                double a1 = (2 * Math.PI / seg) * i;
                double a2 = (2 * Math.PI / seg) * (i + 1);

                double ix1 = Math.cos(a1) * rIn, iz1 = Math.sin(a1) * rIn;
                double ix2 = Math.cos(a2) * rIn, iz2 = Math.sin(a2) * rIn;
                double ox1 = Math.cos(a1) * rOut, oz1 = Math.sin(a1) * rOut;
                double ox2 = Math.cos(a2) * rOut, oz2 = Math.sin(a2) * rOut;

                Color colorArena;
                Paint texActual = texturaArena;
                if (anillo == 0) {
                    colorArena = (i % 2 == 0) ? new Color(158, 44, 42) : new Color(228, 216, 192);
                    texActual = texturaPiedraMuro;
                } else if (anillo == 1) {
                    colorArena = (i % 3 == 0) ? new Color(212, 174, 78) : new Color(226, 198, 146);
                    texActual = texturaPiedraMuro;
                } else if (anillo == 2) {
                    colorArena = (i % 2 == 0) ? new Color(224, 192, 134) : new Color(216, 184, 126);
                } else if (anillo == 3) {
                    colorArena = (i % 2 == 0) ? new Color(210, 178, 122) : new Color(202, 170, 114);
                } else {
                    colorArena = (i % 2 == 0) ? new Color(196, 164, 110) : new Color(188, 156, 102);
                }

                if (rIn == 0.0) {
                    agregarPoligonoSnap(lista, snap, new double[][]{
                        {0, 0, 0}, {ox1, 0, oz1}, {ox2, 0, oz2}
                    }, colorArena, null, texActual);
                } else {
                    agregarPoligonoSnap(lista, snap, new double[][]{
                        {ix1, 0, iz1}, {ox1, 0, oz1}, {ox2, 0, oz2}, {ix2, 0, iz2}
                    }, colorArena, null, texActual);
                }
            }
        }

        for (int i = 0; i < seg; i++) {
            double a1 = (2 * Math.PI / seg) * i;
            double a2 = (2 * Math.PI / seg) * (i + 1);
            Color colBordeMedallon = (i % 2 == 0) ? new Color(172, 142, 98) : new Color(156, 126, 84);
            agregarPoligonoSnap(lista, snap, new double[][]{
                {Math.cos(a1) * 5.30, 0.02, Math.sin(a1) * 5.30},
                {Math.cos(a1) * 5.75, 0.02, Math.sin(a1) * 5.75},
                {Math.cos(a2) * 5.75, 0.02, Math.sin(a2) * 5.75},
                {Math.cos(a2) * 5.30, 0.02, Math.sin(a2) * 5.30}
            }, colBordeMedallon, new Color(115, 92, 62), texturaPiedraMuro);
        }

        double[][] posRejillas = {{9.2, 0.0}, {-9.2, 0.0}, {0.0, 9.2}, {0.0, -9.2}};
        for (double[] rej : posRejillas) {
            double rx = rej[0], rz = rej[1];
            agregarPoligonoSnap(lista, snap, new double[][]{
                {rx - 1.15, 0.015, rz - 1.15}, {rx + 1.15, 0.015, rz - 1.15},
                {rx + 1.15, 0.015, rz + 1.15}, {rx - 1.15, 0.015, rz + 1.15}
            }, new Color(138, 126, 110), new Color(85, 75, 65), texturaPiedraMuro);

            agregarPoligonoSnap(lista, snap, new double[][]{
                {rx - 0.88, 0.022, rz - 0.88}, {rx + 0.88, 0.022, rz - 0.88},
                {rx + 0.88, 0.022, rz + 0.88}, {rx - 0.88, 0.022, rz + 0.88}
            }, new Color(28, 24, 22), new Color(75, 78, 84), null);

            for (int b = -2; b <= 2; b++) {
                double off = b * 0.32;
                agregarPoligonoSnap(lista, snap, new double[][]{
                    {rx + off - 0.04, 0.03, rz - 0.86}, {rx + off + 0.04, 0.03, rz - 0.86},
                    {rx + off + 0.04, 0.03, rz + 0.86}, {rx + off - 0.04, 0.03, rz + 0.86}
                }, new Color(88, 94, 102), null, null);
                agregarPoligonoSnap(lista, snap, new double[][]{
                    {rx - 0.86, 0.03, rz + off - 0.04}, {rx + 0.86, 0.03, rz + off - 0.04},
                    {rx + 0.86, 0.03, rz + off + 0.04}, {rx - 0.86, 0.03, rz + off + 0.04}
                }, new Color(78, 84, 92), null, null);
            }
        }

        for (int p = 0; p < 28; p++) {
            double angP = p * 2.39996;
            double radP = 6.5 + (p % 7) * 2.1;
            double px = Math.cos(angP) * radP;
            double pz = Math.sin(angP) * radP;
            construirDiscoSueloSnap(lista, snap, px, pz, 0.22 + (p % 3) * 0.09, 6, new Color(162, 134, 88, 120));
        }

        for (int i = 0; i < seg; i++) {
            double a1 = (2 * Math.PI / seg) * i;
            double a2 = (2 * Math.PI / seg) * (i + 1);
            double aMid = (a1 + a2) * 0.5;

            double x1 = Math.cos(a1) * r, z1 = Math.sin(a1) * r;
            double x2 = Math.cos(a2) * r, z2 = Math.sin(a2) * r;

            double rSombra = r - 1.35;
            agregarPoligonoSnap(lista, snap, new double[][]{
                {x1, 0.018, z1}, {x2, 0.018, z2},
                {Math.cos(a2) * rSombra, 0.018, Math.sin(a2) * rSombra},
                {Math.cos(a1) * rSombra, 0.018, Math.sin(a1) * rSombra}
            }, new Color(0, 0, 0, 42), null, null);

            Color colorPiedra = (i % 2 == 0) ? new Color(188, 172, 146) : new Color(174, 158, 132);
            agregarPoligonoSnap(lista, snap, new double[][]{
                {x1, 0, z1}, {x2, 0, z2}, {x2, h, z2}, {x1, h, z1}
            }, colorPiedra, colorPiedra.darker(), texturaPiedraMuro);

            double rZocalo = r - 0.16;
            agregarPoligonoSnap(lista, snap, new double[][]{
                {Math.cos(a1) * rZocalo, 0, Math.sin(a1) * rZocalo},
                {Math.cos(a2) * rZocalo, 0, Math.sin(a2) * rZocalo},
                {Math.cos(a2) * rZocalo, 0.65, Math.sin(a2) * rZocalo},
                {Math.cos(a1) * rZocalo, 0.65, Math.sin(a1) * rZocalo}
            }, new Color(156, 142, 120), new Color(115, 102, 85), texturaPiedraMuro);

            double pxPil = Math.cos(a1) * (r - 0.22);
            double pzPil = Math.sin(a1) * (r - 0.22);
            construirCajaSnap(lista, snap, pxPil, h * 0.5, pzPil, 0.52, h, 0.52, a1, new Color(176, 162, 138), texturaPiedraMuro);
            construirCajaSnap(lista, snap, pxPil, h + 0.12, pzPil, 0.66, 0.34, 0.66, a1, new Color(196, 182, 156), texturaPiedraMuro);

            double am1 = a1 + (a2 - a1) * 0.18;
            double am2 = a1 + (a2 - a1) * 0.44;
            double am3 = a1 + (a2 - a1) * 0.56;
            double am4 = a1 + (a2 - a1) * 0.82;
            agregarPoligonoSnap(lista, snap, new double[][]{
                {Math.cos(am1) * r, h, Math.sin(am1) * r},
                {Math.cos(am2) * r, h, Math.sin(am2) * r},
                {Math.cos(am2) * r, h + 0.72, Math.sin(am2) * r},
                {Math.cos(am1) * r, h + 0.72, Math.sin(am1) * r}
            }, colorPiedra.brighter(), colorPiedra.darker(), texturaPiedraMuro);
            agregarPoligonoSnap(lista, snap, new double[][]{
                {Math.cos(am3) * r, h, Math.sin(am3) * r},
                {Math.cos(am4) * r, h, Math.sin(am4) * r},
                {Math.cos(am4) * r, h + 0.72, Math.sin(am4) * r},
                {Math.cos(am3) * r, h + 0.72, Math.sin(am3) * r}
            }, colorPiedra.brighter(), colorPiedra.darker(), texturaPiedraMuro);

            if (i % 3 == 0) {
                double p1 = a1 + (a2 - a1) * 0.22;
                double p2 = a1 + (a2 - a1) * 0.78;
                double pIn1 = a1 + (a2 - a1) * 0.28;
                double pIn2 = a1 + (a2 - a1) * 0.72;
                double rMarco = r - 0.14;
                double rFondo = r - 0.08;

                agregarPoligonoSnap(lista, snap, new double[][]{
                    {Math.cos(p1) * rMarco, 0, Math.sin(p1) * rMarco},
                    {Math.cos(p2) * rMarco, 0, Math.sin(p2) * rMarco},
                    {Math.cos(p2) * rMarco, 3.65, Math.sin(p2) * rMarco},
                    {Math.cos(p1) * rMarco, 3.65, Math.sin(p1) * rMarco}
                }, new Color(154, 140, 118), new Color(98, 86, 70), texturaPiedraMuro);

                agregarPoligonoSnap(lista, snap, new double[][]{
                    {Math.cos(pIn1) * (rFondo - 0.07), 0, Math.sin(pIn1) * (rFondo - 0.07)},
                    {Math.cos(pIn2) * (rFondo - 0.07), 0, Math.sin(pIn2) * (rFondo - 0.07)},
                    {Math.cos(pIn2) * (rFondo - 0.07), 3.32, Math.sin(pIn2) * (rFondo - 0.07)},
                    {Math.cos(pIn1) * (rFondo - 0.07), 3.32, Math.sin(pIn1) * (rFondo - 0.07)}
                }, new Color(34, 28, 25), new Color(85, 72, 60), null);

                double pClave1 = aMid - 0.022;
                double pClave2 = aMid + 0.022;
                agregarPoligonoSnap(lista, snap, new double[][]{
                    {Math.cos(pClave1) * (rMarco - 0.05), 3.28, Math.sin(pClave1) * (rMarco - 0.05)},
                    {Math.cos(pClave2) * (rMarco - 0.05), 3.28, Math.sin(pClave2) * (rMarco - 0.05)},
                    {Math.cos(pClave2) * (rMarco - 0.05), 3.74, Math.sin(pClave2) * (rMarco - 0.05)},
                    {Math.cos(pClave1) * (rMarco - 0.05), 3.74, Math.sin(pClave1) * (rMarco - 0.05)}
                }, new Color(212, 174, 72), new Color(145, 112, 42), null);

                double rReja = rMarco - 0.03;
                for (int b = 1; b <= 4; b++) {
                    double tBar = (double) b / 5.0;
                    double aBar = pIn1 + (pIn2 - pIn1) * tBar;
                    agregarPoligonoSnap(lista, snap, new double[][]{
                        {Math.cos(aBar - 0.005) * rReja, 1.35, Math.sin(aBar - 0.005) * rReja},
                        {Math.cos(aBar + 0.005) * rReja, 1.35, Math.sin(aBar + 0.005) * rReja},
                        {Math.cos(aBar + 0.005) * rReja, 3.30, Math.sin(aBar + 0.005) * rReja},
                        {Math.cos(aBar - 0.005) * rReja, 3.30, Math.sin(aBar - 0.005) * rReja}
                    }, new Color(68, 72, 78), null, null);
                }
                for (double hBar : new double[]{1.65, 2.35, 3.00}) {
                    agregarPoligonoSnap(lista, snap, new double[][]{
                        {Math.cos(pIn1) * rReja, hBar, Math.sin(pIn1) * rReja},
                        {Math.cos(pIn2) * rReja, hBar, Math.sin(pIn2) * rReja},
                        {Math.cos(pIn2) * rReja, hBar + 0.09, Math.sin(pIn2) * rReja},
                        {Math.cos(pIn1) * rReja, hBar + 0.09, Math.sin(pIn1) * rReja}
                    }, new Color(58, 62, 68), null, null);
                }

                for (double aPeb : new double[]{p1 - 0.02, p2 + 0.02}) {
                    double bx = Math.cos(aPeb) * (r - 0.65);
                    double bz = Math.sin(aPeb) * (r - 0.65);
                    double llama = 0.22 + Math.sin(tGlobal * 11.0 + i) * 0.06;
                    construirCajaSnap(lista, snap, bx, 0.55, bz, 0.42, 1.10, 0.42, aPeb, new Color(92, 78, 56), null);
                    construirCajaSnap(lista, snap, bx, 1.18, bz, 0.56, 0.24, 0.56, aPeb, new Color(175, 138, 62), null);
                    construirCajaSnap(lista, snap, bx, 1.44 + llama * 0.3, bz, 0.34, 0.44 + llama, 0.34, aPeb, new Color(255, 130, 35), null);
                    construirCajaSnap(lista, snap, bx, 1.40 + llama * 0.2, bz, 0.18, 0.28 + llama * 0.6, 0.18, aPeb, new Color(255, 235, 120), null);
                }
            } else {
                double rEsc = r - 0.18;
                double ex = Math.cos(aMid) * rEsc;
                double ez = Math.sin(aMid) * rEsc;
                construirCajaSnap(lista, snap, ex, 2.35, ez, 0.16, 1.05, 0.85, aMid, new Color(148, 36, 34), texturaMadera);
                construirCajaSnap(lista, snap, Math.cos(aMid) * (rEsc - 0.09), 2.35, Math.sin(aMid) * (rEsc - 0.09), 0.12, 0.28, 0.28, aMid, new Color(205, 175, 80), null);
            }

            if (i % 2 == 1) {
                double rBan = r - 0.22;
                double b1 = aMid - 0.048;
                double b2 = aMid + 0.048;
                double viento = Math.sin(tGlobal * 3.0 + i) * 0.35;
                double rAbajo = rBan - 0.28 - Math.abs(viento) * 0.32;

                construirCajaSnap(lista, snap, Math.cos(aMid) * rBan, h - 0.25, Math.sin(aMid) * rBan, 0.14, 0.14, 2.35, aMid, new Color(215, 175, 65), null);

                agregarPoligonoSnap(lista, snap, new double[][]{
                    {Math.cos(b1) * rBan, h - 0.3, Math.sin(b1) * rBan},
                    {Math.cos(b2) * rBan, h - 0.3, Math.sin(b2) * rBan},
                    {Math.cos(b2) * rAbajo, h - 2.95, Math.sin(b2) * rAbajo},
                    {Math.cos(b1) * rAbajo, h - 2.95, Math.sin(b1) * rAbajo}
                }, new Color(168, 30, 30), new Color(225, 185, 65), texturaTelaEstandarte);

                double bm1 = aMid - 0.013;
                double bm2 = aMid + 0.013;
                agregarPoligonoSnap(lista, snap, new double[][]{
                    {Math.cos(bm1) * (rBan - 0.02), h - 0.42, Math.sin(bm1) * (rBan - 0.02)},
                    {Math.cos(bm2) * (rBan - 0.02), h - 0.42, Math.sin(bm2) * (rBan - 0.02)},
                    {Math.cos(bm2) * (rAbajo - 0.02), h - 2.82, Math.sin(bm2) * (rAbajo - 0.02)},
                    {Math.cos(bm1) * (rAbajo - 0.02), h - 2.82, Math.sin(bm1) * (rAbajo - 0.02)}
                }, new Color(235, 190, 62), null, null);

                double rPunta = rAbajo - 0.08;
                agregarPoligonoSnap(lista, snap, new double[][]{
                    {Math.cos(b1) * rAbajo, h - 2.95, Math.sin(b1) * rAbajo},
                    {Math.cos(b2) * rAbajo, h - 2.95, Math.sin(b2) * rAbajo},
                    {Math.cos(aMid) * rPunta, h - 3.55, Math.sin(aMid) * rPunta}
                }, new Color(152, 24, 24), new Color(225, 185, 65), texturaTelaEstandarte);
            }

            if (i % 2 == 0) {
                double rAnt = r - 0.38;
                double ax = Math.cos(aMid) * rAnt;
                double az = Math.sin(aMid) * rAnt;
                double parpadeo = 0.25 + Math.sin(tGlobal * 12.0 + i * 2.1) * 0.08;
                construirCajaSnap(lista, snap, ax, 3.65, az, 0.26, 0.36, 0.26, aMid, new Color(68, 62, 58), null);
                construirCajaSnap(lista, snap, ax, 3.98 + parpadeo * 0.3, az, 0.26, 0.44 + parpadeo, 0.26, aMid, new Color(255, 135, 35), null);
                construirCajaSnap(lista, snap, ax, 3.94 + parpadeo * 0.2, az, 0.14, 0.26 + parpadeo * 0.5, 0.14, aMid, new Color(255, 240, 140), null);
            }

            double rGrada1 = r + 3.2, hGrada1 = h + 2.4;
            double rGrada2 = r + 6.5, hGrada2 = h + 5.2;
            double rGrada3 = r + 9.8, hGrada3 = h + 8.0;

            agregarPoligonoSnap(lista, snap, new double[][]{
                {x1, h, z1}, {x2, h, z2},
                {Math.cos(a2) * rGrada1, hGrada1, Math.sin(a2) * rGrada1},
                {Math.cos(a1) * rGrada1, hGrada1, Math.sin(a1) * rGrada1}
            }, new Color(154, 138, 116), new Color(125, 110, 92), texturaPiedraMuro);

            agregarPoligonoSnap(lista, snap, new double[][]{
                {Math.cos(a1) * rGrada1, hGrada1, Math.sin(a1) * rGrada1},
                {Math.cos(a2) * rGrada1, hGrada1, Math.sin(a2) * rGrada1},
                {Math.cos(a2) * rGrada2, hGrada2, Math.sin(a2) * rGrada2},
                {Math.cos(a1) * rGrada2, hGrada2, Math.sin(a1) * rGrada2}
            }, new Color(140, 124, 104), new Color(115, 100, 82), texturaPiedraMuro);

            agregarPoligonoSnap(lista, snap, new double[][]{
                {Math.cos(a1) * rGrada2, hGrada2, Math.sin(a1) * rGrada2},
                {Math.cos(a2) * rGrada2, hGrada2, Math.sin(a2) * rGrada2},
                {Math.cos(a2) * rGrada3, hGrada3, Math.sin(a2) * rGrada3},
                {Math.cos(a1) * rGrada3, hGrada3, Math.sin(a1) * rGrada3}
            }, new Color(128, 112, 94), new Color(102, 88, 72), texturaPiedraMuro);

            double mx = Math.cos(a1) * (rGrada3 - 0.3);
            double mz = Math.sin(a1) * (rGrada3 - 0.3);
            construirCajaSnap(lista, snap, mx, hGrada3 + 1.6, mz, 0.24, 3.2, 0.24, a1, new Color(102, 68, 38), texturaMadera);

            if (i % 2 == 0) {
                double rToldoIn = rGrada2 + 0.8;
                double ondaToldo = Math.sin(tGlobal * 2.2 + i) * 0.25;
                agregarPoligonoSnap(lista, snap, new double[][]{
                    {Math.cos(a1) * rGrada3, hGrada3 + 2.9, Math.sin(a1) * rGrada3},
                    {Math.cos(a2) * rGrada3, hGrada3 + 2.9, Math.sin(a2) * rGrada3},
                    {Math.cos(a2) * rToldoIn, hGrada3 + 2.2 + ondaToldo, Math.sin(a2) * rToldoIn},
                    {Math.cos(a1) * rToldoIn, hGrada3 + 2.2 + ondaToldo, Math.sin(a1) * rToldoIn}
                }, new Color(228, 212, 178, 220), new Color(175, 45, 42), texturaTelaEstandarte);
            }

            if (i == 17 || i == 18) {
                double rPalco = r + 1.6;
                double pxP = Math.cos(aMid) * rPalco;
                double pzP = Math.sin(aMid) * rPalco;
                construirCajaSnap(lista, snap, pxP, h + 0.9, pzP, 3.2, 1.8, 2.4, aMid, new Color(218, 206, 184), texturaMarmolColumna);
                construirCajaSnap(lista, snap, pxP, h + 1.9, pzP - 0.9, 3.3, 0.35, 0.25, aMid, new Color(225, 185, 68), null);
                construirCajaSnap(lista, snap, pxP, h + 2.5, pzP, 1.1, 1.3, 0.9, aMid, new Color(212, 172, 58), null);
                construirCajaSnap(lista, snap, pxP, h + 4.3, pzP, 3.6, 0.45, 2.8, aMid, new Color(165, 28, 28), texturaTelaEstandarte);
            } else {
                double salto1 = Math.abs(Math.sin(tGlobal * 4.5 + i * 1.7)) * 0.35;
                Color col1 = (i % 3 == 0) ? new Color(180, 65, 55)
                           : (i % 3 == 1) ? new Color(65, 110, 165)
                           : new Color(215, 180, 95);
                construirCajaSnap(lista, snap, Math.cos(aMid) * (r + 1.8), h + 1.5 + salto1, Math.sin(aMid) * (r + 1.8), 0.55, 0.9, 0.55, aMid, col1, null);

                double salto2 = Math.abs(Math.sin(tGlobal * 5.2 + i * 2.3)) * 0.32;
                Color col2 = (i % 2 == 0) ? new Color(195, 160, 85) : new Color(145, 55, 55);
                construirCajaSnap(lista, snap, Math.cos(aMid) * (r + 4.8), hGrada1 + 1.4 + salto2, Math.sin(aMid) * (r + 4.8), 0.55, 0.9, 0.55, aMid, col2, null);

                double salto3 = Math.abs(Math.sin(tGlobal * 4.8 + i * 3.1)) * 0.28;
                Color col3 = (i % 3 == 0) ? new Color(85, 125, 175) : new Color(210, 195, 165);
                construirCajaSnap(lista, snap, Math.cos(aMid) * (r + 8.0), hGrada2 + 1.4 + salto3, Math.sin(aMid) * (r + 8.0), 0.55, 0.9, 0.55, aMid, col3, null);
            }
        }

        for (Coliseo.Columna col : coliseo.columnas) {
            construirDiscoSueloSnap(lista, snap, col.x + 0.55, col.z + 0.55, col.radio * 1.48, 12, new Color(0, 0, 0, 62));
            construirCajaSnap(lista, snap, col.x, 0.22, col.z, col.radio * 2.15, 0.44, col.radio * 2.15, 0, new Color(162, 150, 132), texturaPiedraMuro);
            construirCajaSnap(lista, snap, col.x, 0.62, col.z, col.radio * 1.85, 0.36, col.radio * 1.85, 0, new Color(182, 170, 150), texturaPiedraMuro);
            construirCajaSnap(lista, snap, col.x, col.altura / 2 + 0.2, col.z, col.radio * 1.45, col.altura - 0.85, col.radio * 1.45, 0, new Color(214, 204, 186), texturaMarmolColumna);
            construirCajaSnap(lista, snap, col.x, col.altura * 0.52, col.z, col.radio * 1.56, 0.22, col.radio * 1.56, 0, new Color(195, 158, 68), null);
            construirCajaSnap(lista, snap, col.x, col.altura - 0.22, col.z, col.radio * 1.85, 0.36, col.radio * 1.85, 0, new Color(192, 180, 160), texturaPiedraMuro);
            construirCajaSnap(lista, snap, col.x, col.altura + 0.08, col.z, col.radio * 2.15, 0.32, col.radio * 2.15, 0, new Color(212, 198, 174), texturaMarmolColumna);
            construirCajaSnap(lista, snap, col.x, col.altura + 0.34, col.z, col.radio * 1.65, 0.22, col.radio * 1.65, 0, new Color(224, 182, 68), null);
        }
    }

    private void construirColiseo3D(List<Poligono3D> lista) {
        int seg = coliseo.segmentosMuro;
        double r = coliseo.radioArena;
        double h = coliseo.alturaMuro;

        if (calidadGrafica == CalidadGrafica.PATATA) {
            for (int i = 0; i < seg; i++) {
                double a1 = (2 * Math.PI / seg) * i;
                double a2 = (2 * Math.PI / seg) * (i + 1);
                Color colorArena = (i % 2 == 0) ? new Color(220, 190, 132) : new Color(212, 182, 124);
                agregarPoligono(lista, new double[][]{
                    {0, 0, 0},
                    {Math.cos(a1) * r, 0, Math.sin(a1) * r},
                    {Math.cos(a2) * r, 0, Math.sin(a2) * r}
                }, colorArena, null);
            }

            for (int i = 0; i < seg; i++) {
                double a1 = (2 * Math.PI / seg) * i;
                double a2 = (2 * Math.PI / seg) * (i + 1);
                double aMid = (a1 + a2) * 0.5;

                double x1 = Math.cos(a1) * r, z1 = Math.sin(a1) * r;
                double x2 = Math.cos(a2) * r, z2 = Math.sin(a2) * r;

                Color colorPiedra = (i % 2 == 0) ? new Color(186, 170, 144) : new Color(172, 156, 130);
                agregarPoligono(lista, new double[][]{
                    {x1, 0, z1}, {x2, 0, z2}, {x2, h, z2}, {x1, h, z1}
                }, colorPiedra, null);

                if (i % 3 == 0) {
                    double p1 = a1 + (a2 - a1) * 0.25;
                    double p2 = a1 + (a2 - a1) * 0.75;
                    double rArco = r - 0.12;
                    agregarPoligono(lista, new double[][]{
                        {Math.cos(p1) * rArco, 0, Math.sin(p1) * rArco},
                        {Math.cos(p2) * rArco, 0, Math.sin(p2) * rArco},
                        {Math.cos(p2) * rArco, 3.3, Math.sin(p2) * rArco},
                        {Math.cos(p1) * rArco, 3.3, Math.sin(p1) * rArco}
                    }, new Color(48, 40, 35), null);
                } else if (i % 2 == 1) {
                    double rBan = r - 0.2;
                    double b1 = aMid - 0.045;
                    double b2 = aMid + 0.045;
                    agregarPoligono(lista, new double[][]{
                        {Math.cos(b1) * rBan, h - 0.3, Math.sin(b1) * rBan},
                        {Math.cos(b2) * rBan, h - 0.3, Math.sin(b2) * rBan},
                        {Math.cos(b2) * (rBan - 0.25), h - 2.9, Math.sin(b2) * (rBan - 0.25)},
                        {Math.cos(b1) * (rBan - 0.25), h - 2.9, Math.sin(b1) * (rBan - 0.25)}
                    }, new Color(165, 32, 32), null);
                }

                double rGrada = r + 4.5;
                double hGrada = h + 3.2;
                agregarPoligono(lista, new double[][]{
                    {x1, h, z1}, {x2, h, z2},
                    {Math.cos(a2) * rGrada, hGrada, Math.sin(a2) * rGrada},
                    {Math.cos(a1) * rGrada, hGrada, Math.sin(a1) * rGrada}
                }, new Color(145, 130, 108), null);
            }

            for (Coliseo.Columna col : coliseo.columnas) {
                construirCajaMundo(lista, col.x, col.altura / 2, col.z, col.radio * 1.5, col.altura, col.radio * 1.5, 0, new Color(196, 184, 164));
            }
            return;
        }

        double[] radios = {0.0, 5.5, 15.0, r};
        for (int anillo = 0; anillo < radios.length - 1; anillo++) {
            double rIn = radios[anillo];
            double rOut = radios[anillo + 1];

            for (int i = 0; i < seg; i++) {
                double a1 = (2 * Math.PI / seg) * i;
                double a2 = (2 * Math.PI / seg) * (i + 1);

                double ix1 = Math.cos(a1) * rIn, iz1 = Math.sin(a1) * rIn;
                double ix2 = Math.cos(a2) * rIn, iz2 = Math.sin(a2) * rIn;
                double ox1 = Math.cos(a1) * rOut, oz1 = Math.sin(a1) * rOut;
                double ox2 = Math.cos(a2) * rOut, oz2 = Math.sin(a2) * rOut;

                Color colorArena;
                if (anillo == 0) {
                    colorArena = (i % 2 == 0) ? new Color(232, 203, 148) : new Color(226, 196, 140);
                } else if (anillo == 1) {
                    colorArena = (i % 2 == 0) ? new Color(218, 186, 128) : new Color(210, 178, 120);
                } else {
                    colorArena = (i % 2 == 0) ? new Color(204, 172, 116) : new Color(196, 164, 110);
                }

                if (rIn == 0.0) {
                    agregarPoligono(lista, new double[][]{
                        {0, 0, 0}, {ox1, 0, oz1}, {ox2, 0, oz2}
                    }, colorArena, null);
                } else {
                    agregarPoligono(lista, new double[][]{
                        {ix1, 0, iz1}, {ox1, 0, oz1}, {ox2, 0, oz2}, {ix2, 0, iz2}
                    }, colorArena, null);
                }
            }
        }

        for (int i = 0; i < seg; i++) {
            double a1 = (2 * Math.PI / seg) * i;
            double a2 = (2 * Math.PI / seg) * (i + 1);
            agregarPoligono(lista, new double[][]{
                {Math.cos(a1) * 5.25, 0.02, Math.sin(a1) * 5.25},
                {Math.cos(a1) * 5.65, 0.02, Math.sin(a1) * 5.65},
                {Math.cos(a2) * 5.65, 0.02, Math.sin(a2) * 5.65},
                {Math.cos(a2) * 5.25, 0.02, Math.sin(a2) * 5.25}
            }, new Color(175, 140, 95), null);
        }

        for (int i = 0; i < seg; i++) {
            double a1 = (2 * Math.PI / seg) * i;
            double a2 = (2 * Math.PI / seg) * (i + 1);
            double aMid = (a1 + a2) * 0.5;

            double x1 = Math.cos(a1) * r, z1 = Math.sin(a1) * r;
            double x2 = Math.cos(a2) * r, z2 = Math.sin(a2) * r;

            Color colorPiedra = (i % 2 == 0) ? new Color(186, 170, 144) : new Color(172, 156, 130);
            agregarPoligono(lista, new double[][]{
                {x1, 0, z1}, {x2, 0, z2}, {x2, h, z2}, {x1, h, z1}
            }, colorPiedra, colorPiedra.darker());

            if (i % 3 == 0) {
                double p1 = a1 + (a2 - a1) * 0.25;
                double p2 = a1 + (a2 - a1) * 0.75;
                double rArco = r - 0.12;
                agregarPoligono(lista, new double[][]{
                    {Math.cos(p1) * rArco, 0, Math.sin(p1) * rArco},
                    {Math.cos(p2) * rArco, 0, Math.sin(p2) * rArco},
                    {Math.cos(p2) * rArco, 3.3, Math.sin(p2) * rArco},
                    {Math.cos(p1) * rArco, 3.3, Math.sin(p1) * rArco}
                }, new Color(48, 40, 35), new Color(110, 95, 78));
            } else if (i % 2 == 1) {
                double rBan = r - 0.2;
                double b1 = aMid - 0.045;
                double b2 = aMid + 0.045;
                double viento = Math.sin(tiempoGlobal * 3.0 + i) * 0.35;
                double rAbajo = rBan - 0.25 - Math.abs(viento) * 0.3;

                agregarPoligono(lista, new double[][]{
                    {Math.cos(b1) * rBan, h - 0.3, Math.sin(b1) * rBan},
                    {Math.cos(b2) * rBan, h - 0.3, Math.sin(b2) * rBan},
                    {Math.cos(b2) * rAbajo, h - 2.9, Math.sin(b2) * rAbajo},
                    {Math.cos(b1) * rAbajo, h - 2.9, Math.sin(b1) * rAbajo}
                }, new Color(165, 32, 32), new Color(215, 175, 60));
            }

            double rGrada1 = r + 3.2;
            double hGrada1 = h + 2.4;
            agregarPoligono(lista, new double[][]{
                {x1, h, z1}, {x2, h, z2},
                {Math.cos(a2) * rGrada1, hGrada1, Math.sin(a2) * rGrada1},
                {Math.cos(a1) * rGrada1, hGrada1, Math.sin(a1) * rGrada1}
            }, new Color(152, 136, 114), new Color(125, 110, 92));

            double rGrada2 = r + 6.5;
            double hGrada2 = h + 5.2;
            agregarPoligono(lista, new double[][]{
                {Math.cos(a1) * rGrada1, hGrada1, Math.sin(a1) * rGrada1},
                {Math.cos(a2) * rGrada1, hGrada1, Math.sin(a2) * rGrada1},
                {Math.cos(a2) * rGrada2, hGrada2, Math.sin(a2) * rGrada2},
                {Math.cos(a1) * rGrada2, hGrada2, Math.sin(a1) * rGrada2}
            }, new Color(138, 122, 102), new Color(115, 100, 82));

            double salto1 = Math.abs(Math.sin(tiempoGlobal * 4.5 + i * 1.7)) * 0.35;
            double rEsp = r + 1.8;
            double ex = Math.cos(aMid) * rEsp;
            double ez = Math.sin(aMid) * rEsp;
            Color colorTunica = (i % 3 == 0) ? new Color(180, 65, 55)
                              : (i % 3 == 1) ? new Color(65, 110, 165)
                              : new Color(215, 180, 95);
            construirCajaMundo(lista, ex, h + 1.5 + salto1, ez, 0.55, 0.9, 0.55, aMid, colorTunica);
        }

        for (Coliseo.Columna col : coliseo.columnas) {
            construirDiscoSuelo(lista, col.x + 0.4, col.z + 0.4, col.radio * 1.35, 8, new Color(0, 0, 0, 55));
            construirCajaMundo(lista, col.x, 0.35, col.z, col.radio * 1.9, 0.7, col.radio * 1.9, 0, new Color(172, 160, 142));
            construirCajaMundo(lista, col.x, col.altura / 2 + 0.2, col.z, col.radio * 1.45, col.altura - 0.8, col.radio * 1.45, 0, new Color(202, 190, 170));
            construirCajaMundo(lista, col.x, col.altura - 0.1, col.z, col.radio * 2.0, 0.6, col.radio * 2.0, 0, new Color(182, 170, 150));
        }
    }

    public void dibujarEstelaCorte3D(List<Poligono3D> lista, double x, double y, double z,
                                     double rot, double radio, double progreso, Color color) {
        int segmentos = (calidadGrafica == CalidadGrafica.PATATA) ? 3
                      : (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 9 : 6;
        double angInicio = rot + 1.1;
        double angFin = rot + 1.1 - Math.min(1.0, progreso * 1.4) * 2.2;
        int alpha = Math.max(0, (int) (color.getAlpha() * (1.0 - progreso)));
        Color colFade = new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);

        for (int i = 0; i < segmentos; i++) {
            double t1 = (double) i / segmentos;
            double t2 = (double) (i + 1) / segmentos;
            double a1 = angInicio + (angFin - angInicio) * t1;
            double a2 = angInicio + (angFin - angInicio) * t2;

            double rIn = radio * 0.55;
            agregarPoligono(lista, new double[][]{
                {x + Math.sin(a1) * rIn, y, z + Math.cos(a1) * rIn},
                {x + Math.sin(a1) * radio, y + 0.08, z + Math.cos(a1) * radio},
                {x + Math.sin(a2) * radio, y + 0.08, z + Math.cos(a2) * radio},
                {x + Math.sin(a2) * rIn, y, z + Math.cos(a2) * rIn}
            }, colFade, null);
        }
    }

    private void construirOndas3D(List<Poligono3D> lista) {
        int segs = (calidadGrafica == CalidadGrafica.PATATA) ? 10
                 : (calidadGrafica == CalidadGrafica.PLUS_ULTRA) ? 24 : 16;

        for (OndaChoque o : ondas) {
            int alpha = Math.max(0, (int) (190 * (o.vida / o.vidaMax)));
            Color col = new Color(o.color.getRed(), o.color.getGreen(), o.color.getBlue(), alpha);
            double rIn = Math.max(0.1, o.radio - 0.35);
            for (int i = 0; i < segs; i++) {
                double a1 = (2 * Math.PI / segs) * i;
                double a2 = (2 * Math.PI / segs) * (i + 1);
                agregarPoligono(lista, new double[][]{
                    {o.x + Math.cos(a1) * rIn, 0.05, o.z + Math.sin(a1) * rIn},
                    {o.x + Math.cos(a1) * o.radio, 0.05, o.z + Math.sin(a1) * o.radio},
                    {o.x + Math.cos(a2) * o.radio, 0.05, o.z + Math.sin(a2) * o.radio},
                    {o.x + Math.cos(a2) * rIn, 0.05, o.z + Math.sin(a2) * rIn}
                }, col, null);

                if (calidadGrafica == CalidadGrafica.PLUS_ULTRA && o.radio > 1.2) {
                    double r2Out = o.radio * 0.68;
                    double r2In = Math.max(0.08, r2Out - 0.22);
                    Color colSec = new Color(o.color.getRed(), o.color.getGreen(), o.color.getBlue(), alpha / 2);
                    agregarPoligono(lista, new double[][]{
                        {o.x + Math.cos(a1) * r2In, 0.06, o.z + Math.sin(a1) * r2In},
                        {o.x + Math.cos(a1) * r2Out, 0.06, o.z + Math.sin(a1) * r2Out},
                        {o.x + Math.cos(a2) * r2Out, 0.06, o.z + Math.sin(a2) * r2Out},
                        {o.x + Math.cos(a2) * r2In, 0.06, o.z + Math.sin(a2) * r2In}
                    }, colSec, null);
                }
            }
        }
    }

    private void construirParticulas3D(List<Poligono3D> lista) {
        for (Particula p : particulas) {
            double[] cam = aEspacioCamara(p.x, p.y, p.z);
            if (cam[2] <= Z_NEAR) continue;

            double sx = ANCHO / 2.0 + (cam[0] * FOV) / cam[2];
            double sy = ALTO / 2.0 - (cam[1] * FOV) / cam[2];
            int rPix = Math.max(2, (int) ((p.tamano * FOV) / cam[2]));

            Polygon poly = new Polygon();
            poly.addPoint((int) sx - rPix, (int) sy - rPix);
            poly.addPoint((int) sx + rPix, (int) sy - rPix);
            poly.addPoint((int) sx + rPix, (int) sy + rPix);
            poly.addPoint((int) sx - rPix, (int) sy + rPix);

            if (calidadGrafica == CalidadGrafica.PATATA) {
                lista.add(new Poligono3D(poly, p.color, null, cam[2]));
            } else {
                int alpha = Math.max(0, (int) (p.color.getAlpha() * (p.vida / p.vidaMax)));
                Color colFade = new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(), alpha);
                lista.add(new Poligono3D(poly, colFade, null, cam[2]));
            }
        }
    }

    public void construirDiscoSuelo(List<Poligono3D> lista, double cx, double cz, double radio, int lados, Color color) {
        if (calidadGrafica == CalidadGrafica.PATATA) {
            if (color.getRed() == 0 && color.getGreen() == 0 && color.getBlue() == 0) {
                return;
            }
            lados = Math.min(lados, 10);
        } else if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            lados = (int) (lados * 1.5);
        }

        double[][] pts = new double[lados][3];
        for (int i = 0; i < lados; i++) {
            double a = (2 * Math.PI / lados) * i;
            pts[i][0] = cx + Math.cos(a) * radio;
            pts[i][1] = 0.03;
            pts[i][2] = cz + Math.sin(a) * radio;
        }
        agregarPoligono(lista, pts, color, null);
    }

    private void construirDiscoSueloSnap(List<Poligono3D> lista, EstadoCamaraSnapshot snap,
                                         double cx, double cz, double radio, int lados, Color color) {
        double[][] pts = new double[lados][3];
        for (int i = 0; i < lados; i++) {
            double a = (2 * Math.PI / lados) * i;
            pts[i][0] = cx + Math.cos(a) * radio;
            pts[i][1] = 0.025;
            pts[i][2] = cz + Math.sin(a) * radio;
        }
        agregarPoligonoSnap(lista, snap, pts, color, null, null);
    }

    public void construirParteArticulada(List<Poligono3D> lista,
                                         double kx, double ky, double kz, double rotY,
                                         double pivX, double pivY, double pivZ,
                                         double pitchX, double rollZ, double extraYaw,
                                         double offX, double offY, double offZ,
                                         double ancho, double alto, double profundo, Color color) {
        double hw = ancho / 2, hh = alto / 2, hd = profundo / 2;
        double[][] local = {
            {-hw, -hh, -hd}, {hw, -hh, -hd}, {hw, hh, -hd}, {-hw, hh, -hd},
            {-hw, -hh,  hd}, {hw, -hh,  hd}, {hw, hh,  hd}, {-hw, hh,  hd}
        };

        double cosX = Math.cos(pitchX), sinX = Math.sin(pitchX);
        double cosZ = Math.cos(rollZ), sinZ = Math.sin(rollZ);
        double cosLY = Math.cos(extraYaw), sinLY = Math.sin(extraYaw);
        double cosY = Math.cos(rotY), sinY = Math.sin(rotY);

        double[][] mundo = new double[8][3];
        for (int i = 0; i < 8; i++) {
            double px = local[i][0] + offX;
            double py = local[i][1] + offY;
            double pz = local[i][2] + offZ;

            double y1 = py * cosX - pz * sinX;
            double z1 = py * sinX + pz * cosX;
            double x1 = px;

            double x2 = x1 * cosZ - y1 * sinZ;
            double y2 = x1 * sinZ + y1 * cosZ;
            double z2 = z1;

            double x3 = x2 * cosLY + z2 * sinLY;
            double z3 = -x2 * sinLY + z2 * cosLY;
            double y3 = y2;

            double bx = x3 + pivX;
            double by = y3 + pivY;
            double bz = z3 + pivZ;

            mundo[i][0] = kx + bx * cosY + bz * sinY;
            mundo[i][1] = ky + by;
            mundo[i][2] = kz - bx * sinY + bz * cosY;
        }

        agregarCarasCaja(lista, mundo, color);
    }

    private void construirCajaMundo(List<Poligono3D> lista, double cx, double cy, double cz,
                                    double ancho, double alto, double profundo, double rotY, Color color) {
        construirParteArticulada(lista, cx, cy, cz, rotY, 0, 0, 0, 0, 0, 0, 0, 0, 0, ancho, alto, profundo, color);
    }

    private void construirCajaSnap(List<Poligono3D> lista, EstadoCamaraSnapshot snap,
                                   double cx, double cy, double cz,
                                   double ancho, double alto, double profundo,
                                   double rotY, Color color, Paint textura) {
        double hw = ancho / 2, hh = alto / 2, hd = profundo / 2;
        double[][] local = {
            {-hw, -hh, -hd}, {hw, -hh, -hd}, {hw, hh, -hd}, {-hw, hh, -hd},
            {-hw, -hh,  hd}, {hw, -hh,  hd}, {hw, hh,  hd}, {-hw, hh,  hd}
        };

        double cosY = Math.cos(rotY), sinY = Math.sin(rotY);
        double[][] mundo = new double[8][3];
        for (int i = 0; i < 8; i++) {
            double bx = local[i][0];
            double by = local[i][1];
            double bz = local[i][2];
            mundo[i][0] = cx + bx * cosY + bz * sinY;
            mundo[i][1] = cy + by;
            mundo[i][2] = cz - bx * sinY + bz * cosY;
        }

        int[][] caras = {
            {0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7},
            {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}
        };

        for (int i = 0; i < caras.length; i++) {
            int[] c = caras[i];
            Color tono;
            if (i == 4) {
                tono = color.brighter();
            } else if (i == 0) {
                tono = new Color(
                    Math.min(255, color.getRed() + 14),
                    Math.min(255, color.getGreen() + 12),
                    Math.min(255, color.getBlue() + 8),
                    color.getAlpha()
                );
            } else if (i == 1 || i == 2) {
                tono = color.darker();
            } else if (i == 5) {
                tono = color.darker().darker();
            } else {
                tono = color;
            }
            agregarPoligonoSnap(lista, snap, new double[][]{
                mundo[c[0]], mundo[c[1]], mundo[c[2]], mundo[c[3]]
            }, tono, tono.darker(), textura);
        }
    }

    private void agregarCarasCaja(List<Poligono3D> lista, double[][] mundo, Color color) {
        int[][] caras = {
            {0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7},
            {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}
        };

        if (calidadGrafica == CalidadGrafica.PATATA) {
            for (int i = 0; i < 5; i++) {
                int[] c = caras[i];
                Color tono = (i == 4) ? color.brighter()
                           : (i == 1 || i == 2) ? color.darker()
                           : color;
                agregarPoligono(lista, new double[][]{
                    mundo[c[0]], mundo[c[1]], mundo[c[2]], mundo[c[3]]
                }, tono, null);
            }
            return;
        }

        if (calidadGrafica == CalidadGrafica.PLUS_ULTRA) {
            for (int i = 0; i < caras.length; i++) {
                int[] c = caras[i];
                Color tono;
                if (i == 4) {
                    tono = color.brighter();
                } else if (i == 0) {
                    tono = new Color(
                        Math.min(255, color.getRed() + 14),
                        Math.min(255, color.getGreen() + 12),
                        Math.min(255, color.getBlue() + 8),
                        color.getAlpha()
                    );
                } else if (i == 1 || i == 2) {
                    tono = color.darker();
                } else if (i == 5) {
                    tono = color.darker().darker();
                } else {
                    tono = color;
                }
                agregarPoligono(lista, new double[][]{
                    mundo[c[0]], mundo[c[1]], mundo[c[2]], mundo[c[3]]
                }, tono, tono.darker());
            }
            return;
        }

        for (int i = 0; i < caras.length; i++) {
            int[] c = caras[i];
            Color tono = (i == 4) ? color.brighter()
                       : (i == 1 || i == 2) ? color.darker()
                       : color;
            agregarPoligono(lista, new double[][]{
                mundo[c[0]], mundo[c[1]], mundo[c[2]], mundo[c[3]]
            }, tono, tono.darker());
        }
    }

    private double[] aEspacioCamara(double wx, double wy, double wz) {
        double dx = wx - camX;
        double dy = wy - camY;
        double dz = wz - camZ;

        double cx = dx * camRx + dy * camRy + dz * camRz;
        double cy = dx * camUx + dy * camUy + dz * camUz;
        double cz = dx * camFx + dy * camFy + dz * camFz;
        return new double[]{cx, cy, cz};
    }

    private double[] aEspacioCamaraSnap(EstadoCamaraSnapshot snap, double wx, double wy, double wz) {
        double dx = wx - snap.camX;
        double dy = wy - snap.camY;
        double dz = wz - snap.camZ;

        double cx = dx * snap.camRx + dy * snap.camRy + dz * snap.camRz;
        double cy = dx * snap.camUx + dy * snap.camUy + dz * snap.camUz;
        double cz = dx * snap.camFx + dy * snap.camFy + dz * snap.camFz;
        return new double[]{cx, cy, cz};
    }

    private double[] proyectarPunto(double wx, double wy, double wz) {
        double[] c = aEspacioCamara(wx, wy, wz);
        if (c[2] <= Z_NEAR) return null;
        double sx = ANCHO / 2.0 + (c[0] * FOV) / c[2];
        double sy = ALTO / 2.0 - (c[1] * FOV) / c[2];
        return new double[]{sx, sy, c[2]};
    }

    public void agregarPoligono(List<Poligono3D> lista, double[][] verticesMundo, Color color, Color colorBorde) {
        int n = verticesMundo.length;
        double[][] camVerts = new double[n][3];
        for (int i = 0; i < n; i++) {
            camVerts[i] = aEspacioCamara(verticesMundo[i][0], verticesMundo[i][1], verticesMundo[i][2]);
        }
        proyectarYAgregarPoligonoCamara(lista, camVerts, color, colorBorde, null);
    }

    private void agregarPoligonoSnap(List<Poligono3D> lista, EstadoCamaraSnapshot snap,
                                     double[][] verticesMundo, Color color, Color colorBorde, Paint textura) {
        int n = verticesMundo.length;
        double[][] camVerts = new double[n][3];
        for (int i = 0; i < n; i++) {
            camVerts[i] = aEspacioCamaraSnap(snap, verticesMundo[i][0], verticesMundo[i][1], verticesMundo[i][2]);
        }
        proyectarYAgregarPoligonoCamara(lista, camVerts, color, colorBorde, textura);
    }

    private void proyectarYAgregarPoligonoCamara(List<Poligono3D> lista, double[][] camVerts,
                                                 Color color, Color colorBorde, Paint textura) {
        int n = camVerts.length;
        List<double[]> recortados = new ArrayList<>(n + 2);
        for (int i = 0; i < n; i++) {
            double[] actual = camVerts[i];
            double[] previo = camVerts[(i + n - 1) % n];
            boolean actualDentro = actual[2] >= Z_NEAR;
            boolean previoDentro = previo[2] >= Z_NEAR;

            if (actualDentro) {
                if (!previoDentro) {
                    double t = (Z_NEAR - previo[2]) / (actual[2] - previo[2]);
                    recortados.add(new double[]{
                        previo[0] + t * (actual[0] - previo[0]),
                        previo[1] + t * (actual[1] - previo[1]),
                        Z_NEAR
                    });
                }
                recortados.add(actual);
            } else if (previoDentro) {
                double t = (Z_NEAR - previo[2]) / (actual[2] - previo[2]);
                recortados.add(new double[]{
                    previo[0] + t * (actual[0] - previo[0]),
                    previo[1] + t * (actual[1] - previo[1]),
                    Z_NEAR
                });
            }
        }

        if (recortados.size() < 3) return;

        Polygon poly = new Polygon();
        double sumaZ = 0.0;
        for (double[] v : recortados) {
            double sx = ANCHO / 2.0 + (v[0] * FOV) / v[2];
            double sy = ALTO / 2.0 - (v[1] * FOV) / v[2];
            poly.addPoint((int) sx, (int) sy);
            sumaZ += v[2];
        }

        double profMedia = sumaZ / recortados.size();
        lista.add(new Poligono3D(poly, color, colorBorde, textura, profMedia));
    }

    private void dibujarHUD(Graphics2D g2) {
        OgroPesado miniboss = obtenerMinibossActivo();
        if (miniboss != null) {
            int barW = 360;
            int barX = ANCHO / 2 - barW / 2;
            int barY = 66;

            g2.setColor(new Color(20, 15, 12, 200));
            g2.fillRoundRect(barX - 12, barY - 24, barW + 24, 52, 12, 12);
            g2.setColor(miniboss.isEnfurecido() ? new Color(245, 75, 45) : new Color(220, 175, 65));
            g2.drawRoundRect(barX - 12, barY - 24, barW + 24, 52, 12, 12);

            g2.setFont(new Font("Serif", Font.BOLD, 14));
            String tituloBoss = miniboss.isEnfurecido()
                    ? "OGRO PESADO - FURIA DEL COLOSO (" + miniboss.getVidaActual() + "/" + miniboss.getVidaMaxima() + ")"
                    : "MINIBOSS: OGRO PESADO (" + miniboss.getVidaActual() + "/" + miniboss.getVidaMaxima() + ")";
            g2.setColor(miniboss.isEnfurecido() ? new Color(255, 125, 95) : new Color(245, 215, 120));
            g2.drawString(tituloBoss, barX, barY - 7);

            g2.setColor(new Color(45, 35, 35));
            g2.fillRect(barX, barY, barW, 14);

            int hpBossW = (int) (barW * ((double) miniboss.getVidaActual() / miniboss.getVidaMaxima()));
            g2.setColor(miniboss.isEnfurecido() ? new Color(235, 50, 35) : new Color(195, 55, 45));
            g2.fillRect(barX, barY, hpBossW, 14);

            g2.setColor(new Color(255, 235, 130));
            g2.fillRect(barX + barW / 2 - 1, barY - 2, 2, 18);

            String avisoBoss = miniboss.getAvisoAtaqueHUD();
            if (!avisoBoss.isEmpty()) {
                g2.setFont(new Font("SansSerif", Font.BOLD, 14));
                FontMetrics fmB = g2.getFontMetrics();
                int wB = fmB.stringWidth(avisoBoss);
                g2.setColor(new Color(180, 30, 20, 215));
                g2.fillRoundRect(ANCHO / 2 - wB / 2 - 12, barY + 24, wB + 24, 24, 8, 8);
                g2.setColor(new Color(255, 235, 120));
                g2.drawString(avisoBoss, ANCHO / 2 - wB / 2, barY + 41);
            }
        }

        // Panel Derecho: Oleada y Enemigos
        int maxOgroPesadoActual = OgroPesado.getMaxEnArena(oleadaActual);
        boolean mostrarFilaOgroPesado = (maxOgroPesadoActual > 0 || contarOgrosPesadosActivos() > 0);
        int altoPanelDerecho = 158;
        if (oleadaActual >= 4) altoPanelDerecho += 22;
        if (mostrarFilaOgroPesado) altoPanelDerecho += 24;

        g2.setColor(new Color(0, 0, 0, 155));
        g2.fillRoundRect(ANCHO - 315, 20, 295, altoPanelDerecho, 12, 12);

        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        g2.setColor(new Color(240, 200, 80));
        g2.drawString("OLEADA " + oleadaActual + "  (" + bajasEnOleada + "/" + bajasParaSiguienteOleada + " bajas)", ANCHO - 300, 45);

        g2.setColor(new Color(235, 235, 235));
        g2.drawString("ENEMIGOS EN ARENA: " + contarEnemigosActivos() + " / " + getMaxEnemigosSimultaneos() + "  (Bajas: " + enemigosDerrotados + ")", ANCHO - 300, 122);

        int yFilaEnemigo = 146;
        g2.setColor(new Color(165, 225, 150));
        g2.drawString("Duendes: " + contarDuendesActivos() + " / " + Duende.MAX_EN_ARENA, ANCHO - 300, yFilaEnemigo);

        if (oleadaActual >= 4) {
            yFilaEnemigo += 24;
            g2.setColor(new Color(245, 125, 115));
            g2.drawString("Ogros ligeros: " + contarOgrosActivos() + " / " + OgroLigero.MAX_EN_ARENA, ANCHO - 300, yFilaEnemigo);
        }

        if (mostrarFilaOgroPesado) {
            yFilaEnemigo += 24;
            g2.setColor(new Color(235, 195, 95));
            g2.drawString("Ogros pesados: " + contarOgrosPesadosActivos() + " / " + maxOgroPesadoActual, ANCHO - 300, yFilaEnemigo);
        }

        // HUD específico del personaje activo
        controladorJugador.dibujarHUD(g2, ANCHO, ALTO, miradaFijaCamara);

        // Monitor de Rendimiento en vivo (Alt + Ñ)
        MonitorRendimiento.dibujarHUD(g2, ANCHO, ALTO); // [DEV-ADMIN]

        // Etiqueta de calidad gráfica, FPS objetivo y estado del 3er hilo de CPU
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        String txtCalidad = (calidadGrafica == CalidadGrafica.PLUS_ULTRA && isTercerHiloActivo())
                ? "GRÁFICOS: PLUS ULTRA  [3er HILO CPU]  |  " + fpsObjetivo + " FPS"
                : "GRÁFICOS: " + calidadGrafica.getNombre().toUpperCase() + "  |  " + fpsObjetivo + " FPS";
        FontMetrics fmCal = g2.getFontMetrics();
        int wCal = fmCal.stringWidth(txtCalidad) + 20;
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRoundRect(ANCHO - wCal - 20, ALTO - 44, wCal, 26, 8, 8);
        g2.setColor(calidadGrafica == CalidadGrafica.PATATA ? new Color(145, 225, 115)
                  : calidadGrafica == CalidadGrafica.PLUS_ULTRA ? new Color(255, 195, 75)
                  : new Color(210, 210, 210));
        g2.drawString(txtCalidad, ANCHO - wCal - 10, ALTO - 27);

        if (miradaFijaCamara) {
            g2.setFont(new Font("SansSerif", Font.BOLD, 12));
            g2.setColor(new Color(0, 0, 0, 165));
            g2.fillRoundRect(20, 190, 215, 24, 8, 8);
            g2.setColor(new Color(95, 225, 255));
            g2.drawString("MIRADA CÁMARA: FIJA [Ctrl Izq.]", 30, 206);
        }

        if (tiempoAnuncioOleada > 0) {
            int yAnuncio = (miniboss != null) ? 148 : 85;
            g2.setFont(new Font("Serif", Font.BOLD, 28));
            FontMetrics fmOl = g2.getFontMetrics();
            int wOl = fmOl.stringWidth(anuncioOleada);
            g2.setColor(new Color(0, 0, 0, 175));
            g2.fillRoundRect(ANCHO / 2 - wOl / 2 - 20, yAnuncio - 30, wOl + 40, 44, 12, 12);
            g2.setColor(new Color(245, 205, 85));
            g2.drawString(anuncioOleada, ANCHO / 2 - wOl / 2, yAnuncio);
        }

        if (!jugador.estaVivo()) {
            g2.setColor(new Color(0, 0, 0, 175));
            g2.fillRect(0, 0, ANCHO, ALTO);

            g2.setFont(new Font("Serif", Font.BOLD, 56));
            String fin = "HAS CAÍDO EN EL COLISEO";
            FontMetrics fmFin = g2.getFontMetrics();
            g2.setColor(new Color(220, 55, 55));
            g2.drawString(fin, (ANCHO - fmFin.stringWidth(fin)) / 2, ALTO / 2 - 20);

            g2.setFont(new Font("SansSerif", Font.BOLD, 18));
            String subFin = "Oleada alcanzada: " + oleadaActual + "  |  Bajas: " + enemigosDerrotados + "  |  [ENTER] Reintentar o [ESC] Menú";
            FontMetrics fmSub = g2.getFontMetrics();
            g2.setColor(Color.WHITE);
            g2.drawString(subFin, (ANCHO - fmSub.stringWidth(subFin)) / 2, ALTO / 2 + 30);
        }

        ModoAdminDev.dibujarIndicadorHUD(g2, ANCHO); // [DEV-ADMIN]
    }

    private void setMiradaFija(boolean activar) {
        this.miradaFijaCamara = activar;
        this.ignorandoSaltoRaton = false;
        if (activar) {
            clicDerechoMantenido = false;
            ultimoRatonX = -1;
            ultimoRatonY = -1;
            setCursor(cursorInvisible);
            centrarRaton();
        } else {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private void centrarRaton() {
        if (robotRaton == null || !isShowing()) return;
        try {
            Point origenPantalla = getLocationOnScreen();
            int centroX = origenPantalla.x + getWidth() / 2;
            int centroY = origenPantalla.y + getHeight() / 2;
            ignorandoSaltoRaton = true;
            robotRaton.mouseMove(centroX, centroY);
        } catch (IllegalComponentStateException ex) {
            ignorandoSaltoRaton = false;
        }
    }

    private void procesarMovimientoRatonBloqueado(MouseEvent e) {
        if (ignorandoSaltoRaton) {
            ignorandoSaltoRaton = false;
            return;
        }

        int centroX = getWidth() / 2;
        int centroY = getHeight() / 2;
        int deltaX = e.getX() - centroX;
        int deltaY = e.getY() - centroY;

        if (deltaX != 0 || deltaY != 0) {
            camYaw += deltaX * 0.007;
            camPitch = Math.max(0.12, Math.min(1.05, camPitch + deltaY * 0.005));
            centrarRaton();
        }
    }

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();

        if (MonitorRendimiento.esAtajoActivacion(e)) { // [DEV-ADMIN]
            if (!bloqueoAltEnye) { // [DEV-ADMIN]
                MonitorRendimiento.alternar(); // [DEV-ADMIN]
                bloqueoAltEnye = true; // [DEV-ADMIN]
            } // [DEV-ADMIN]
            return; // [DEV-ADMIN]
        } // [DEV-ADMIN]

        if (code == KeyEvent.VK_CONTROL && e.getKeyLocation() == KeyEvent.KEY_LOCATION_LEFT) {
            if (!ctrlIzquierdoPresionado && jugador.estaVivo()) {
                setMiradaFija(!miradaFijaCamara);
            }
            ctrlIzquierdoPresionado = true;
            return;
        }

        controladorJugador.procesarKeyPressed(e, teclas, enemigos);

        if (code == KeyEvent.VK_ESCAPE && alVolverAlMenu != null) {
            detener();
            alVolverAlMenu.run();
            return;
        }

        if (!jugador.estaVivo() && code == KeyEvent.VK_ENTER) {
            iniciarPartida(personajeActualId);
            return;
        }

        if (code < teclas.length) {
            teclas[code] = true;
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();

        if (code == KeyEvent.VK_ALT || MonitorRendimiento.esTeclaEnye(e)) { // [DEV-ADMIN]
            bloqueoAltEnye = false; // [DEV-ADMIN]
        } // [DEV-ADMIN]

        if (code == KeyEvent.VK_CONTROL && e.getKeyLocation() == KeyEvent.KEY_LOCATION_LEFT) {
            ctrlIzquierdoPresionado = false;
        }

        controladorJugador.procesarKeyReleased(e);
        if (code < teclas.length) {
            teclas[code] = false;
        }
    }

    @Override
    public void keyTyped(KeyEvent e) {
        if (MonitorRendimiento.esAtajoActivacion(e)) { // [DEV-ADMIN]
            if (!bloqueoAltEnye) { // [DEV-ADMIN]
                MonitorRendimiento.alternar(); // [DEV-ADMIN]
                bloqueoAltEnye = true; // [DEV-ADMIN]
            } // [DEV-ADMIN]
            return; // [DEV-ADMIN]
        } // [DEV-ADMIN]
        controladorJugador.procesarKeyTyped(e);
    }

    @Override
    public void mousePressed(MouseEvent e) {
        if (!jugador.estaVivo()) return;

        if (SwingUtilities.isLeftMouseButton(e)) {
            controladorJugador.procesarMousePressed(e);
        } else if (SwingUtilities.isRightMouseButton(e)) {
            if (!miradaFijaCamara) {
                clicDerechoMantenido = true;
                ultimoRatonX = e.getX();
                ultimoRatonY = e.getY();
            }
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (SwingUtilities.isLeftMouseButton(e) && jugador.estaVivo()) {
            controladorJugador.procesarMouseReleased(e, enemigos);
        } else if (SwingUtilities.isRightMouseButton(e)) {
            clicDerechoMantenido = false;
            ultimoRatonX = -1;
            ultimoRatonY = -1;
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (miradaFijaCamara) {
            procesarMovimientoRatonBloqueado(e);
            return;
        }

        if (clicDerechoMantenido && ultimoRatonX != -1) {
            int deltaX = e.getX() - ultimoRatonX;
            int deltaY = e.getY() - ultimoRatonY;

            camYaw += deltaX * 0.007;
            camPitch = Math.max(0.12, Math.min(1.05, camPitch + deltaY * 0.005));

            ultimoRatonX = e.getX();
            ultimoRatonY = e.getY();
        }
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent e) {
        distanciaCamara = Math.max(4.5, Math.min(12.0, distanciaCamara + e.getWheelRotation() * 0.6));
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        if (miradaFijaCamara) {
            procesarMovimientoRatonBloqueado(e);
        }
    }

    @Override public void mouseClicked(MouseEvent e) {}
    @Override public void mouseEntered(MouseEvent e) {}
    @Override public void mouseExited(MouseEvent e) {}
}