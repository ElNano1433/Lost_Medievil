package motor;

import enemigos.Enemigo;
import enemigos.duende.Duende;
import enemigos.ogroligero.OgroLigero;
import entidades.Entidad;
import escenario.Coliseo;
import personajes.caballero.Caballero;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class Motor3D extends JPanel implements Runnable, KeyListener, MouseListener, MouseMotionListener, MouseWheelListener {

    private final int ANCHO = 1024;
    private final int ALTO = 720;
    private final double FOV = 680.0;
    private final double Z_NEAR = 0.35;

    private Coliseo coliseo;
    private Caballero caballero;
    private List<Entidad> enemigos = new ArrayList<>();
    private Random random = new Random();

    // Control de estado, oleadas y navegación con el Menú
    private volatile boolean enEjecucion = false;
    private Runnable alVolverAlMenu;
    private String personajeActualId = "caballero";

    private int oleadaActual = 1;
    private int bajasEnOleada = 0;
    private int bajasParaSiguienteOleada = 3;
    private String anuncioOleada = "";
    private double tiempoAnuncioOleada = 0.0;

    private double temporizadorSpawnDuende = 0.0;
    private double temporizadorSpawnOgro = 0.0;
    private int enemigosDerrotados = 0;

    // Cámara orbital siempre enfocada al caballero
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

    // Animaciones globales, partículas y ondas de impacto
    private double tiempoGlobal = 0.0;
    private double temporizadorPolvoPasos = 0.0;
    private List<Particula> particulas = new ArrayList<>();
    private List<OndaChoque> ondas = new ArrayList<>();

    private static class Poligono3D {
        Polygon poly;
        Color color;
        Color colorBorde;
        double profundidadMedia;

        Poligono3D(Polygon poly, Color color, Color colorBorde, double profundidadMedia) {
            this.poly = poly;
            this.color = color;
            this.colorBorde = colorBorde;
            this.profundidadMedia = profundidadMedia;
        }
    }

    private static class Particula {
        double x, y, z, vx, vy, vz;
        double vida, vidaMax, tamano;
        Color color;
        boolean gravedad;

        Particula(double x, double y, double z, double vx, double vy, double vz,
                  double vidaMax, double tamano, Color color, boolean gravedad) {
            this.x = x; this.y = y; this.z = z;
            this.vx = vx; this.vy = vy; this.vz = vz;
            this.vida = vidaMax; this.vidaMax = vidaMax;
            this.tamano = tamano; this.color = color; this.gravedad = gravedad;
        }
    }

    private static class OndaChoque {
        double x, z, radio, radioMax, vida, vidaMax;
        Color color;

        OndaChoque(double x, double z, double radioMax, double vidaMax, Color color) {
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

        coliseo = new Coliseo();
        caballero = new Caballero(0, 0);
        inicializarMotasAmbientales();
    }

    public void setAlVolverAlMenu(Runnable alVolverAlMenu) {
        this.alVolverAlMenu = alVolverAlMenu;
    }

    private void inicializarMotasAmbientales() {
        particulas.clear();
        for (int i = 0; i < 35; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            double dist = random.nextDouble() * 20.0;
            particulas.add(new Particula(
                Math.cos(ang) * dist, 0.5 + random.nextDouble() * 4.5, Math.sin(ang) * dist,
                (random.nextDouble() - 0.5) * 0.3, 0.05 + random.nextDouble() * 0.1, (random.nextDouble() - 0.5) * 0.3,
                5.0 + random.nextDouble() * 5.0, 0.06, new Color(255, 240, 200, 140), false
            ));
        }
    }

    public void iniciarPartida(String idPersonaje) {
        detener();
        this.personajeActualId = idPersonaje;

        switch (idPersonaje) {
            case "caballero":
            default:
                caballero = new Caballero(0, 0);
                break;
        }

        enemigos.clear();
        ondas.clear();
        inicializarMotasAmbientales();

        enemigosDerrotados = 0;
        oleadaActual = 1;
        bajasEnOleada = 0;
        bajasParaSiguienteOleada = 3;
        mostrarAnuncioOleada("OLEADA 1", 2.5);

        // Oleada 1: máximo 1 enemigo simultáneo en la arena
        intentarSpawnearDuende();
        temporizadorSpawnDuende = 4.5;
        temporizadorSpawnOgro = 1.5;

        teclas = new boolean[256];
        clicDerechoMantenido = false;
        ultimoRatonX = -1;
        ultimoRatonY = -1;
        camYaw = 0.0;
        camPitch = 0.36;
        distanciaCamara = 7.2;
        sacudidaCamara = 0.0;

        enEjecucion = true;
        Thread hiloJuego = new Thread(this);
        hiloJuego.start();
    }

    public void detener() {
        enEjecucion = false;
    }

    private void mostrarAnuncioOleada(String texto, double duracion) {
        this.anuncioOleada = texto;
        this.tiempoAnuncioOleada = duracion;
    }

    @Override
    public void run() {
        long ultimoTiempo = System.nanoTime();
        while (enEjecucion) {
            long ahora = System.nanoTime();
            double deltaTiempo = Math.min(0.05, (ahora - ultimoTiempo) / 1_000_000_000.0);
            ultimoTiempo = ahora;

            actualizar(deltaTiempo);
            repaint();

            try {
                Thread.sleep(16);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }

    // El máximo de enemigos totales al mismo tiempo es igual al número de la oleada actual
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

    private void actualizar(double dt) {
        tiempoGlobal += dt;
        if (tiempoAnuncioOleada > 0) {
            tiempoAnuncioOleada -= dt;
        }

        if (caballero.estaVivo()) {
            // Fin de oleada: curar 15% de vida máxima y avanzar a la siguiente
            if (bajasEnOleada >= bajasParaSiguienteOleada) {
                int hpCurados = caballero.curarPorcentaje(0.15);
                generarEfectoCuracionCaballero();

                oleadaActual++;
                bajasEnOleada = 0;
                bajasParaSiguienteOleada = 3 + (oleadaActual - 1) * 2;

                String textoCura = (hpCurados > 0) ? " (+" + hpCurados + " HP)" : " (Vida completa)";
                if (oleadaActual == 4) {
                    mostrarAnuncioOleada("¡OLEADA 4 - OGROS LIGEROS!" + textoCura, 3.2);
                    temporizadorSpawnOgro = 1.0;
                    temporizadorSpawnDuende = Math.max(temporizadorSpawnDuende, 2.5);
                } else {
                    mostrarAnuncioOleada("OLEADA " + oleadaActual + textoCura, 2.8);
                }
            }

            // 1. Generación de Duendes (respetando máximo total = oleadaActual y máximo de Duende = 12)
            temporizadorSpawnDuende -= dt;
            if (temporizadorSpawnDuende <= 0) {
                intentarSpawnearDuende();
                temporizadorSpawnDuende = Math.max(1.8, 4.5 - (oleadaActual - 1) * 0.25);
            }

            // 2. Generación de Ogros ligeros desde Oleada 4 (respetando máximo total = oleadaActual y máximo de Ogro = 5)
            if (oleadaActual >= 4) {
                temporizadorSpawnOgro -= dt;
                if (temporizadorSpawnOgro <= 0) {
                    intentarSpawnearOgroLigero();
                    temporizadorSpawnOgro = Math.max(3.2, 6.2 - (oleadaActual - 4) * 0.4);
                }
            }

            // Bloqueo con Q
            caballero.setBloqueando(teclas[KeyEvent.VK_Q]);

            // Movimiento AWSD relativo a la cámara
            double avance = 0, lateral = 0;
            if (teclas[KeyEvent.VK_W]) avance += 1;
            if (teclas[KeyEvent.VK_S]) avance -= 1;
            if (teclas[KeyEvent.VK_D]) lateral += 1;
            if (teclas[KeyEvent.VK_A]) lateral -= 1;

            caballero.mover(avance, lateral, camYaw, dt);

            if (caballero.isBloqueando() || caballero.isCargandoAtaque()
                    || caballero.getAnimacionActual() != Caballero.TipoAnimacion.NINGUNA) {
                caballero.rotarSuavementeHacia(camYaw, 15.0 * dt);
            }

            caballero.actualizar(dt);
            coliseo.resolverColisiones(caballero);
        }

        actualizarEnemigos(dt);
        generarEfectosCaballero(dt);
        actualizarParticulasYOndas(dt);

        if (sacudidaCamara > 0) {
            sacudidaCamara = Math.max(0, sacudidaCamara - dt * 2.5);
        }

        actualizarCamaraOrbital();
    }

    private void generarEfectoCuracionCaballero() {
        ondas.add(new OndaChoque(caballero.x, caballero.z, 2.8, 0.55, new Color(75, 235, 115)));
        for (int i = 0; i < 20; i++) {
            double ang = (2 * Math.PI / 20) * i;
            double radio = 0.55 + random.nextDouble() * 0.35;
            particulas.add(new Particula(
                caballero.x + Math.cos(ang) * radio,
                0.2 + random.nextDouble() * 0.6,
                caballero.z + Math.sin(ang) * radio,
                Math.cos(ang) * 0.4,
                1.8 + random.nextDouble() * 1.4,
                Math.sin(ang) * 0.4,
                0.75, 0.13, new Color(80, 245, 120, 230), false
            ));
        }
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
        nuevo.rotacionY = Math.atan2(caballero.x - pos[0], caballero.z - pos[1]);
        enemigos.add(nuevo);

        for (int i = 0; i < 6; i++) {
            particulas.add(new Particula(
                pos[0], 0.3 + random.nextDouble() * 0.6, pos[1],
                (random.nextDouble() - 0.5) * 1.5, 0.5 + random.nextDouble(), (random.nextDouble() - 0.5) * 1.5,
                0.5, 0.14, new Color(195, 170, 125, 180), true
            ));
        }
    }

    private void intentarSpawnearOgroLigero() {
        if (oleadaActual < 4) return;
        if (contarEnemigosActivos() >= getMaxEnemigosSimultaneos()) return;
        if (contarOgrosActivos() >= OgroLigero.MAX_EN_ARENA) return;

        double[] pos = obtenerPosicionPuertaAleatoria();
        OgroLigero ogro = new OgroLigero(pos[0], pos[1]);
        ogro.rotacionY = Math.atan2(caballero.x - pos[0], caballero.z - pos[1]);
        enemigos.add(ogro);

        for (int i = 0; i < 10; i++) {
            particulas.add(new Particula(
                pos[0], 0.4 + random.nextDouble() * 0.9, pos[1],
                (random.nextDouble() - 0.5) * 2.0, 0.7 + random.nextDouble() * 1.2, (random.nextDouble() - 0.5) * 2.0,
                0.65, 0.18, new Color(200, 140, 110, 190), true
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

                    Color colParticula = (enemigo instanceof OgroLigero)
                            ? new Color(185, 65, 55, 220)
                            : new Color(120, 155, 105, 220);

                    for (int i = 0; i < 14; i++) {
                        particulas.add(new Particula(
                            enemigo.x, 0.7 + random.nextDouble() * 0.7, enemigo.z,
                            (random.nextDouble() - 0.5) * 3.5, 1.2 + random.nextDouble() * 2.2, (random.nextDouble() - 0.5) * 3.5,
                            0.65, 0.15, colParticula, true
                        ));
                    }
                    it.remove();
                    continue;
                }

                enemigo.actualizarIA(caballero, enemigos, dt);
                coliseo.resolverColisiones(enemigo);
            }
        }
    }

    private void actualizarCamaraOrbital() {
        double targetX = caballero.x;
        double targetY = caballero.y + 1.35;
        double targetZ = caballero.z;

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
    }

    private void generarEfectosCaballero(double dt) {
        if (caballero.isEstaMoviendose()) {
            temporizadorPolvoPasos += dt;
            if (temporizadorPolvoPasos >= 0.14) {
                temporizadorPolvoPasos = 0;
                for (int i = 0; i < 2; i++) {
                    particulas.add(new Particula(
                        caballero.x + (random.nextDouble() - 0.5) * 0.4,
                        0.08,
                        caballero.z + (random.nextDouble() - 0.5) * 0.4,
                        (random.nextDouble() - 0.5) * 0.8,
                        0.4 + random.nextDouble() * 0.6,
                        (random.nextDouble() - 0.5) * 0.8,
                        0.45, 0.14, new Color(210, 178, 125, 180), true
                    ));
                }
            }
        }

        double carga = caballero.getProgresoCarga();
        if (caballero.isCargandoAtaque() && carga > 0.15) {
            double ang = random.nextDouble() * Math.PI * 2;
            double radio = 0.7 + random.nextDouble() * 0.5;
            Color colChispa = (carga >= 1.0) ? new Color(80, 240, 255, 220) : new Color(255, 215, 70, 210);
            particulas.add(new Particula(
                caballero.x + Math.cos(ang) * radio,
                0.2 + random.nextDouble() * 0.5,
                caballero.z + Math.sin(ang) * radio,
                -Math.cos(ang) * 0.6,
                1.6 + random.nextDouble() * 1.2,
                -Math.sin(ang) * 0.6,
                0.5, 0.11, colChispa, false
            ));
        }

        if (caballero.consumirEventoGolpePesado()) {
            sacudidaCamara = 0.75;
            double impX = caballero.x + Math.sin(caballero.rotacionY) * 1.8;
            double impZ = caballero.z + Math.cos(caballero.rotacionY) * 1.8;
            ondas.add(new OndaChoque(impX, impZ, 4.2, 0.45, new Color(90, 235, 255)));

            for (int i = 0; i < 24; i++) {
                double ang = random.nextDouble() * Math.PI * 2;
                double vel = 2.0 + random.nextDouble() * 4.5;
                Color col = (i % 2 == 0) ? new Color(255, 220, 90) : new Color(100, 235, 255);
                particulas.add(new Particula(
                    impX, 0.25, impZ,
                    Math.cos(ang) * vel, 1.5 + random.nextDouble() * 3.0, Math.sin(ang) * vel,
                    0.65, 0.16, col, true
                ));
            }
        }

        if (caballero.consumirEventoCorteNormal()) {
            double impX = caballero.x + Math.sin(caballero.rotacionY) * 1.3;
            double impZ = caballero.z + Math.cos(caballero.rotacionY) * 1.3;
            for (int i = 0; i < 6; i++) {
                particulas.add(new Particula(
                    impX, 1.15, impZ,
                    (random.nextDouble() - 0.5) * 2.5, 0.5 + random.nextDouble() * 1.5, (random.nextDouble() - 0.5) * 2.5,
                    0.3, 0.09, new Color(245, 250, 255, 220), true
                ));
            }
        }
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

        if (particulas.size() < 25) {
            double ang = random.nextDouble() * Math.PI * 2;
            double dist = random.nextDouble() * 20.0;
            particulas.add(new Particula(
                Math.cos(ang) * dist, 0.6 + random.nextDouble() * 4.0, Math.sin(ang) * dist,
                (random.nextDouble() - 0.5) * 0.25, 0.08, (random.nextDouble() - 0.5) * 0.25,
                6.0, 0.06, new Color(255, 242, 205, 130), false
            ));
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
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        dibujarCieloYSol(g2);

        List<Poligono3D> listaRender = new ArrayList<>();

        construirColiseo3D(listaRender);
        construirOndas3D(listaRender);
        construirCaballero3D(listaRender);

        for (Entidad e : enemigos) {
            if (e instanceof Duende) {
                construirDuende3D(listaRender, (Duende) e);
            } else if (e instanceof OgroLigero) {
                construirOgroLigero3D(listaRender, (OgroLigero) e);
            }
        }

        if (!caballero.isTieneEspada()) {
            construirEspadaClavada3D(listaRender);
        }

        construirParticulas3D(listaRender);

        listaRender.sort(Comparator.comparingDouble((Poligono3D p) -> p.profundidadMedia).reversed());

        for (Poligono3D p : listaRender) {
            g2.setColor(p.color);
            g2.fillPolygon(p.poly);
            if (p.colorBorde != null) {
                g2.setColor(p.colorBorde);
                g2.drawPolygon(p.poly);
            }
        }

        dibujarBarrasEnemigos(g2);
        dibujarHUD(g2);
    }

    private void dibujarBarrasEnemigos(Graphics2D g2) {
        for (Entidad e : enemigos) {
            if (e instanceof Enemigo) {
                Enemigo en = (Enemigo) e;
                double alturaBarra = (en instanceof OgroLigero) ? 2.35 : 1.55;
                int anchoBarra = (en instanceof OgroLigero) ? 62 : 48;

                double[] pos = proyectarPunto(en.x, alturaBarra, en.z);
                if (pos != null && pos[2] < 24.0) {
                    int bx = (int) pos[0] - anchoBarra / 2;
                    int by = (int) pos[1];

                    g2.setColor(new Color(0, 0, 0, 175));
                    g2.fillRect(bx - 1, by - 1, anchoBarra + 2, 7);

                    g2.setColor(new Color(210, 45, 45));
                    int vidaPx = (int) (anchoBarra * ((double) en.getVidaActual() / en.getVidaMaxima()));
                    g2.fillRect(bx, by, vidaPx, 5);
                }
            }
        }
    }

    private void construirDuende3D(List<Poligono3D> lista, Duende d) {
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
        construirParteArticulada(lista, x, yBase, z, rot, -0.12, 0.42, 0, angPiernaIzq, 0, 0, 0, -0.35, 0.04, 0.15, 0.10, 0.22, pielOscura);

        construirParteArticulada(lista, x, yBase, z, rot, 0.12, 0.42, 0, angPiernaDer, 0, 0, 0, -0.16, 0, 0.14, 0.30, 0.15, pantalon);
        construirParteArticulada(lista, x, yBase, z, rot, 0.12, 0.42, 0, angPiernaDer, 0, 0, 0, -0.35, 0.04, 0.15, 0.10, 0.22, pielOscura);

        construirParteArticulada(lista, x, yBase, z, rot, 0, 0.48, 0, 0, 0, 0, 0, 0, 0, 0.44, 0.18, 0.30, pantalon);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 0.75, 0.03, 0.18, 0, 0, 0, 0, 0, 0.42, 0.42, 0.28, piel);

        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.10, 0.08, 0.05, 0, 0, 0, 0, 0, 0.36, 0.34, 0.34, piel);
        construirParteArticulada(lista, x, yBase, z, rot, -0.24, 1.12, 0.06, 0, 0.35, -0.2, 0, 0, 0, 0.22, 0.08, 0.06, pielOscura);
        construirParteArticulada(lista, x, yBase, z, rot, 0.24, 1.12, 0.06, 0, -0.35, 0.2, 0, 0, 0, 0.22, 0.08, 0.06, pielOscura);
        construirParteArticulada(lista, x, yBase, z, rot, -0.09, 1.13, 0.26, 0, 0, 0, 0, 0, 0, 0.07, 0.05, 0.03, new Color(245, 220, 60));
        construirParteArticulada(lista, x, yBase, z, rot, 0.09, 1.13, 0.26, 0, 0, 0, 0, 0, 0, 0.07, 0.05, 0.03, new Color(245, 220, 60));

        double pitchIzq = angPiernaDer * 0.7 - 0.25;
        construirParteArticulada(lista, x, yBase, z, rot, -0.28, 0.88, 0.03, pitchIzq, 0, 0, 0, -0.18, 0, 0.12, 0.36, 0.12, pielOscura);

        double pitchDer = angPiernaIzq * 0.7 - 0.35;
        if (progAtaque > 0) {
            double estocada = Math.sin(progAtaque * Math.PI);
            pitchDer = -0.35 - estocada * 1.45;
        }
        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.88, 0.03, pitchDer, 0, 0, 0, -0.18, 0, 0.12, 0.36, 0.12, pielOscura);
        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.88, 0.03, pitchDer, 0, 0, 0, -0.36, 0.05, 0.06, 0.07, 0.14, new Color(75, 48, 28));
        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.88, 0.03, pitchDer, 0, 0, 0, -0.36, 0.28, 0.06, 0.04, 0.38, dagaColor);
    }

    private void construirOgroLigero3D(List<Poligono3D> lista, OgroLigero ogro) {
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
        construirParteArticulada(lista, x, yBase, z, rot, -0.20, 0.74, 0, angPiernaIzq, 0, 0, 0, -0.58, 0.03, 0.26, 0.22, 0.34, pielRojaOscura);

        construirParteArticulada(lista, x, yBase, z, rot, 0.20, 0.74, 0, angPiernaDer, 0, 0, 0, -0.26, 0, 0.25, 0.52, 0.26, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, 0.20, 0.74, 0, angPiernaDer, 0, 0, 0, -0.58, 0.03, 0.26, 0.22, 0.34, pielRojaOscura);

        construirParteArticulada(lista, x, yBase, z, rot, 0, 0.80, 0, 0, 0, 0, 0, 0, 0, 0.72, 0.22, 0.46, taparrabos);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 0.66, 0.21, 0, 0, 0, 0, 0, 0, 0.34, 0.26, 0.08, taparrabos.darker());

        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.24, 0.02, 0.08, 0, 0, 0, 0, 0, 0.78, 0.74, 0.48, pielRoja);

        construirParteArticulada(lista, x, yBase, z, rot, -0.49, 1.52, 0, 0, 0.22, 0, 0, 0, 0, 0.32, 0.24, 0.42, armaduraLigera);
        construirParteArticulada(lista, x, yBase, z, rot, -0.53, 1.58, 0, 0, 0.22, 0, 0, 0, 0, 0.14, 0.10, 0.24, remache);

        construirParteArticulada(lista, x, yBase, z, rot, 0.49, 1.52, 0, 0, -0.22, 0, 0, 0, 0, 0.32, 0.24, 0.42, armaduraLigera);
        construirParteArticulada(lista, x, yBase, z, rot, 0.53, 1.58, 0, 0, -0.22, 0, 0, 0, 0, 0.14, 0.10, 0.24, remache);

        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.80, 0.05, 0, 0, 0, 0, 0, 0, 0.44, 0.44, 0.44, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.66, 0.12, 0, 0, 0, 0, 0, 0, 0.40, 0.14, 0.36, pielRojaOscura);
        construirParteArticulada(lista, x, yBase, z, rot, -0.13, 1.74, 0.28, 0, 0, 0, 0, 0, 0, 0.05, 0.11, 0.05, new Color(240, 235, 215));
        construirParteArticulada(lista, x, yBase, z, rot, 0.13, 1.74, 0.28, 0, 0, 0, 0, 0, 0, 0.05, 0.11, 0.05, new Color(240, 235, 215));
        construirParteArticulada(lista, x, yBase, z, rot, -0.10, 1.84, 0.27, 0, 0, 0, 0, 0, 0, 0.08, 0.05, 0.04, new Color(255, 210, 50));
        construirParteArticulada(lista, x, yBase, z, rot, 0.10, 1.84, 0.27, 0, 0, 0, 0, 0, 0, 0.08, 0.05, 0.04, new Color(255, 210, 50));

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

        // Brazo izquierdo con armadura ligera y hacha
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.27, 0, 0.22, 0.56, 0.22, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.38, 0, 0.26, 0.28, 0.26, armaduraLigera);
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.54, 0.22, 0.07, 0.07, 0.78, mangoHacha);
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.54, 0.50, 0.06, 0.34, 0.26, filoHacha);

        // Brazo derecho sin armadura y hacha
        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.27, 0, 0.22, 0.56, 0.22, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.54, 0.22, 0.07, 0.07, 0.78, mangoHacha);
        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.54, 0.50, 0.06, 0.34, 0.26, filoHacha);
    }

    private void dibujarCieloYSol(Graphics2D g2) {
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

    private void construirColiseo3D(List<Poligono3D> lista) {
        int seg = coliseo.segmentosMuro;
        double r = coliseo.radioArena;
        double h = coliseo.alturaMuro;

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

    private void construirCaballero3D(List<Poligono3D> lista) {
        double x = caballero.x;
        double y = caballero.y;
        double z = caballero.z;
        double rot = caballero.rotacionY;

        double vel = caballero.getVelocidadVisual();
        double ciclo = caballero.getCicloCaminata();
        double idle = caballero.getTiempoIdle();
        double carga = caballero.getProgresoCarga();
        boolean bloqueando = caballero.isBloqueando();

        construirDiscoSuelo(lista, x, z, 0.72, 10, new Color(0, 0, 0, 85));

        double bobCaminar = Math.abs(Math.sin(ciclo)) * 0.08 * vel;
        double respiracion = Math.sin(idle * 3.0) * 0.025 * (1.0 - vel);
        double agachadoBloqueo = bloqueando ? -0.10 : (carga > 0 ? -0.12 * carga : 0.0);
        double yTorsoBase = y + bobCaminar + respiracion + agachadoBloqueo;

        double angPiernaIzq = Math.sin(ciclo) * 0.65 * vel;
        double angPiernaDer = -Math.sin(ciclo) * 0.65 * vel;

        Color colorPierna = new Color(95, 105, 120);
        Color colorBota = new Color(65, 55, 50);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.18, 0.72, 0.0, angPiernaIzq, 0, 0, 0, -0.25, 0, 0.22, 0.50, 0.24, colorPierna);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.18, 0.72, 0.0, angPiernaIzq, 0, 0, 0, -0.58, 0.04, 0.24, 0.22, 0.32, colorBota);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.18, 0.72, 0.0, angPiernaDer, 0, 0, 0, -0.25, 0, 0.22, 0.50, 0.24, colorPierna);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.18, 0.72, 0.0, angPiernaDer, 0, 0, 0, -0.58, 0.04, 0.24, 0.22, 0.32, colorBota);

        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 0.80, 0, 0, 0, 0, 0, 0, 0, 0.66, 0.16, 0.42, new Color(85, 55, 35));
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.22, 0, 0, 0, 0, 0, 0, 0, 0.70, 0.72, 0.44, new Color(135, 148, 165));
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.28, 0.23, 0, 0, 0, 0, 0, 0, 0.24, 0.28, 0.05, new Color(220, 185, 65));

        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.45, 1.48, 0, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.36, new Color(155, 168, 185));
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.45, 1.48, 0, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.36, new Color(155, 168, 185));

        double giroCabeza = Math.sin(idle * 1.3) * 0.08 * (1.0 - vel);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.78, 0, 0, 0, giroCabeza, 0, 0, 0, 0.44, 0.46, 0.46, new Color(165, 176, 190));
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.80, 0, 0, 0, giroCabeza, 0, 0, 0.23, 0.34, 0.10, 0.05, new Color(30, 34, 42));
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 2.08, 0, 0, 0, giroCabeza, 0, 0, -0.05, 0.12, 0.22, 0.56, new Color(195, 35, 35));

        double ondeoCapa = 0.22 + vel * 0.45 + Math.sin(idle * 4.0 + ciclo) * 0.12;
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.50, -0.23, ondeoCapa, 0, 0, 0, -0.35, -0.04, 0.62, 0.72, 0.08, new Color(175, 30, 30));
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.50, -0.23, ondeoCapa * 1.35, 0, 0, 0, -0.82, -0.06, 0.68, 0.42, 0.07, new Color(150, 24, 24));

        double pitchIzq, yawIzq;
        if (bloqueando) {
            pitchIzq = -1.25;
            yawIzq = 0.55;
        } else {
            pitchIzq = angPiernaDer * 0.55 - 0.15;
            yawIzq = 0.0;
        }
        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.46, 1.40, 0, pitchIzq, 0, yawIzq, 0, -0.26, 0, 0.20, 0.52, 0.20, new Color(115, 128, 145));

        if (bloqueando) {
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.0, 1.25, 0.58, 0, 0, 0, 0, 0, 0, 0.78, 0.92, 0.12, new Color(55, 85, 145));
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.0, 1.25, 0.64, 0, 0, 0, 0, 0, 0, 0.24, 0.38, 0.05, new Color(225, 190, 70));
        } else {
            construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.48, 1.40, 0, pitchIzq, 0, 0, -0.16, -0.35, 0.12, 0.12, 0.78, 0.56, new Color(50, 78, 130));
            construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.48, 1.40, 0, pitchIzq, 0, 0, -0.22, -0.35, 0.12, 0.05, 0.30, 0.22, new Color(215, 180, 65));
        }

        double pitchDer = angPiernaIzq * 0.55 - 0.25;
        double rollDer = 0.0;
        double yawDer = 0.0;
        double vibracion = 0.0;

        Caballero.TipoAnimacion anim = caballero.getAnimacionActual();
        double prog = caballero.getProgresoAnimacion();

        if (caballero.isCargandoAtaque()) {
            pitchDer = -0.3 - carga * 2.25;
            rollDer = -0.2 * carga;
            if (carga >= 1.0) {
                vibracion = Math.sin(tiempoGlobal * 45.0) * 0.06;
            }
        } else if (anim == Caballero.TipoAnimacion.NORMAL) {
            pitchDer = -1.45;
            yawDer = 1.15 - prog * 2.4;
            rollDer = -0.5;
            dibujarEstelaCorte3D(lista, x, yTorsoBase + 1.18, z, rot, 1.85, prog, new Color(240, 248, 255, 165));
        } else if (anim == Caballero.TipoAnimacion.PESADO) {
            double curva = Math.min(1.0, prog * 1.7);
            pitchDer = -2.6 + curva * 2.9;
            yawDer = 0.35 - curva * 0.9;
            dibujarEstelaCorte3D(lista, x, yTorsoBase + 1.10, z, rot, 2.7, prog, new Color(90, 235, 255, 190));
        } else if (anim == Caballero.TipoAnimacion.PUNIO) {
            double empuje = Math.sin(prog * Math.PI);
            pitchDer = -0.3 - empuje * 1.3;
        }

        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.26, 0, 0.20, 0.52, 0.20, new Color(115, 128, 145));

        if (caballero.isTieneEspada()) {
            Color colorHoja = new Color(225, 232, 242);
            if (carga >= 1.0) {
                colorHoja = new Color(120, 245, 255);
            } else if (carga > 0.2) {
                colorHoja = new Color(255, 230, 130);
            }
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.08, 0.09, 0.12, 0.26, new Color(90, 55, 30));
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.24, 0.34, 0.10, 0.09, new Color(220, 185, 65));
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.85, 0.11, 0.06, 1.15, colorHoja);
        }
    }

    private void dibujarEstelaCorte3D(List<Poligono3D> lista, double x, double y, double z,
                                      double rot, double radio, double progreso, Color color) {
        int segmentos = 6;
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

    private void construirEspadaClavada3D(List<Poligono3D> lista) {
        double ex = caballero.getEspadaX();
        double ez = caballero.getEspadaZ();
        double pulso = 0.75 + Math.sin(tiempoGlobal * 5.0) * 0.2;

        construirDiscoSuelo(lista, ex, ez, pulso, 12, new Color(255, 220, 80, 110));

        construirParteArticulada(lista, ex, 0, ez, tiempoGlobal * 0.6, 0, 0.55, 0, 0.2, 0.15, 0, 0, 0, 0, 0.10, 1.05, 0.06, new Color(225, 235, 245));
        construirParteArticulada(lista, ex, 0, ez, tiempoGlobal * 0.6, 0, 0.55, 0, 0.2, 0.15, 0, 0, 0.52, 0, 0.36, 0.09, 0.10, new Color(225, 185, 65));
        construirParteArticulada(lista, ex, 0, ez, tiempoGlobal * 0.6, 0, 0.55, 0, 0.2, 0.15, 0, 0, 0.68, 0, 0.10, 0.24, 0.10, new Color(95, 60, 35));
    }

    private void construirOndas3D(List<Poligono3D> lista) {
        for (OndaChoque o : ondas) {
            int alpha = Math.max(0, (int) (190 * (o.vida / o.vidaMax)));
            Color col = new Color(o.color.getRed(), o.color.getGreen(), o.color.getBlue(), alpha);
            int segs = 16;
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

            int alpha = Math.max(0, (int) (p.color.getAlpha() * (p.vida / p.vidaMax)));
            Color colFade = new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(), alpha);
            lista.add(new Poligono3D(poly, colFade, null, cam[2]));
        }
    }

    private void construirDiscoSuelo(List<Poligono3D> lista, double cx, double cz, double radio, int lados, Color color) {
        double[][] pts = new double[lados][3];
        for (int i = 0; i < lados; i++) {
            double a = (2 * Math.PI / lados) * i;
            pts[i][0] = cx + Math.cos(a) * radio;
            pts[i][1] = 0.03;
            pts[i][2] = cz + Math.sin(a) * radio;
        }
        agregarPoligono(lista, pts, color, null);
    }

    private void construirParteArticulada(List<Poligono3D> lista,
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

    private void agregarCarasCaja(List<Poligono3D> lista, double[][] mundo, Color color) {
        int[][] caras = {
            {0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7},
            {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}
        };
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

    private double[] proyectarPunto(double wx, double wy, double wz) {
        double[] c = aEspacioCamara(wx, wy, wz);
        if (c[2] <= Z_NEAR) return null;
        double sx = ANCHO / 2.0 + (c[0] * FOV) / c[2];
        double sy = ALTO / 2.0 - (c[1] * FOV) / c[2];
        return new double[]{sx, sy, c[2]};
    }

    private void agregarPoligono(List<Poligono3D> lista, double[][] verticesMundo, Color color, Color colorBorde) {
        int n = verticesMundo.length;
        double[][] camVerts = new double[n][3];
        for (int i = 0; i < n; i++) {
            camVerts[i] = aEspacioCamara(verticesMundo[i][0], verticesMundo[i][1], verticesMundo[i][2]);
        }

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
        lista.add(new Poligono3D(poly, color, colorBorde, profMedia));
    }

    private void dibujarHUD(Graphics2D g2) {
        // Panel Vida y Resistencia del Caballero
        g2.setColor(new Color(0, 0, 0, 155));
        g2.fillRoundRect(20, 20, 285, 115, 12, 12);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        g2.drawString("VIDA: " + caballero.getVidaActual() + " / " + caballero.getVidaMaxima(), 35, 45);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(35, 52, 250, 16);
        g2.setColor(new Color(215, 45, 45));
        int anchoVida = (int) (250 * ((double) caballero.getVidaActual() / caballero.getVidaMaxima()));
        g2.fillRect(35, 52, anchoVida, 16);

        g2.setColor(Color.WHITE);
        g2.drawString(String.format("RESISTENCIA: %.0f / %.0f", caballero.getResistenciaActual(), caballero.getResistenciaMaxima()), 35, 90);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(35, 97, 250, 16);
        g2.setColor(new Color(50, 195, 95));
        int anchoRes = (int) (250 * (caballero.getResistenciaActual() / caballero.getResistenciaMaxima()));
        g2.fillRect(35, 97, anchoRes, 16);

        // Panel Estado Espada / Escudo / Oleada y Enemigos
        int altoPanelDerecho = (oleadaActual >= 4) ? 180 : 158;
        g2.setColor(new Color(0, 0, 0, 155));
        g2.fillRoundRect(ANCHO - 315, 20, 295, altoPanelDerecho, 12, 12);

        g2.setColor(new Color(240, 200, 80));
        g2.drawString("OLEADA " + oleadaActual + "  (" + bajasEnOleada + "/" + bajasParaSiguienteOleada + " bajas)", ANCHO - 300, 45);

        g2.setColor(Color.WHITE);
        if (caballero.isTieneEspada()) {
            g2.drawString("ESPADA: Equipada [R: Lanzar]", ANCHO - 300, 70);
        } else {
            g2.setColor(Color.ORANGE);
            g2.drawString(String.format("ESPADA EN SUELO (%.1fs)", caballero.getTemporizadorEspada()), ANCHO - 300, 70);
        }

        g2.setColor(caballero.isBloqueando() ? Color.CYAN : Color.LIGHT_GRAY);
        g2.drawString(caballero.isBloqueando() ? "ESCUDO: Bloqueando [Q]" : "ESCUDO: Listo [Q]", ANCHO - 300, 95);

        g2.setColor(new Color(235, 235, 235));
        g2.drawString("ENEMIGOS EN ARENA: " + contarEnemigosActivos() + " / " + getMaxEnemigosSimultaneos() + "  (Bajas: " + enemigosDerrotados + ")", ANCHO - 300, 122);

        g2.setColor(new Color(165, 225, 150));
        g2.drawString("Duendes: " + contarDuendesActivos() + " / " + Duende.MAX_EN_ARENA, ANCHO - 300, 146);

        if (oleadaActual >= 4) {
            g2.setColor(new Color(245, 125, 115));
            g2.drawString("Ogros ligeros: " + contarOgrosActivos() + " / " + OgroLigero.MAX_EN_ARENA, ANCHO - 300, 170);
        }

        // Anuncio central al iniciar o cambiar de oleada
        if (tiempoAnuncioOleada > 0) {
            g2.setFont(new Font("Serif", Font.BOLD, 28));
            FontMetrics fmOl = g2.getFontMetrics();
            int wOl = fmOl.stringWidth(anuncioOleada);
            g2.setColor(new Color(0, 0, 0, 175));
            g2.fillRoundRect(ANCHO / 2 - wOl / 2 - 20, 70, wOl + 40, 44, 12, 12);
            g2.setColor(new Color(245, 205, 85));
            g2.drawString(anuncioOleada, ANCHO / 2 - wOl / 2, 100);
        }

        if (caballero.estaCercaDeEspada()) {
            g2.setColor(new Color(0, 0, 0, 185));
            g2.fillRoundRect(ANCHO / 2 - 140, ALTO / 2 + 80, 280, 36, 10, 10);
            g2.setColor(Color.YELLOW);
            g2.drawString("Pulsa [R] para recoger la espada", ANCHO / 2 - 118, ALTO / 2 + 103);
        }

        String msg = caballero.getMensajeHUD();
        if (!msg.isEmpty()) {
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            FontMetrics fm = g2.getFontMetrics();
            int w = fm.stringWidth(msg);
            g2.setColor(new Color(0, 0, 0, 160));
            g2.fillRoundRect(ANCHO / 2 - w / 2 - 14, 24, w + 28, 32, 10, 10);
            g2.setColor(new Color(255, 235, 130));
            g2.drawString(msg, ANCHO / 2 - w / 2, 46);
        }

        double carga = caballero.getProgresoCarga();
        if (carga > 0) {
            g2.setColor(new Color(0, 0, 0, 185));
            g2.fillRoundRect(ANCHO / 2 - 110, ALTO - 95, 220, 24, 8, 8);
            g2.setColor(carga >= 1.0 ? new Color(75, 240, 255) : new Color(255, 210, 50));
            g2.fillRoundRect(ANCHO / 2 - 107, ALTO - 92, (int) (214 * carga), 18, 6, 6);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            g2.drawString(carga >= 1.0 ? "¡ATAQUE PESADO LISTO!" : "Cargando ataque pesado...", ANCHO / 2 - 88, ALTO - 104);
        }

        if (!caballero.estaVivo()) {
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

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(new Color(0, 0, 0, 125));
        g2.fillRoundRect(20, ALTO - 44, 595, 26, 8, 8);
        g2.setColor(Color.WHITE);
        g2.drawString("AWSD: Mover | Clic Der.: Cámara | Clic Izq.: Atacar (2s Pesado) | Q: Bloquear | R: Espada | ESC: Menú", 32, ALTO - 27);
    }

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();

        if (code == KeyEvent.VK_ESCAPE && alVolverAlMenu != null) {
            detener();
            alVolverAlMenu.run();
            return;
        }

        if (!caballero.estaVivo() && code == KeyEvent.VK_ENTER) {
            iniciarPartida(personajeActualId);
            return;
        }

        if (code < teclas.length) {
            if (!teclas[code] && code == KeyEvent.VK_R && caballero.estaVivo()) {
                caballero.habilidadEspecial(enemigos);
            }
            teclas[code] = true;
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        if (code < teclas.length) {
            teclas[code] = false;
        }
    }

    @Override public void keyTyped(KeyEvent e) {}

    @Override
    public void mousePressed(MouseEvent e) {
        if (!caballero.estaVivo()) return;

        if (SwingUtilities.isLeftMouseButton(e)) {
            caballero.ataquePrincipalPresionado();
        } else if (SwingUtilities.isRightMouseButton(e)) {
            clicDerechoMantenido = true;
            ultimoRatonX = e.getX();
            ultimoRatonY = e.getY();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (SwingUtilities.isLeftMouseButton(e) && caballero.estaVivo()) {
            caballero.ataquePrincipalSoltado(enemigos);
        } else if (SwingUtilities.isRightMouseButton(e)) {
            clicDerechoMantenido = false;
            ultimoRatonX = -1;
            ultimoRatonY = -1;
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {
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

    @Override public void mouseMoved(MouseEvent e) {}
    @Override public void mouseClicked(MouseEvent e) {}
    @Override public void mouseEntered(MouseEvent e) {}
    @Override public void mouseExited(MouseEvent e) {}
}