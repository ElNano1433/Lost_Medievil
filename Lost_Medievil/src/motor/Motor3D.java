package motor;

import enemigos.Enemigo;
import enemigos.duende.Duende;
import enemigos.ogroligero.OgroLigero;
import enemigos.ogropesado.OgroPesado;
import entidades.Entidad;
import entidades.Personaje;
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
    private double temporizadorSpawnOgroPesado = 0.0;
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

        intentarSpawnearDuende();
        temporizadorSpawnDuende = 4.5;
        temporizadorSpawnOgro = 1.5;
        temporizadorSpawnOgroPesado = 2.0;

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
                double d = caballero.distanciaA(e);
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

            // 1. Generación de Duendes
            temporizadorSpawnDuende -= dt;
            if (temporizadorSpawnDuende <= 0) {
                intentarSpawnearDuende();
                temporizadorSpawnDuende = Math.max(1.8, 4.5 - (oleadaActual - 1) * 0.25);
            }

            // 2. Generación de Ogros ligeros desde Oleada 4
            if (oleadaActual >= 4) {
                temporizadorSpawnOgro -= dt;
                if (temporizadorSpawnOgro <= 0) {
                    intentarSpawnearOgroLigero();
                    temporizadorSpawnOgro = Math.max(3.2, 6.2 - (oleadaActual - 4) * 0.4);
                }
            }

            // 3. Generación de Ogros pesados desde Oleada 7 (solo oleadas impares)
            if (oleadaActual >= OgroPesado.OLEADA_APARICION && oleadaActual % 2 == 1) {
                temporizadorSpawnOgroPesado -= dt;
                if (temporizadorSpawnOgroPesado <= 0) {
                    intentarSpawnearOgroPesado();
                    temporizadorSpawnOgroPesado = Math.max(4.5, 7.5 - (oleadaActual - 7) * 0.25);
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

    private void intentarSpawnearOgroPesado() {
        int maxPermitido = OgroPesado.getMaxEnArena(oleadaActual);
        if (maxPermitido <= 0) return;
        if (contarEnemigosActivos() >= getMaxEnemigosSimultaneos()) return;
        if (contarOgrosPesadosActivos() >= maxPermitido) return;

        double[] pos = obtenerPosicionPuertaAleatoria();
        OgroPesado ogroPesado = new OgroPesado(pos[0], pos[1]);
        ogroPesado.rotacionY = Math.atan2(caballero.x - pos[0], caballero.z - pos[1]);
        enemigos.add(ogroPesado);

        sacudidaCamara = Math.max(sacudidaCamara, 0.45);
        ondas.add(new OndaChoque(pos[0], pos[1], 3.4, 0.55, new Color(215, 150, 65)));
        for (int i = 0; i < 18; i++) {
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
                    caballero.registrarBajaEnemigo();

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

                enemigo.actualizarIA(caballero, enemigos, dt);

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
        // 1. Transición a Fase 2 (Furia)
        if (op.consumirEventoEnfurecer()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.75);
            ondas.add(new OndaChoque(op.x, op.z, 5.0, 0.65, new Color(235, 65, 45)));
            for (int i = 0; i < 28; i++) {
                double ang = (2 * Math.PI / 28) * i;
                double vel = 1.5 + random.nextDouble() * 3.2;
                particulas.add(new Particula(
                    op.x + Math.cos(ang) * 0.5, 0.4 + random.nextDouble() * 1.6, op.z + Math.sin(ang) * 0.5,
                    Math.cos(ang) * vel, 1.8 + random.nextDouble() * 2.0, Math.sin(ang) * vel,
                    0.8, 0.18, new Color(245, 85, 45, 235), false
                ));
            }
        }

        // 2. Tajo horizontal
        if (op.consumirEventoGolpeTajo()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.40);
            double impX = op.x + Math.sin(op.rotacionY) * 1.8;
            double impZ = op.z + Math.cos(op.rotacionY) * 1.8;
            for (int i = 0; i < 10; i++) {
                particulas.add(new Particula(
                    impX, 1.1, impZ,
                    (random.nextDouble() - 0.5) * 3.0, 0.8 + random.nextDouble() * 1.5, (random.nextDouble() - 0.5) * 3.0,
                    0.45, 0.14, new Color(210, 180, 120, 210), true
                ));
            }
        }

        // 3. Aplastamiento Sísmico en área
        if (op.consumirEventoAplastamiento()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.85);
            ondas.add(new OndaChoque(op.x, op.z, OgroPesado.RADIO_APLASTAMIENTO, 0.55, new Color(240, 145, 50)));
            if (op.isEnfurecido()) {
                ondas.add(new OndaChoque(op.x, op.z, OgroPesado.RADIO_APLASTAMIENTO + 1.1, 0.70, new Color(235, 65, 45)));
            }
            for (int i = 0; i < 26; i++) {
                double ang = random.nextDouble() * Math.PI * 2;
                double vel = 2.0 + random.nextDouble() * 4.2;
                particulas.add(new Particula(
                    op.x + Math.cos(ang) * 0.8, 0.2, op.z + Math.sin(ang) * 0.8,
                    Math.cos(ang) * vel, 1.5 + random.nextDouble() * 2.8, Math.sin(ang) * vel,
                    0.65, 0.19, new Color(195, 165, 110, 230), true
                ));
            }
        }

        // 4. Estela de polvo durante la embestida
        if (op.getEstado() == OgroPesado.EstadoMiniboss.EMBESTIDA) {
            particulas.add(new Particula(
                op.x + (random.nextDouble() - 0.5) * 0.8, 0.15, op.z + (random.nextDouble() - 0.5) * 0.8,
                (random.nextDouble() - 0.5) * 1.5, 0.6 + random.nextDouble(), (random.nextDouble() - 0.5) * 1.5,
                0.45, 0.18, new Color(205, 175, 120, 200), true
            ));
        }

        // 5. Partículas ígneas cuando está enfurecido
        if (op.isEnfurecido() && random.nextDouble() < 0.45) {
            double ang = random.nextDouble() * Math.PI * 2;
            particulas.add(new Particula(
                op.x + Math.cos(ang) * 0.65, 0.4 + random.nextDouble() * 1.8, op.z + Math.sin(ang) * 0.65,
                0, 1.2 + random.nextDouble(), 0,
                0.55, 0.12, new Color(245, 80, 40, 215), false
            ));
        }

        // 6. Empujón al Caballero si fue alcanzado por embestida o aplastamiento
        double[] empuje = op.consumirEmpujeJugador();
        if (empuje != null && caballero.estaVivo()) {
            caballero.x += empuje[0];
            caballero.z += empuje[1];
            coliseo.resolverColisiones(caballero);
        }

        // 7. Detección de choque contra muro del coliseo durante embestida
        double distCentroAntes = Math.hypot(op.x, op.z);
        coliseo.resolverColisiones(op);
        double distCentroDespues = Math.hypot(op.x, op.z);
        if (distCentroAntes - distCentroDespues > 0.02) {
            op.notificarChoqueMuro();
        }

        if (op.consumirEventoChoqueMuro()) {
            sacudidaCamara = Math.max(sacudidaCamara, 0.70);
            ondas.add(new OndaChoque(op.x, op.z, 3.2, 0.45, new Color(215, 190, 145)));
            for (int i = 0; i < 18; i++) {
                particulas.add(new Particula(
                    op.x, 0.5 + random.nextDouble() * 1.5, op.z,
                    (random.nextDouble() - 0.5) * 3.5, 1.0 + random.nextDouble() * 2.2, (random.nextDouble() - 0.5) * 3.5,
                    0.6, 0.18, new Color(185, 170, 145, 225), true
                ));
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
        if (caballero.consumirEventoActivacionDivina()) {
            sacudidaCamara = 0.9;
            ondas.add(new OndaChoque(caballero.x, caballero.z, 5.5, 0.65, new Color(255, 225, 80)));
            for (int i = 0; i < 36; i++) {
                double ang = (2 * Math.PI / 36) * i;
                double vel = 1.2 + random.nextDouble() * 3.5;
                Color col = (i % 2 == 0) ? new Color(255, 225, 85, 245) : new Color(255, 252, 215, 245);
                particulas.add(new Particula(
                    caballero.x + Math.cos(ang) * 0.4,
                    0.3 + random.nextDouble() * 1.4,
                    caballero.z + Math.sin(ang) * 0.4,
                    Math.cos(ang) * vel, 2.2 + random.nextDouble() * 2.5, Math.sin(ang) * vel,
                    0.85, 0.16, col, false
                ));
            }
        }

        if (caballero.consumirEventoPulsoDanioDivino()) {
            ondas.add(new OndaChoque(caballero.x, caballero.z, 2.8, 0.45, new Color(255, 215, 70)));
            for (Entidad e : enemigos) {
                if (e instanceof Personaje && ((Personaje) e).estaVivo()) {
                    ((Personaje) e).recibirDanio(1);
                    particulas.add(new Particula(
                        e.x, 1.15, e.z,
                        (random.nextDouble() - 0.5) * 1.4, 1.4 + random.nextDouble(), (random.nextDouble() - 0.5) * 1.4,
                        0.42, 0.12, new Color(255, 225, 85, 240), false
                    ));
                }
            }
        }

        if (caballero.isInmunidadDivinaActiva()) {
            for (int i = 0; i < 2; i++) {
                double ang = random.nextDouble() * Math.PI * 2;
                double rad = 0.35 + random.nextDouble() * 0.55;
                Color colLuz = (i == 0) ? new Color(255, 220, 75, 225) : new Color(255, 250, 210, 220);
                particulas.add(new Particula(
                    caballero.x + Math.cos(ang) * rad,
                    0.1 + random.nextDouble() * 0.5,
                    caballero.z + Math.sin(ang) * rad,
                    -Math.sin(ang) * 0.45,
                    1.6 + random.nextDouble() * 1.2,
                    Math.cos(ang) * 0.45,
                    0.75, 0.10, colLuz, false
                ));
            }
        }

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
            Color colOnda = caballero.isInmunidadDivinaActiva() ? new Color(255, 225, 80) : new Color(90, 235, 255);
            ondas.add(new OndaChoque(impX, impZ, 4.2, 0.45, colOnda));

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
            Color colCorte = caballero.isInmunidadDivinaActiva()
                    ? new Color(255, 235, 110, 235)
                    : new Color(245, 250, 255, 220);
            for (int i = 0; i < 6; i++) {
                particulas.add(new Particula(
                    impX, 1.15, impZ,
                    (random.nextDouble() - 0.5) * 2.5, 0.5 + random.nextDouble() * 1.5, (random.nextDouble() - 0.5) * 2.5,
                    0.3, 0.09, colCorte, true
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
            } else if (e instanceof OgroPesado) {
                construirOgroPesado3D(listaRender, (OgroPesado) e);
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

        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.27, 0, 0.22, 0.56, 0.22, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.38, 0, 0.26, 0.28, 0.26, armaduraLigera);
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.54, 0.22, 0.07, 0.07, 0.78, mangoHacha);
        construirParteArticulada(lista, x, yBase, z, rot, -0.50, 1.42, 0, pitchIzq, 0.12, yawIzq, 0, -0.54, 0.50, 0.06, 0.34, 0.26, filoHacha);

        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.27, 0, 0.22, 0.56, 0.22, pielRoja);
        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.54, 0.22, 0.07, 0.07, 0.78, mangoHacha);
        construirParteArticulada(lista, x, yBase, z, rot, 0.50, 1.42, 0, pitchDer, -0.12, yawDer, 0, -0.54, 0.50, 0.06, 0.34, 0.26, filoHacha);
    }

    /**
     * Modelo 3D Low-Poly del Miniboss Ogro Pesado con telegrafiado en el suelo,
     * poses de embestida, aplastamiento sísmico, aturdimiento y Fase 2 enfurecida.
     */
    private void construirOgroPesado3D(List<Poligono3D> lista, OgroPesado ogro) {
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

        // Anillo de advertencia en el suelo durante Aplastamiento Sísmico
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

        // Sombra amplia (o aura roja en Fase 2)
        if (furia) {
            construirDiscoSuelo(lista, x, z, 1.35 + Math.sin(tiempoGlobal * 7.0) * 0.12, 14, new Color(235, 65, 40, 95));
        }
        construirDiscoSuelo(lista, x, z, 1.05, 12, new Color(0, 0, 0, 95));

        double bob = Math.abs(Math.sin(ciclo)) * 0.06 * vel + Math.sin(idle * 2.2) * 0.025;
        double agachado = (estado == OgroPesado.EstadoMiniboss.PREP_EMBESTIDA || estado == OgroPesado.EstadoMiniboss.ATURDIDO) ? -0.14 : 0.0;
        double yBase = y + bob + agachado;

        double angPiernaIzq = Math.sin(ciclo) * 0.52 * vel;
        double angPiernaDer = -Math.sin(ciclo) * 0.52 * vel;

        // Piernas musculosas y botas cuadradas marrones
        construirParteArticulada(lista, x, yBase, z, rot, -0.28, 0.92, 0, angPiernaIzq, 0, 0, 0, -0.26, 0, 0.34, 0.52, 0.34, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, -0.28, 0.92, 0, angPiernaIzq, 0, 0, 0, -0.66, 0.05, 0.38, 0.36, 0.46, botaMarron);

        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.92, 0, angPiernaDer, 0, 0, 0, -0.26, 0, 0.34, 0.52, 0.34, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, 0.28, 0.92, 0, angPiernaDer, 0, 0, 0, -0.66, 0.05, 0.38, 0.36, 0.46, botaMarron);

        // Cinturón ancho marrón con hebilla cuadrada dorada, faldón frontal y placas laterales rojas
        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.00, 0, 0, 0, 0, 0, 0, 0, 0.98, 0.26, 0.64, cueroMarron);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.00, 0.34, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.06, oroHebilla);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 0.78, 0.32, 0, 0, 0, 0, 0, 0, 0.32, 0.34, 0.08, placaTerracota);
        construirParteArticulada(lista, x, yBase, z, rot, -0.52, 0.82, 0.0, 0, 0.12, 0, 0, 0, 0, 0.10, 0.34, 0.42, placaTerracota);
        construirParteArticulada(lista, x, yBase, z, rot, 0.52, 0.82, 0.0, 0, -0.12, 0, 0, 0, 0, 0.10, 0.34, 0.42, placaTerracota);

        // Inclinación del torso según estado (embestida con hombro izquierdo adelantado)
        double pitchTorso = 0.05;
        double yawTorso = 0.0;
        if (estado == OgroPesado.EstadoMiniboss.PREP_EMBESTIDA || estado == OgroPesado.EstadoMiniboss.EMBESTIDA) {
            pitchTorso = 0.38;
            yawTorso = 0.42; // Adelanta la hombrera izquierda con pinchos
        } else if (estado == OgroPesado.EstadoMiniboss.ATURDIDO) {
            pitchTorso = 0.30;
        }

        // Torso masivo cuadrado y correa diagonal de cuero en el pecho
        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.56, 0.02, pitchTorso, 0, yawTorso, 0, 0, 0, 1.06, 0.92, 0.64, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 1.58, 0.34, pitchTorso, -0.55, yawTorso, 0, 0, 0, 1.05, 0.16, 0.06, cueroMarron);

        // Hombrera izquierda gigante (terracota con marco de acero y 3 pinchos)
        construirParteArticulada(lista, x, yBase, z, rot, -0.66, 1.92, 0, pitchTorso, 0.25, yawTorso, 0, 0, 0, 0.50, 0.34, 0.64, bordeAcero);
        construirParteArticulada(lista, x, yBase, z, rot, -0.68, 1.98, 0, pitchTorso, 0.25, yawTorso, 0, 0, 0, 0.38, 0.26, 0.50, placaTerracota);
        construirParteArticulada(lista, x, yBase, z, rot, -0.74, 2.15, 0.0, pitchTorso, 0.25, yawTorso, 0, 0, 0, 0.10, 0.16, 0.10, pinchoHueso);
        construirParteArticulada(lista, x, yBase, z, rot, -0.70, 2.12, 0.17, pitchTorso + 0.2, 0.25, yawTorso, 0, 0, 0, 0.09, 0.14, 0.09, pinchoHueso);
        construirParteArticulada(lista, x, yBase, z, rot, -0.70, 2.12, -0.17, pitchTorso - 0.2, 0.25, yawTorso, 0, 0, 0, 0.09, 0.14, 0.09, pinchoHueso);

        // Cabeza cúbica baja, marca roja frontal, ceño, ojos (brillantes en furia) y colmillos
        Color colorOjos = furia ? new Color(255, 95, 35) : new Color(40, 38, 28);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 2.22, 0.08, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.56, 0.54, 0.56, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 2.38, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.10, 0.20, 0.03, placaTerracota);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 2.28, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.44, 0.07, 0.05, pielOlivaOscura);
        construirParteArticulada(lista, x, yBase, z, rot, -0.13, 2.22, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.08, 0.05, 0.03, colorOjos);
        construirParteArticulada(lista, x, yBase, z, rot, 0.13, 2.22, 0.37, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.08, 0.05, 0.03, colorOjos);
        construirParteArticulada(lista, x, yBase, z, rot, 0, 2.04, 0.14, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.50, 0.16, 0.48, pielOlivaOscura);
        construirParteArticulada(lista, x, yBase, z, rot, -0.16, 2.14, 0.38, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.06, 0.13, 0.06, new Color(242, 236, 215));
        construirParteArticulada(lista, x, yBase, z, rot, 0.16, 2.14, 0.38, pitchTorso * 0.5, 0, 0, 0, 0, 0, 0.06, 0.13, 0.06, new Color(242, 236, 215));

        // Poses de brazos y hacha gigante según el estado de miniboss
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

        // Brazo izquierdo con brazalete metálico rectangular
        construirParteArticulada(lista, x, yBase, z, rot, -0.68, 1.76, 0, pitchIzq, 0.10, 0, 0, -0.34, 0, 0.32, 0.72, 0.32, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, -0.68, 1.76, 0, pitchIzq, 0.10, 0, -0.04, -0.46, 0, 0.36, 0.34, 0.36, bordeAcero);

        // Brazo derecho con muñequera de cuero marrón y Hacha de Batalla de Doble Filo
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.34, 0, 0.32, 0.72, 0.32, pielOliva);
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.48, 0, 0.35, 0.26, 0.35, cueroMarron);

        // Mango largo de madera con pomo metálico inferior
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, 0.28, 0.10, 0.10, 1.35, cueroMarron);
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, -0.42, 0.14, 0.14, 0.12, bordeAcero);

        // Cabeza central dorada del hacha + doble hoja simétrica con bisel claro
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, 0.82, 0.18, 0.22, 0.26, oroHebilla);
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.68, 0.82, 0.08, 0.72, 0.36, filoAcero);
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -0.30, 0.82, 0.07, 0.14, 0.44, biselFilo);
        construirParteArticulada(lista, x, yBase, z, rot, 0.68, 1.76, 0, pitchDer, rollDer, yawDer, 0, -1.06, 0.82, 0.07, 0.14, 0.44, biselFilo);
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
        boolean divino = caballero.isInmunidadDivinaActiva();

        if (divino) {
            double pulsoAura = 1.25 + Math.sin(tiempoGlobal * 6.0) * 0.14;
            construirDiscoSuelo(lista, x, z, pulsoAura, 16, new Color(255, 215, 65, 95));
            construirDiscoSuelo(lista, x, z, 0.85, 14, new Color(255, 250, 195, 140));
        } else {
            construirDiscoSuelo(lista, x, z, 0.72, 10, new Color(0, 0, 0, 85));
        }

        double bobCaminar = Math.abs(Math.sin(ciclo)) * 0.08 * vel;
        double respiracion = Math.sin(idle * 3.0) * 0.025 * (1.0 - vel);
        double agachadoBloqueo = bloqueando ? -0.10 : (carga > 0 ? -0.12 * carga : 0.0);
        double yTorsoBase = y + bobCaminar + respiracion + agachadoBloqueo;

        double angPiernaIzq = Math.sin(ciclo) * 0.65 * vel;
        double angPiernaDer = -Math.sin(ciclo) * 0.65 * vel;

        Color colorPierna = divino ? new Color(235, 192, 65) : new Color(95, 105, 120);
        Color colorBota = divino ? new Color(185, 138, 38) : new Color(65, 55, 50);
        Color colorCoraza = divino ? new Color(255, 218, 82) : new Color(135, 148, 165);
        Color colorEmblema = divino ? new Color(255, 252, 225) : new Color(220, 185, 65);
        Color colorHombrera = divino ? new Color(255, 232, 118) : new Color(155, 168, 185);
        Color colorYelmo = divino ? new Color(255, 236, 130) : new Color(165, 176, 190);
        Color colorVisor = divino ? new Color(255, 252, 210) : new Color(30, 34, 42);
        Color colorPenacho = divino ? new Color(255, 250, 215) : new Color(195, 35, 35);
        Color colorCapaSup = divino ? new Color(255, 244, 185) : new Color(175, 30, 30);
        Color colorCapaInf = divino ? new Color(245, 210, 95) : new Color(150, 24, 24);
        Color colorBrazo = divino ? new Color(245, 205, 75) : new Color(115, 128, 145);
        Color colorEscudo = divino ? new Color(255, 228, 105) : new Color(50, 78, 130);
        Color colorEscudoCentro = divino ? new Color(255, 255, 235) : new Color(215, 180, 65);

        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.18, 0.72, 0.0, angPiernaIzq, 0, 0, 0, -0.25, 0, 0.22, 0.50, 0.24, colorPierna);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.18, 0.72, 0.0, angPiernaIzq, 0, 0, 0, -0.58, 0.04, 0.24, 0.22, 0.32, colorBota);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.18, 0.72, 0.0, angPiernaDer, 0, 0, 0, -0.25, 0, 0.22, 0.50, 0.24, colorPierna);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.18, 0.72, 0.0, angPiernaDer, 0, 0, 0, -0.58, 0.04, 0.24, 0.22, 0.32, colorBota);

        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 0.80, 0, 0, 0, 0, 0, 0, 0, 0.66, 0.16, 0.42, divino ? new Color(195, 148, 42) : new Color(85, 55, 35));
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.22, 0, 0, 0, 0, 0, 0, 0, 0.70, 0.72, 0.44, colorCoraza);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.28, 0.23, 0, 0, 0, 0, 0, 0, 0.24, 0.28, 0.05, colorEmblema);

        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.45, 1.48, 0, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.36, colorHombrera);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.45, 1.48, 0, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.36, colorHombrera);

        double giroCabeza = Math.sin(idle * 1.3) * 0.08 * (1.0 - vel);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.78, 0, 0, 0, giroCabeza, 0, 0, 0, 0.44, 0.46, 0.46, colorYelmo);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.80, 0, 0, 0, giroCabeza, 0, 0, 0.23, 0.34, 0.10, 0.05, colorVisor);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 2.08, 0, 0, 0, giroCabeza, 0, 0, -0.05, 0.12, 0.22, 0.56, colorPenacho);

        if (divino) {
            double yHalo = yTorsoBase + 2.38 + Math.sin(tiempoGlobal * 5.0) * 0.04;
            int segHalo = 12;
            double rHaloIn = 0.26;
            double rHaloOut = 0.35;
            for (int i = 0; i < segHalo; i++) {
                double a1 = tiempoGlobal * 2.0 + (2 * Math.PI / segHalo) * i;
                double a2 = tiempoGlobal * 2.0 + (2 * Math.PI / segHalo) * (i + 1);
                agregarPoligono(lista, new double[][]{
                    {x + Math.cos(a1) * rHaloIn, yHalo, z + Math.sin(a1) * rHaloIn},
                    {x + Math.cos(a1) * rHaloOut, yHalo, z + Math.sin(a1) * rHaloOut},
                    {x + Math.cos(a2) * rHaloOut, yHalo, z + Math.sin(a2) * rHaloOut},
                    {x + Math.cos(a2) * rHaloIn, yHalo, z + Math.sin(a2) * rHaloIn}
                }, new Color(255, 240, 120, 235), new Color(255, 255, 220));
            }
        }

        double ondeoCapa = 0.22 + vel * 0.45 + Math.sin(idle * 4.0 + ciclo) * 0.12;
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.50, -0.23, ondeoCapa, 0, 0, 0, -0.35, -0.04, 0.62, 0.72, 0.08, colorCapaSup);
        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.50, -0.23, ondeoCapa * 1.35, 0, 0, 0, -0.82, -0.06, 0.68, 0.42, 0.07, colorCapaInf);

        double pitchIzq, yawIzq;
        if (bloqueando) {
            pitchIzq = -1.25;
            yawIzq = 0.55;
        } else {
            pitchIzq = angPiernaDer * 0.55 - 0.15;
            yawIzq = 0.0;
        }
        construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.46, 1.40, 0, pitchIzq, 0, yawIzq, 0, -0.26, 0, 0.20, 0.52, 0.20, colorBrazo);

        if (bloqueando) {
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.0, 1.25, 0.58, 0, 0, 0, 0, 0, 0, 0.78, 0.92, 0.12, colorEscudo);
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.0, 1.25, 0.64, 0, 0, 0, 0, 0, 0, 0.24, 0.38, 0.05, colorEscudoCentro);
        } else {
            construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.48, 1.40, 0, pitchIzq, 0, 0, -0.16, -0.35, 0.12, 0.12, 0.78, 0.56, colorEscudo);
            construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.48, 1.40, 0, pitchIzq, 0, 0, -0.22, -0.35, 0.12, 0.05, 0.30, 0.22, colorEscudoCentro);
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
            Color colEstelaNormal = divino ? new Color(255, 235, 110, 195) : new Color(240, 248, 255, 165);
            dibujarEstelaCorte3D(lista, x, yTorsoBase + 1.18, z, rot, 1.85, prog, colEstelaNormal);
        } else if (anim == Caballero.TipoAnimacion.PESADO) {
            double curva = Math.min(1.0, prog * 1.7);
            pitchDer = -2.6 + curva * 2.9;
            yawDer = 0.35 - curva * 0.9;
            Color colEstelaPesada = divino ? new Color(255, 225, 75, 220) : new Color(90, 235, 255, 190);
            dibujarEstelaCorte3D(lista, x, yTorsoBase + 1.10, z, rot, 2.7, prog, colEstelaPesada);
        } else if (anim == Caballero.TipoAnimacion.PUNIO) {
            double empuje = Math.sin(prog * Math.PI);
            pitchDer = -0.3 - empuje * 1.3;
        }

        construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.26, 0, 0.20, 0.52, 0.20, colorBrazo);

        if (caballero.isTieneEspada()) {
            Color colorHoja = divino ? new Color(255, 250, 165) : new Color(225, 232, 242);
            if (carga >= 1.0) {
                colorHoja = divino ? new Color(255, 255, 230) : new Color(120, 245, 255);
            } else if (carga > 0.2) {
                colorHoja = new Color(255, 230, 130);
            }
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.08, 0.09, 0.12, 0.26, new Color(90, 55, 30));
            construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.24, 0.34, 0.10, 0.09, colorEmblema);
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
        boolean divino = caballero.isInmunidadDivinaActiva();

        // Panel Vida, Resistencia e Inmunidad Divina del Caballero
        g2.setColor(new Color(0, 0, 0, 165));
        g2.fillRoundRect(20, 20, 290, 162, 12, 12);

        g2.setColor(divino ? new Color(255, 235, 110) : Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        String textoVida = divino
                ? "VIDA: " + caballero.getVidaActual() + " / " + caballero.getVidaMaxima() + " (INMORTAL)"
                : "VIDA: " + caballero.getVidaActual() + " / " + caballero.getVidaMaxima();
        g2.drawString(textoVida, 35, 45);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(35, 52, 255, 16);
        g2.setColor(divino ? new Color(255, 215, 65) : new Color(215, 45, 45));
        int anchoVida = (int) (255 * ((double) caballero.getVidaActual() / caballero.getVidaMaxima()));
        g2.fillRect(35, 52, anchoVida, 16);

        g2.setColor(Color.WHITE);
        g2.drawString(String.format("RESISTENCIA: %.0f / %.0f", caballero.getResistenciaActual(), caballero.getResistenciaMaxima()), 35, 90);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(35, 97, 255, 16);
        g2.setColor(new Color(50, 195, 95));
        int anchoRes = (int) (255 * (caballero.getResistenciaActual() / caballero.getResistenciaMaxima()));
        g2.fillRect(35, 97, anchoRes, 16);

        // Barra de Habilidad Especial: Inmunidad Divina
        if (divino) {
            g2.setColor(new Color(255, 235, 100));
            g2.drawString(String.format("INMUNIDAD DIVINA: %.1fs", caballero.getTiempoInmunidadDivina()), 35, 136);
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(35, 143, 255, 16);
            g2.setColor(new Color(255, 240, 120));
            int anchoDiv = (int) (255 * (caballero.getTiempoInmunidadDivina() / caballero.getDuracionInmunidadDivina()));
            g2.fillRect(35, 143, anchoDiv, 16);
        } else if (caballero.isEspecialListo()) {
            g2.setColor(new Color(255, 225, 75));
            g2.drawString("INMUNIDAD DIVINA: ¡LISTA! [E]", 35, 136);
            g2.setColor(new Color(255, 215, 55));
            g2.fillRect(35, 143, 255, 16);
        } else {
            g2.setColor(new Color(235, 215, 145));
            g2.drawString("INMUNIDAD DIVINA: " + caballero.getBajasEspecialActuales() + " / " + caballero.getBajasParaEspecial() + " bajas", 35, 136);
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(35, 143, 255, 16);
            g2.setColor(new Color(225, 175, 45));
            int anchoEsp = (int) (255 * ((double) caballero.getBajasEspecialActuales() / caballero.getBajasParaEspecial()));
            g2.fillRect(35, 143, anchoEsp, 16);
        }

        // Barra Superior Central de Miniboss cuando hay un Ogro Pesado vivo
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

            // Marca del umbral del 50% (Fase 2)
            g2.setColor(new Color(255, 235, 130));
            g2.fillRect(barX + barW / 2 - 1, barY - 2, 2, 18);

            // Aviso de ataque especial del miniboss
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

        // Panel Estado Espada / Escudo / Oleada y Enemigos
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

        // Anuncio central al iniciar o cambiar de oleada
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
            g2.fillRoundRect(ANCHO / 2 - w / 2 - 14, 14, w + 28, 30, 10, 10);
            g2.setColor(new Color(255, 235, 130));
            g2.drawString(msg, ANCHO / 2 - w / 2, 35);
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
        g2.fillRoundRect(20, ALTO - 44, 675, 26, 8, 8);
        g2.setColor(Color.WHITE);
        String tiempoPesadoTxt = divino ? "0.5s" : "2s";
        g2.drawString("AWSD: Mover | Clic Der.: Cámara | Clic Izq.: Atacar (" + tiempoPesadoTxt + " Pesado) | Q: Bloquear | R: Espada | E: Inmunidad | ESC: Menú", 32, ALTO - 27);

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
            if (!teclas[code] && caballero.estaVivo()) {
                if (code == KeyEvent.VK_R) {
                } else if (code == KeyEvent.VK_E) {
                    caballero.activarInmunidadDivina();
                }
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

    @Override
    public void keyTyped(KeyEvent e) {
    }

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