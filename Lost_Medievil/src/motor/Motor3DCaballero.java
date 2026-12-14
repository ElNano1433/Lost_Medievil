package motor;

import entidades.Entidad;
import entidades.Personaje;
import escenario.Coliseo;
import herramientas.ModoAdminDev; // [DEV-ADMIN]
import personajes.caballero.Caballero;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Random;

public class Motor3DCaballero implements ControladorPersonaje {

    private final Motor3D motor;
    private Caballero caballero;
    private final Random random = new Random();
    private double temporizadorPolvoPasos = 0.0;

    public Motor3DCaballero(Motor3D motor, double x, double z) {
        this.motor = motor;
        this.caballero = new Caballero(x, z);
    }

    @Override
    public void reiniciar(double x, double z) {
        this.caballero = new Caballero(x, z);
        this.temporizadorPolvoPasos = 0.0;
    }

    @Override
    public Personaje getPersonaje() {
        return caballero;
    }

    public Caballero getCaballero() {
        return caballero;
    }

    // --- ACTUALIZACIÓN Y CONTROLES ---

    @Override
    public void actualizar(boolean[] teclas, double camYaw, Coliseo coliseo, double dt) {
        if (caballero.estaVivo()) {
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

        ModoAdminDev.mantenerInmortalidad(caballero); // [DEV-ADMIN]
    }

    @Override
    public void actualizarPostEnemigos(List<Entidad> enemigos, double dt) {
        ModoAdminDev.mantenerInmortalidad(caballero); // [DEV-ADMIN]
        generarEfectos(enemigos, dt);
    }

    @Override
    public void registrarBajaEnemigo() {
        caballero.registrarBajaEnemigo();
    }

    @Override
    public int curarFinOleada(double porcentaje) {
        int hpCurados = caballero.curarPorcentaje(porcentaje);
        generarEfectoCuracion();
        return hpCurados;
    }

    @Override
    public void procesarKeyPressed(KeyEvent e, boolean[] teclas, List<Entidad> enemigos) {
        ModoAdminDev.procesarKeyPressed(e, caballero); // [DEV-ADMIN]
        int code = e.getKeyCode();

        if (code < teclas.length && !teclas[code] && caballero.estaVivo()) {
            if (code == KeyEvent.VK_R) {
                ModoAdminDev.ejecutarConDanioAdmin(enemigos, () -> caballero.habilidadEspecial(enemigos)); // [DEV-ADMIN]
            } else if (code == KeyEvent.VK_E) {
                caballero.activarInmunidadDivina();
            }
        }
    }

    @Override
    public void procesarKeyReleased(KeyEvent e) {
        ModoAdminDev.procesarKeyReleased(e); // [DEV-ADMIN]
    }

    @Override
    public void procesarKeyTyped(KeyEvent e) {
        ModoAdminDev.procesarKeyTyped(e, caballero); // [DEV-ADMIN]
    }

    @Override
    public void procesarMousePressed(MouseEvent e) {
        if (caballero.estaVivo() && SwingUtilities.isLeftMouseButton(e)) {
            caballero.ataquePrincipalPresionado();
        }
    }

    @Override
    public void procesarMouseReleased(MouseEvent e, List<Entidad> enemigos) {
        if (caballero.estaVivo() && SwingUtilities.isLeftMouseButton(e)) {
            ModoAdminDev.ejecutarConDanioAdmin(enemigos, () -> caballero.ataquePrincipalSoltado(enemigos)); // [DEV-ADMIN]
        }
    }

    // --- EFECTOS VISUALES Y PARTÍCULAS DE HABILIDADES ---

    public void generarEfectoCuracion() {
        motor.agregarOnda(new Motor3D.OndaChoque(caballero.x, caballero.z, 2.8, 0.55, new Color(75, 235, 115)));
        for (int i = 0; i < 20; i++) {
            double ang = (2 * Math.PI / 20) * i;
            double radio = 0.55 + random.nextDouble() * 0.35;
            motor.agregarParticula(new Motor3D.Particula(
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

    private void generarEfectos(List<Entidad> enemigos, double dt) {
        if (caballero.consumirEventoActivacionDivina()) {
            motor.setSacudidaCamara(0.9);
            motor.agregarOnda(new Motor3D.OndaChoque(caballero.x, caballero.z, 5.5, 0.65, new Color(255, 225, 80)));
            for (int i = 0; i < 36; i++) {
                double ang = (2 * Math.PI / 36) * i;
                double vel = 1.2 + random.nextDouble() * 3.5;
                Color col = (i % 2 == 0) ? new Color(255, 225, 85, 245) : new Color(255, 252, 215, 245);
                motor.agregarParticula(new Motor3D.Particula(
                    caballero.x + Math.cos(ang) * 0.4,
                    0.3 + random.nextDouble() * 1.4,
                    caballero.z + Math.sin(ang) * 0.4,
                    Math.cos(ang) * vel, 2.2 + random.nextDouble() * 2.5, Math.sin(ang) * vel,
                    0.85, 0.16, col, false
                ));
            }
        }

        if (caballero.consumirEventoPulsoDanioDivino()) {
            motor.agregarOnda(new Motor3D.OndaChoque(caballero.x, caballero.z, 2.8, 0.45, new Color(255, 215, 70)));
            for (Entidad e : enemigos) {
                if (e instanceof Personaje && ((Personaje) e).estaVivo()) {
                    ((Personaje) e).recibirDanio(1);
                    motor.agregarParticula(new Motor3D.Particula(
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
                motor.agregarParticula(new Motor3D.Particula(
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
                    motor.agregarParticula(new Motor3D.Particula(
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
            motor.agregarParticula(new Motor3D.Particula(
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
            motor.setSacudidaCamara(0.75);
            double impX = caballero.x + Math.sin(caballero.rotacionY) * 1.8;
            double impZ = caballero.z + Math.cos(caballero.rotacionY) * 1.8;
            Color colOnda = caballero.isInmunidadDivinaActiva() ? new Color(255, 225, 80) : new Color(90, 235, 255);
            motor.agregarOnda(new Motor3D.OndaChoque(impX, impZ, 4.2, 0.45, colOnda));

            for (int i = 0; i < 24; i++) {
                double ang = random.nextDouble() * Math.PI * 2;
                double vel = 2.0 + random.nextDouble() * 4.5;
                Color col = (i % 2 == 0) ? new Color(255, 220, 90) : new Color(100, 235, 255);
                motor.agregarParticula(new Motor3D.Particula(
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
                motor.agregarParticula(new Motor3D.Particula(
                    impX, 1.15, impZ,
                    (random.nextDouble() - 0.5) * 2.5, 0.5 + random.nextDouble() * 1.5, (random.nextDouble() - 0.5) * 2.5,
                    0.3, 0.09, colCorte, true
                ));
            }
        }
    }

    // --- ESTRUCTURA Y RENDERIZADO 3D DEL CABALLERO ---

    @Override
    public void construirModelo3D(List<Motor3D.Poligono3D> lista) {
        double tiempoGlobal = motor.getTiempoGlobal();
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
            motor.construirDiscoSuelo(lista, x, z, pulsoAura, 16, new Color(255, 215, 65, 95));
            motor.construirDiscoSuelo(lista, x, z, 0.85, 14, new Color(255, 250, 195, 140));
        } else {
            motor.construirDiscoSuelo(lista, x, z, 0.72, 10, new Color(0, 0, 0, 85));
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

        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.18, 0.72, 0.0, angPiernaIzq, 0, 0, 0, -0.25, 0, 0.22, 0.50, 0.24, colorPierna);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.18, 0.72, 0.0, angPiernaIzq, 0, 0, 0, -0.58, 0.04, 0.24, 0.22, 0.32, colorBota);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.18, 0.72, 0.0, angPiernaDer, 0, 0, 0, -0.25, 0, 0.22, 0.50, 0.24, colorPierna);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.18, 0.72, 0.0, angPiernaDer, 0, 0, 0, -0.58, 0.04, 0.24, 0.22, 0.32, colorBota);

        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 0.80, 0, 0, 0, 0, 0, 0, 0, 0.66, 0.16, 0.42, divino ? new Color(195, 148, 42) : new Color(85, 55, 35));
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.22, 0, 0, 0, 0, 0, 0, 0, 0.70, 0.72, 0.44, colorCoraza);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.28, 0.23, 0, 0, 0, 0, 0, 0, 0.24, 0.28, 0.05, colorEmblema);

        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.45, 1.48, 0, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.36, colorHombrera);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.45, 1.48, 0, 0, 0, 0, 0, 0, 0, 0.28, 0.26, 0.36, colorHombrera);

        double giroCabeza = Math.sin(idle * 1.3) * 0.08 * (1.0 - vel);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.78, 0, 0, 0, giroCabeza, 0, 0, 0, 0.44, 0.46, 0.46, colorYelmo);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.80, 0, 0, 0, giroCabeza, 0, 0, 0.23, 0.34, 0.10, 0.05, colorVisor);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 2.08, 0, 0, 0, giroCabeza, 0, 0, -0.05, 0.12, 0.22, 0.56, colorPenacho);

        if (divino) {
            double yHalo = yTorsoBase + 2.38 + Math.sin(tiempoGlobal * 5.0) * 0.04;
            int segHalo = 12;
            double rHaloIn = 0.26;
            double rHaloOut = 0.35;
            for (int i = 0; i < segHalo; i++) {
                double a1 = tiempoGlobal * 2.0 + (2 * Math.PI / segHalo) * i;
                double a2 = tiempoGlobal * 2.0 + (2 * Math.PI / segHalo) * (i + 1);
                motor.agregarPoligono(lista, new double[][]{
                    {x + Math.cos(a1) * rHaloIn, yHalo, z + Math.sin(a1) * rHaloIn},
                    {x + Math.cos(a1) * rHaloOut, yHalo, z + Math.sin(a1) * rHaloOut},
                    {x + Math.cos(a2) * rHaloOut, yHalo, z + Math.sin(a2) * rHaloOut},
                    {x + Math.cos(a2) * rHaloIn, yHalo, z + Math.sin(a2) * rHaloIn}
                }, new Color(255, 240, 120, 235), new Color(255, 255, 220));
            }
        }

        double ondeoCapa = 0.22 + vel * 0.45 + Math.sin(idle * 4.0 + ciclo) * 0.12;
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.50, -0.23, ondeoCapa, 0, 0, 0, -0.35, -0.04, 0.62, 0.72, 0.08, colorCapaSup);
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0, 1.50, -0.23, ondeoCapa * 1.35, 0, 0, 0, -0.82, -0.06, 0.68, 0.42, 0.07, colorCapaInf);

        double pitchIzq, yawIzq;
        if (bloqueando) {
            pitchIzq = -1.25;
            yawIzq = 0.55;
        } else {
            pitchIzq = angPiernaDer * 0.55 - 0.15;
            yawIzq = 0.0;
        }
        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.46, 1.40, 0, pitchIzq, 0, yawIzq, 0, -0.26, 0, 0.20, 0.52, 0.20, colorBrazo);

        if (bloqueando) {
            motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.0, 1.25, 0.58, 0, 0, 0, 0, 0, 0, 0.78, 0.92, 0.12, colorEscudo);
            motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.0, 1.25, 0.64, 0, 0, 0, 0, 0, 0, 0.24, 0.38, 0.05, colorEscudoCentro);
        } else {
            motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.48, 1.40, 0, pitchIzq, 0, 0, -0.16, -0.35, 0.12, 0.12, 0.78, 0.56, colorEscudo);
            motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, -0.48, 1.40, 0, pitchIzq, 0, 0, -0.22, -0.35, 0.12, 0.05, 0.30, 0.22, colorEscudoCentro);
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
            motor.dibujarEstelaCorte3D(lista, x, yTorsoBase + 1.18, z, rot, 1.85, prog, colEstelaNormal);
        } else if (anim == Caballero.TipoAnimacion.PESADO) {
            double curva = Math.min(1.0, prog * 1.7);
            pitchDer = -2.6 + curva * 2.9;
            yawDer = 0.35 - curva * 0.9;
            Color colEstelaPesada = divino ? new Color(255, 225, 75, 220) : new Color(90, 235, 255, 190);
            motor.dibujarEstelaCorte3D(lista, x, yTorsoBase + 1.10, z, rot, 2.7, prog, colEstelaPesada);
        } else if (anim == Caballero.TipoAnimacion.PUNIO) {
            double empuje = Math.sin(prog * Math.PI);
            pitchDer = -0.3 - empuje * 1.3;
        }

        motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.26, 0, 0.20, 0.52, 0.20, colorBrazo);

        if (caballero.isTieneEspada()) {
            Color colorHoja = divino ? new Color(255, 250, 165) : new Color(225, 232, 242);
            if (carga >= 1.0) {
                colorHoja = divino ? new Color(255, 255, 230) : new Color(120, 245, 255);
            } else if (carga > 0.2) {
                colorHoja = new Color(255, 230, 130);
            }
            motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.08, 0.09, 0.12, 0.26, new Color(90, 55, 30));
            motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.24, 0.34, 0.10, 0.09, colorEmblema);
            motor.construirParteArticulada(lista, x, yTorsoBase, z, rot, 0.46 + vibracion, 1.40, 0, pitchDer, rollDer, yawDer, 0, -0.52, 0.85, 0.11, 0.06, 1.15, colorHoja);
        } else {
            construirEspadaClavada3D(lista, tiempoGlobal);
        }
    }

    private void construirEspadaClavada3D(List<Motor3D.Poligono3D> lista, double tiempoGlobal) {
        double ex = caballero.getEspadaX();
        double ez = caballero.getEspadaZ();
        double pulso = 0.75 + Math.sin(tiempoGlobal * 5.0) * 0.2;

        motor.construirDiscoSuelo(lista, ex, ez, pulso, 12, new Color(255, 220, 80, 110));

        motor.construirParteArticulada(lista, ex, 0, ez, tiempoGlobal * 0.6, 0, 0.55, 0, 0.2, 0.15, 0, 0, 0, 0, 0.10, 1.05, 0.06, new Color(225, 235, 245));
        motor.construirParteArticulada(lista, ex, 0, ez, tiempoGlobal * 0.6, 0, 0.55, 0, 0.2, 0.15, 0, 0, 0.52, 0, 0.36, 0.09, 0.10, new Color(225, 185, 65));
        motor.construirParteArticulada(lista, ex, 0, ez, tiempoGlobal * 0.6, 0, 0.55, 0, 0.2, 0.15, 0, 0, 0.68, 0, 0.10, 0.24, 0.10, new Color(95, 60, 35));
    }

    // --- HUD DEL CABALLERO ---

    @Override
    public void dibujarHUD(Graphics2D g2, int ancho, int alto, boolean miradaFijaCamara) {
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

        // Estado Espada y Escudo en panel derecho
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        g2.setColor(Color.WHITE);
        if (caballero.isTieneEspada()) {
            g2.drawString("ESPADA: Equipada [R: Lanzar]", ancho - 300, 70);
        } else {
            g2.setColor(Color.ORANGE);
            g2.drawString(String.format("ESPADA EN SUELO (%.1fs)", caballero.getTemporizadorEspada()), ancho - 300, 70);
        }

        g2.setColor(caballero.isBloqueando() ? Color.CYAN : Color.LIGHT_GRAY);
        g2.drawString(caballero.isBloqueando() ? "ESCUDO: Bloqueando [Q]" : "ESCUDO: Listo [Q]", ancho - 300, 95);

        if (caballero.estaCercaDeEspada()) {
            g2.setColor(new Color(0, 0, 0, 185));
            g2.fillRoundRect(ancho / 2 - 140, alto / 2 + 80, 280, 36, 10, 10);
            g2.setColor(Color.YELLOW);
            g2.drawString("Pulsa [R] para recoger la espada", ancho / 2 - 118, alto / 2 + 103);
        }

        String msg = caballero.getMensajeHUD();
        if (!msg.isEmpty()) {
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            FontMetrics fm = g2.getFontMetrics();
            int w = fm.stringWidth(msg);
            g2.setColor(new Color(0, 0, 0, 160));
            g2.fillRoundRect(ancho / 2 - w / 2 - 14, 14, w + 28, 30, 10, 10);
            g2.setColor(new Color(255, 235, 130));
            g2.drawString(msg, ancho / 2 - w / 2, 35);
        }

        double carga = caballero.getProgresoCarga();
        if (carga > 0) {
            g2.setColor(new Color(0, 0, 0, 185));
            g2.fillRoundRect(ancho / 2 - 110, alto - 95, 220, 24, 8, 8);
            g2.setColor(carga >= 1.0 ? new Color(75, 240, 255) : new Color(255, 210, 50));
            g2.fillRoundRect(ancho / 2 - 107, alto - 92, (int) (214 * carga), 18, 6, 6);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            g2.drawString(carga >= 1.0 ? "¡ATAQUE PESADO LISTO!" : "Cargando ataque pesado...", ancho / 2 - 88, alto - 104);
        }

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(new Color(0, 0, 0, 125));
        g2.fillRoundRect(20, alto - 44, 795, 26, 8, 8);
        g2.setColor(Color.WHITE);
        String tiempoPesadoTxt = divino ? "0.5s" : "2s";
        String estadoMiradaTxt = miradaFijaCamara ? "Desbloquear Mirada" : "Fijar Mirada";
        g2.drawString("AWSD: Mover | Clic Der.: Cámara | Ctrl Izq.: " + estadoMiradaTxt + " | Clic Izq.: Atacar (" + tiempoPesadoTxt + " Pesado) | Q: Bloquear | R: Espada | E: Inmunidad | ESC: Menú", 32, alto - 27);
    }
}