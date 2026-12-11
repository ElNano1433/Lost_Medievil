package motor;

import entidades.Entidad;
import entidades.Personaje;
import escenario.Coliseo;
import herramientas.ModoAdminDev; // [DEV-ADMIN]
import personajes.arquera.Arquera;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Random;

public class Motor3DArquera implements ControladorPersonaje {

    private final Motor3D motor;
    private Arquera arquera;
    private final Random random = new Random();
    private double temporizadorPolvoPasos = 0.0;
    private double temporizadorEstelaBoomerang = 0.0;
    private double temporizadorAuraTrance = 0.0;
    private double temporizadorEstelaFlechas = 0.0;

    // Estado de animación dinámica para dar naturalidad y fluidez
    private double rotacionAnterior = 0.0;
    private double velocidadGiroSuave = 0.0;
    private double impulsoDisparo = 0.0;
    private double[] ultimaZonaPreviaLluvia = null;

    public Motor3DArquera(Motor3D motor, double x, double z) {
        this.motor = motor;
        this.arquera = new Arquera(x, z);
        this.rotacionAnterior = arquera.rotacionY;
    }

    @Override
    public void reiniciar(double x, double z) {
        this.arquera = new Arquera(x, z);
        this.temporizadorPolvoPasos = 0.0;
        this.temporizadorEstelaBoomerang = 0.0;
        this.temporizadorAuraTrance = 0.0;
        this.temporizadorEstelaFlechas = 0.0;
        this.rotacionAnterior = arquera.rotacionY;
        this.velocidadGiroSuave = 0.0;
        this.impulsoDisparo = 0.0;
        this.ultimaZonaPreviaLluvia = null;
    }

    @Override
    public Personaje getPersonaje() {
        return arquera;
    }

    public Arquera getArquera() {
        return arquera;
    }

    // --- ACTUALIZACIÓN Y CONTROLES ---

    @Override
    public void actualizar(boolean[] teclas, double camYaw, Coliseo coliseo, double dt) {
        arquera.setRadioArena(coliseo.radioArena);

        if (arquera.estaVivo()) {
            // Bloqueo con arco manteniendo Q
            arquera.setBloqueando(teclas[KeyEvent.VK_Q]);

            // Movimiento AWSD relativo a la cámara
            double avance = 0, lateral = 0;
            if (teclas[KeyEvent.VK_W]) avance += 1;
            if (teclas[KeyEvent.VK_S]) avance -= 1;
            if (teclas[KeyEvent.VK_D]) lateral += 1;
            if (teclas[KeyEvent.VK_A]) lateral -= 1;

            arquera.mover(avance, lateral, camYaw, dt);

            if (arquera.isBloqueando() || arquera.isCargandoAtaque()
                    || arquera.isBotonAtaquePresionado()
                    || arquera.getAnimacionActual() != Arquera.TipoAnimacion.NINGUNA) {
                arquera.rotarSuavementeHacia(camYaw, 16.0 * dt);
            }

            arquera.actualizar(dt);
            coliseo.resolverColisiones(arquera);

            // Seguimiento suave de la velocidad angular para inclinar cuerpo, pelo y tela en los giros
            double diffRot = Math.atan2(
                Math.sin(arquera.rotacionY - rotacionAnterior),
                Math.cos(arquera.rotacionY - rotacionAnterior)
            );
            rotacionAnterior = arquera.rotacionY;
            double velAngularInst = (dt > 1e-5) ? (diffRot / dt) : 0.0;
            velAngularInst = Math.max(-6.0, Math.min(6.0, velAngularInst));
            velocidadGiroSuave += (velAngularInst - velocidadGiroSuave) * Math.min(1.0, dt * 10.0);

            impulsoDisparo = Math.max(0.0, impulsoDisparo - dt * 4.2);
        }

        ModoAdminDev.mantenerInmortalidad(arquera); // [DEV-ADMIN]
    }

    @Override
    public void actualizarPostEnemigos(List<Entidad> enemigos, double dt) {
        ModoAdminDev.mantenerInmortalidad(arquera); // [DEV-ADMIN]
        ModoAdminDev.ejecutarConDanioAdmin(enemigos, () -> arquera.actualizarProyectiles(enemigos, dt)); // [DEV-ADMIN]

        if (arquera.isCargandoAtaque() && arquera.getProgresoCarga() > 0.15) {
            ultimaZonaPreviaLluvia = arquera.calcularCentroLluviaObjetivo(enemigos);
        } else {
            ultimaZonaPreviaLluvia = null;
        }

        generarEfectos(dt);
    }

    @Override
    public void registrarBajaEnemigo() {
        arquera.registrarBajaEnemigo();
    }

    @Override
    public int curarFinOleada(double porcentaje) {
        int hpCurados = arquera.curarPorcentaje(porcentaje);
        generarEfectoCuracion();
        return hpCurados;
    }

    @Override
    public void procesarKeyPressed(KeyEvent e, boolean[] teclas, List<Entidad> enemigos) {
        ModoAdminDev.procesarKeyPressed(e, arquera); // [DEV-ADMIN]
        int code = e.getKeyCode();
        if (code < teclas.length && !teclas[code] && arquera.estaVivo()) {
            if (code == KeyEvent.VK_R) {
                ModoAdminDev.ejecutarConDanioAdmin(enemigos, () -> arquera.habilidadEspecial(enemigos)); // [DEV-ADMIN]
            } else if (code == KeyEvent.VK_F) {
                arquera.activarTranceViento();
            }
        }
    }

    @Override
    public void procesarKeyReleased(KeyEvent e) {
        ModoAdminDev.procesarKeyReleased(e); // [DEV-ADMIN]
    }

    @Override
    public void procesarKeyTyped(KeyEvent e) {
        ModoAdminDev.procesarKeyTyped(e, arquera); // [DEV-ADMIN]
    }

    @Override
    public void procesarMousePressed(MouseEvent e) {
        if (arquera.estaVivo() && SwingUtilities.isLeftMouseButton(e)) {
            arquera.ataquePrincipalPresionado();
        }
    }

    @Override
    public void procesarMouseReleased(MouseEvent e, List<Entidad> enemigos) {
        if (arquera.estaVivo() && SwingUtilities.isLeftMouseButton(e)) {
            if (arquera.isBotonAtaquePresionado()) {
                impulsoDisparo = Math.max(0.45, arquera.getProgresoCarga());
            }
            ModoAdminDev.ejecutarConDanioAdmin(enemigos, () -> arquera.ataquePrincipalSoltado(enemigos)); // [DEV-ADMIN]
        }
    }

    // --- EFECTOS VISUALES Y PARTÍCULAS ---

    private void generarEfectoCuracion() {
        motor.agregarOnda(new Motor3D.OndaChoque(arquera.x, arquera.z, 2.6, 0.50, new Color(75, 235, 115)));
        for (int i = 0; i < 18; i++) {
            double ang = (2 * Math.PI / 18) * i;
            double radio = 0.45 + random.nextDouble() * 0.30;
            motor.agregarParticula(new Motor3D.Particula(
                arquera.x + Math.cos(ang) * radio,
                0.2 + random.nextDouble() * 0.6,
                arquera.z + Math.sin(ang) * radio,
                Math.cos(ang) * 0.35,
                1.8 + random.nextDouble() * 1.3,
                Math.sin(ang) * 0.35,
                0.70, 0.12, new Color(85, 245, 130, 230), false
            ));
        }
    }

    private void generarEfectos(double dt) {
        boolean enTrance = arquera.isTranceVientoActivo();

        // Explosión de viento esmeralda y chispas doradas al activar el Trance del Viento
        if (arquera.consumirEventoActivarTrance()) {
            motor.setSacudidaCamara(0.45);
            motor.agregarOnda(new Motor3D.OndaChoque(arquera.x, arquera.z, 3.8, 0.55, new Color(45, 235, 145)));
            motor.agregarOnda(new Motor3D.OndaChoque(arquera.x, arquera.z, 2.4, 0.42, new Color(255, 220, 85)));
            for (int i = 0; i < 28; i++) {
                double ang = (2 * Math.PI / 28) * i;
                double rad = 0.4 + random.nextDouble() * 0.5;
                Color col = (i % 3 == 0) ? new Color(255, 228, 95, 240) : new Color(65, 248, 165, 235);
                motor.agregarParticula(new Motor3D.Particula(
                    arquera.x + Math.cos(ang) * rad,
                    0.15 + random.nextDouble() * 0.7,
                    arquera.z + Math.sin(ang) * rad,
                    Math.cos(ang + 0.8) * (1.8 + random.nextDouble() * 1.4),
                    1.6 + random.nextDouble() * 2.0,
                    Math.sin(ang + 0.8) * (1.8 + random.nextDouble() * 1.4),
                    0.75, 0.12, col, false
                ));
            }
        }

        // Destello de ráfaga al evadir un ataque durante el Trance del Viento
        if (arquera.consumirEventoEvasionTrance()) {
            motor.agregarOnda(new Motor3D.OndaChoque(arquera.x, arquera.z, 1.9, 0.28, new Color(80, 255, 180)));
            for (int i = 0; i < 14; i++) {
                double ang = (2 * Math.PI / 14) * i;
                motor.agregarParticula(new Motor3D.Particula(
                    arquera.x + Math.cos(ang) * 0.35,
                    0.7 + random.nextDouble() * 0.9,
                    arquera.z + Math.sin(ang) * 0.35,
                    Math.cos(ang) * (2.2 + random.nextDouble() * 1.2),
                    0.6 + random.nextDouble() * 1.2,
                    Math.sin(ang) * (2.2 + random.nextDouble() * 1.2),
                    0.38, 0.10, new Color(110, 255, 195, 235), false
                ));
            }
        }

        // Aura de viento esmeralda continua alrededor de los pies en Trance del Viento
        if (enTrance) {
            temporizadorAuraTrance += dt;
            if (temporizadorAuraTrance >= 0.045) {
                temporizadorAuraTrance = 0.0;
                double ang = motor.getTiempoGlobal() * 5.2 + random.nextDouble() * 1.4;
                double rad = 0.55 + random.nextDouble() * 0.45;
                Color colViento = (random.nextInt(4) == 0)
                        ? new Color(165, 255, 210, 220)
                        : new Color(45, 235, 145, 215);
                motor.agregarParticula(new Motor3D.Particula(
                    arquera.x + Math.cos(ang) * rad,
                    0.08 + random.nextDouble() * 0.22,
                    arquera.z + Math.sin(ang) * rad,
                    -Math.sin(ang) * 1.45,
                    1.35 + random.nextDouble() * 1.1,
                    Math.cos(ang) * 1.45,
                    0.52, 0.095, colViento, false
                ));
            }
        }

        // Estelas doradas en cada flecha disparada en Trance del Viento
        temporizadorEstelaFlechas += dt;
        if (temporizadorEstelaFlechas >= 0.025) {
            temporizadorEstelaFlechas = 0.0;
            for (Arquera.FlechaBasica f : arquera.getFlechasBasicas()) {
                if (f.enTrance) {
                    Color colOro = random.nextBoolean()
                            ? new Color(255, 218, 70, 235)
                            : new Color(255, 245, 155, 220);
                    motor.agregarParticula(new Motor3D.Particula(
                        f.x - Math.sin(f.rotY) * 0.35 + (random.nextDouble() - 0.5) * 0.08,
                        f.y + (random.nextDouble() - 0.5) * 0.08,
                        f.z - Math.cos(f.rotY) * 0.35 + (random.nextDouble() - 0.5) * 0.08,
                        (random.nextDouble() - 0.5) * 0.45,
                        0.15 + random.nextDouble() * 0.3,
                        (random.nextDouble() - 0.5) * 0.45,
                        0.26, 0.085, colOro, false
                    ));
                }
            }
            for (Arquera.LluviaFlechas lluvia : arquera.getLluviasActivas()) {
                if (!lluvia.enTrance) continue;
                for (Arquera.FlechaLluvia fl : lluvia.flechas) {
                    if (!fl.tocoSuelo && !fl.impactoEnemigo && random.nextInt(3) == 0) {
                        motor.agregarParticula(new Motor3D.Particula(
                            fl.x, fl.y + 0.65, fl.z,
                            (random.nextDouble() - 0.5) * 0.35,
                            0.6 + random.nextDouble() * 0.5,
                            (random.nextDouble() - 0.5) * 0.35,
                            0.24, 0.085, new Color(255, 225, 85, 230), false
                        ));
                    }
                }
            }
        }

        // Polvo al correr (con tinte de viento esmeralda durante el Trance)
        if (arquera.isEstaMoviendose()) {
            temporizadorPolvoPasos += dt;
            double intervaloPasos = enTrance ? 0.075 : 0.11;
            if (temporizadorPolvoPasos >= intervaloPasos) {
                temporizadorPolvoPasos = 0;
                Color colPaso = enTrance
                        ? new Color(85, 240, 165, 195)
                        : new Color(212, 184, 132, 165);
                motor.agregarParticula(new Motor3D.Particula(
                    arquera.x + (random.nextDouble() - 0.5) * 0.32,
                    0.07,
                    arquera.z + (random.nextDouble() - 0.5) * 0.32,
                    (random.nextDouble() - 0.5) * 0.7,
                    0.35 + random.nextDouble() * 0.5,
                    (random.nextDouble() - 0.5) * 0.7,
                    0.38, 0.11, colPaso, !enTrance
                ));
            }
        }

        // Partículas al cargar la lluvia de flechas
        double carga = arquera.getProgresoCarga();
        if (arquera.isCargandoAtaque() && carga > 0.18) {
            double ang = random.nextDouble() * Math.PI * 2.0;
            double radio = 0.55 + random.nextDouble() * 0.45;
            Color col = (carga >= 1.0)
                    ? new Color(110, 255, 175, 230)
                    : (enTrance ? new Color(255, 232, 95, 235) : new Color(245, 215, 95, 210));
            motor.agregarParticula(new Motor3D.Particula(
                arquera.x + Math.cos(ang) * radio,
                0.25 + random.nextDouble() * 0.6,
                arquera.z + Math.sin(ang) * radio,
                -Math.cos(ang) * 0.5,
                1.5 + random.nextDouble() * 1.2,
                -Math.sin(ang) * 0.5,
                0.45, 0.10, col, false
            ));
        }

        // Estela del boomerang volando
        Arquera.Boomerang b = arquera.getBoomerangActivo();
        if (b != null) {
            temporizadorEstelaBoomerang += dt;
            if (temporizadorEstelaBoomerang >= 0.03) {
                temporizadorEstelaBoomerang = 0.0;
                Color colEstela = b.regresando
                        ? new Color(100, 245, 185, 225)
                        : new Color(245, 205, 85, 225);
                motor.agregarParticula(new Motor3D.Particula(
                    b.x + (random.nextDouble() - 0.5) * 0.25,
                    b.y + (random.nextDouble() - 0.5) * 0.12,
                    b.z + (random.nextDouble() - 0.5) * 0.25,
                    (random.nextDouble() - 0.5) * 0.5,
                    0.2 + random.nextDouble() * 0.3,
                    (random.nextDouble() - 0.5) * 0.5,
                    0.30, 0.10, colEstela, false
                ));
            }
        }

        // Eventos de impacto de flecha básica (0=suelo, 1=enemigo normal, 2=enemigo flecha dorada de trance)
        for (double[] ev : arquera.consumirEventosImpactoFlecha()) {
            int tipo = (int) Math.round(ev[3]);
            Color col = (tipo == 2) ? new Color(255, 232, 75, 245)
                      : (tipo == 1) ? new Color(255, 225, 110, 235)
                      : new Color(210, 185, 140, 190);
            int cant = (tipo == 2) ? 11 : (tipo == 1 ? 8 : 4);
            for (int i = 0; i < cant; i++) {
                motor.agregarParticula(new Motor3D.Particula(
                    ev[0], ev[1], ev[2],
                    (random.nextDouble() - 0.5) * 2.8,
                    0.6 + random.nextDouble() * 1.6,
                    (random.nextDouble() - 0.5) * 2.8,
                    0.35, 0.09, col, true
                ));
            }
        }

        // Eventos de inicio de zona de lluvia de flechas
        for (double[] ev : arquera.consumirEventosZonaLluvia()) {
            motor.setSacudidaCamara(0.45);
            motor.agregarOnda(new Motor3D.OndaChoque(ev[0], ev[1], ev[2], 0.60, new Color(90, 240, 145)));
        }

        // Eventos de impactos de lluvia de flechas
        for (double[] ev : arquera.consumirEventosImpactoLluvia()) {
            int tipo = (int) Math.round(ev[3]); // 0=suelo, 1=impacto directo +15, 2=daño área 32
            if (tipo == 1) {
                motor.setSacudidaCamara(0.35);
                for (int i = 0; i < 12; i++) {
                    motor.agregarParticula(new Motor3D.Particula(
                        ev[0], ev[1], ev[2],
                        (random.nextDouble() - 0.5) * 3.8,
                        1.0 + random.nextDouble() * 2.2,
                        (random.nextDouble() - 0.5) * 3.8,
                        0.45, 0.12, new Color(255, 235, 90, 245), true
                    ));
                }
            } else if (tipo == 2) {
                for (int i = 0; i < 8; i++) {
                    motor.agregarParticula(new Motor3D.Particula(
                        ev[0], ev[1], ev[2],
                        (random.nextDouble() - 0.5) * 2.6,
                        0.8 + random.nextDouble() * 1.8,
                        (random.nextDouble() - 0.5) * 2.6,
                        0.40, 0.11, new Color(95, 240, 150, 230), true
                    ));
                }
            } else {
                for (int i = 0; i < 3; i++) {
                    motor.agregarParticula(new Motor3D.Particula(
                        ev[0], ev[1], ev[2],
                        (random.nextDouble() - 0.5) * 1.6,
                        0.5 + random.nextDouble() * 1.1,
                        (random.nextDouble() - 0.5) * 1.6,
                        0.32, 0.09, new Color(215, 190, 138, 185), true
                    ));
                }
            }
        }

        // Eventos de impacto del boomerang
        for (double[] ev : arquera.consumirEventosImpactoBoomerang()) {
            motor.setSacudidaCamara(0.35);
            motor.agregarOnda(new Motor3D.OndaChoque(ev[0], ev[2], 1.8, 0.30, new Color(255, 215, 75)));
            for (int i = 0; i < 12; i++) {
                double ang = random.nextDouble() * Math.PI * 2.0;
                double vel = 1.6 + random.nextDouble() * 2.8;
                motor.agregarParticula(new Motor3D.Particula(
                    ev[0], ev[1], ev[2],
                    Math.cos(ang) * vel, 0.8 + random.nextDouble() * 1.5, Math.sin(ang) * vel,
                    0.42, 0.11, new Color(255, 225, 85, 240), true
                ));
            }
        }

        // Chispa al bloquear ataque con el arco
        if (arquera.consumirEventoBloqueoArco()) {
            motor.setSacudidaCamara(0.28);
            double bx = arquera.x + Math.sin(arquera.rotacionY) * 0.55;
            double bz = arquera.z + Math.cos(arquera.rotacionY) * 0.55;
            for (int i = 0; i < 10; i++) {
                motor.agregarParticula(new Motor3D.Particula(
                    bx, 1.25, bz,
                    (random.nextDouble() - 0.5) * 3.2,
                    0.6 + random.nextDouble() * 1.8,
                    (random.nextDouble() - 0.5) * 3.2,
                    0.35, 0.09, new Color(240, 245, 255, 235), true
                ));
            }
        }

        // Destello al atrapar el boomerang
        if (arquera.consumirEventoAtraparBoomerang()) {
            motor.agregarOnda(new Motor3D.OndaChoque(arquera.x, arquera.z, 1.7, 0.32, new Color(110, 245, 175)));
            for (int i = 0; i < 10; i++) {
                double ang = (2 * Math.PI / 10) * i;
                motor.agregarParticula(new Motor3D.Particula(
                    arquera.x + Math.cos(ang) * 0.35, 1.32, arquera.z + Math.sin(ang) * 0.35,
                    Math.cos(ang) * 1.2, 0.9 + random.nextDouble() * 0.8, Math.sin(ang) * 1.2,
                    0.38, 0.10, new Color(255, 225, 95, 235), false
                ));
            }
        }
    }

    /**
     * Aplica la misma secuencia de rotación (pitchX -> rollZ -> extraYaw) que Motor3D
     * para calcular con precisión la posición de cada articulación hija.
     */
    private double[] rotarPuntoLocal(double px, double py, double pz,
                                     double pitchX, double rollZ, double extraYaw) {
        double cosX = Math.cos(pitchX), sinX = Math.sin(pitchX);
        double cosZ = Math.cos(rollZ), sinZ = Math.sin(rollZ);
        double cosLY = Math.cos(extraYaw), sinLY = Math.sin(extraYaw);

        double y1 = py * cosX - pz * sinX;
        double z1 = py * sinX + pz * cosX;
        double x1 = px;

        double x2 = x1 * cosZ - y1 * sinZ;
        double y2 = x1 * sinZ + y1 * cosZ;
        double z2 = z1;

        double x3 = x2 * cosLY + z2 * sinLY;
        double z3 = -x2 * sinLY + z2 * cosLY;
        double y3 = y2;

        return new double[]{x3, y3, z3};
    }

    /**
     * Construye una caja articulada con control sobre el borde de sus polígonos.
     * Permite evitar contornos oscuros duros en rasgos faciales, mechones de pelo y filigranas finas.
     */
    private void construirCajaSuave(List<Motor3D.Poligono3D> lista,
                                    double kx, double ky, double kz, double rotY,
                                    double pivX, double pivY, double pivZ,
                                    double pitchX, double rollZ, double extraYaw,
                                    double offX, double offY, double offZ,
                                    double ancho, double alto, double profundo,
                                    Color color, boolean conBordeSuave) {
        double hw = ancho / 2.0, hh = alto / 2.0, hd = profundo / 2.0;
        double[][] local = {
            {-hw, -hh, -hd}, { hw, -hh, -hd}, { hw,  hh, -hd}, {-hw,  hh, -hd},
            {-hw, -hh,  hd}, { hw, -hh,  hd}, { hw,  hh,  hd}, {-hw,  hh,  hd}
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
                    Math.min(255, color.getRed() + 10),
                    Math.min(255, color.getGreen() + 8),
                    Math.min(255, color.getBlue() + 6),
                    color.getAlpha()
                );
            } else if (i == 1 || i == 2) {
                tono = color.darker();
            } else if (i == 5) {
                tono = color.darker().darker();
            } else {
                tono = color;
            }
            Color borde = conBordeSuave ? new Color(
                Math.max(0, tono.getRed() - 22),
                Math.max(0, tono.getGreen() - 22),
                Math.max(0, tono.getBlue() - 22),
                tono.getAlpha()
            ) : null;

            motor.agregarPoligono(lista, new double[][]{
                mundo[c[0]], mundo[c[1]], mundo[c[2]], mundo[c[3]]
            }, tono, borde);
        }
    }

    /**
     * Dibuja el aura de viento esmeralda giratoria bajo los pies durante el Trance del Viento.
     */
    private void construirAuraTrance3D(List<Motor3D.Poligono3D> lista, double x, double z, boolean esPatata) {
        double t = motor.getTiempoGlobal();
        double pulso = Math.sin(t * 7.5) * 0.12;

        // Base luminosa esmeralda bajo los pies
        motor.construirDiscoSuelo(lista, x, z, 1.18 + pulso, 14, new Color(35, 225, 135, 68));
        motor.construirDiscoSuelo(lista, x, z, 0.78 - pulso * 0.5, 12, new Color(115, 255, 190, 95));

        if (esPatata) return;

        // 3 arcos de viento esmeralda girando rápidamente alrededor de los pies
        double giro = t * 5.8;
        int segmentosPorArco = 4;
        for (int a = 0; a < 3; a++) {
            double angInicio = giro + a * (2.0 * Math.PI / 3.0);
            double angLargo = 1.25;
            double yBaseArco = 0.09 + 0.06 * Math.sin(t * 6.0 + a * 2.1);

            for (int s = 0; s < segmentosPorArco; s++) {
                double f1 = (double) s / segmentosPorArco;
                double f2 = (double) (s + 1) / segmentosPorArco;
                double a1 = angInicio + angLargo * f1;
                double a2 = angInicio + angLargo * f2;

                double rIn = 0.84 + f1 * 0.18;
                double rOut = 1.12 + f1 * 0.22;
                double y1 = yBaseArco + f1 * 0.24;
                double y2 = yBaseArco + f2 * 0.24;
                int alpha = Math.max(30, Math.min(200, (int) (185 * (1.0 - f1 * 0.65))));
                Color colViento = (s == 0)
                        ? new Color(175, 255, 215, alpha)
                        : new Color(45, 235, 150, alpha);

                motor.agregarPoligono(lista, new double[][]{
                    {x + Math.cos(a1) * rIn, y1, z + Math.sin(a1) * rIn},
                    {x + Math.cos(a1) * rOut, y1 + 0.04, z + Math.sin(a1) * rOut},
                    {x + Math.cos(a2) * rOut, y2 + 0.04, z + Math.sin(a2) * rOut},
                    {x + Math.cos(a2) * rIn, y2, z + Math.sin(a2) * rIn}
                }, colViento, null);
            }
        }
    }

    // --- MODELO 3D ARTICULADO DE LA ARQUERA ELFA Y SUS PROYECTILES ---

    @Override
    public void construirModelo3D(List<Motor3D.Poligono3D> lista) {
        boolean esPatata = (motor.getCalidadGrafica() == Motor3D.CalidadGrafica.PATATA);
        double x = arquera.x;
        double y = arquera.y;
        double z = arquera.z;
        double rot = arquera.rotacionY;

        double vel = arquera.getVelocidadVisual();
        double ciclo = arquera.getCicloCaminata();
        double idle = arquera.getTiempoIdle();
        double quieto = 1.0 - vel;

        boolean bloqueando = arquera.isBloqueando();
        boolean atrapando = arquera.estaAtrapandoBoomerang();
        boolean enTrance = arquera.isTranceVientoActivo();
        Arquera.TipoAnimacion anim = arquera.getAnimacionActual();
        double progAnim = arquera.getProgresoAnimacion();

        double tensar = arquera.isBotonAtaquePresionado()
                ? Math.max(0.35, arquera.getProgresoCarga())
                : 0.0;
        double retroceso = impulsoDisparo;
        double pulsoBloqueo = bloqueando ? 1.0 : 0.0;

        // Paleta refinada: piel cálida, cabello castaño con reflejos, bronce dorado y verde esmeralda
        Color piel = new Color(240, 200, 172);
        Color pielSombra = new Color(218, 173, 144);
        Color pielRubor = new Color(232, 174, 156);

        Color cabello = new Color(122, 66, 38);
        Color cabelloBrillo = new Color(146, 84, 48);
        Color cabelloOscuro = new Color(86, 44, 24);

        Color ojoBlanco = new Color(246, 246, 244);
        Color ojoIris = enTrance ? new Color(65, 245, 165) : new Color(68, 42, 26);
        Color ojoBrillo = new Color(255, 255, 255);
        Color labios = new Color(212, 136, 126);

        Color bronceDorado = new Color(178, 134, 54);
        Color oroBrillo = enTrance ? new Color(255, 224, 98) : new Color(228, 186, 92);
        Color bronceSombra = new Color(130, 92, 34);

        Color verdeEsmeralda = enTrance ? new Color(36, 132, 82) : new Color(28, 86, 54);
        Color verdeBrillo = enTrance ? new Color(75, 215, 135) : new Color(40, 108, 70);
        Color verdeSombra = new Color(19, 60, 38);

        Color cuero = new Color(94, 55, 32);
        Color cueroOscuro = new Color(64, 36, 20);

        Color maderaOscura = new Color(76, 42, 24);
        Color maderaVeta = new Color(102, 58, 34);
        Color cuerdaPlata = enTrance ? new Color(255, 238, 145) : new Color(234, 234, 230);
        Color plumaBlanca = new Color(242, 242, 238);
        Color aceroPunta = new Color(195, 204, 214);

        // Aura de viento esmeralda bajo los pies cuando el Trance del Viento está activo
        if (enTrance) {
            construirAuraTrance3D(lista, x, z, esPatata);
        }

        // Sombra compacta en el suelo
        motor.construirDiscoSuelo(lista, x, z, 0.56, 10, new Color(0, 0, 0, 80));

        // =========================================================================
        // CINEMÁTICA ORGÁNICA: CONTRAPOSTO, RESPIRACIÓN, BLOQUEO Y COMBATE
        // =========================================================================
        double bobCaminar = Math.abs(Math.sin(ciclo)) * 0.065 * vel;
        double respiracion = Math.sin(idle * 2.4) * 0.016 * quieto;
        double agachadoCombate = tensar * 0.032 + retroceso * 0.015 + pulsoBloqueo * 0.075
                               + (atrapando ? 0.05 : 0.0);
        double yBase = y + bobCaminar + respiracion - agachadoCombate;

        double swayX = Math.sin(idle * 1.15) * 0.018 * quieto * (1.0 - tensar) * (1.0 - pulsoBloqueo)
                     + Math.cos(ciclo) * 0.022 * vel;
        double rollCadera = -swayX * 1.35;
        double yawCadera = Math.sin(ciclo) * 0.11 * vel - tensar * 0.24 + pulsoBloqueo * 0.18;

        double pitchTorso = vel * 0.13 + Math.sin(idle * 2.4) * 0.018 * quieto
                          + tensar * 0.05 + pulsoBloqueo * 0.11;
        double rollTorso = swayX * 1.15 + velocidadGiroSuave * 0.045;
        double yawTorso = -Math.sin(ciclo) * 0.15 * vel
                        + Math.sin(idle * 0.78) * 0.045 * quieto * (1.0 - tensar) * (1.0 - pulsoBloqueo)
                        - tensar * 0.54 + retroceso * 0.14;

        if (anim == Arquera.TipoAnimacion.LANZAR_BOOMERANG) {
            yawTorso += Math.sin(progAnim * Math.PI) * 0.45;
        } else if (atrapando) {
            yawTorso += -0.22;
        }

        // =========================================================================
        // 1. PIERNAS ARTICULADAS EN 2 TRAMOS (MUSLO -> RODILLA -> GREBA Y BOTA)
        // =========================================================================
        double lenMuslo = 0.34;
        for (int lado : new int[]{-1, 1}) {
            double fasePierna = (lado == -1) ? ciclo : (ciclo + Math.PI);
            double senoPaso = Math.sin(fasePierna);
            double cosPaso = Math.cos(fasePierna);

            double hipX = swayX + lado * 0.132 * Math.cos(yawCadera);
            double hipY = 0.74 + lado * 0.132 * Math.sin(rollCadera);
            double hipZ = -lado * 0.132 * Math.sin(yawCadera) + (lado == 1 ? -tensar * 0.05 : tensar * 0.04);

            double posturaIdlePierna = (lado == -1) ? -0.035 : 0.045;
            double pitchMuslo = -senoPaso * 0.74 * vel
                              - Math.max(0.0, cosPaso) * 0.26 * vel
                              + posturaIdlePierna * quieto
                              - tensar * 0.12 - pulsoBloqueo * 0.22;

            double flexionRodilla = Math.max(0.0, cosPaso) * 0.94 * vel
                                  + Math.max(0.0, -senoPaso) * 0.20 * vel
                                  + 0.04 * quieto
                                  + tensar * 0.24 + pulsoBloqueo * 0.44;
            double pitchRodilla = pitchMuslo + flexionRodilla;
            double rollPierna = rollCadera * 0.45;

            motor.construirParteArticulada(lista, x, yBase, z, rot, hipX, hipY, hipZ,
                pitchMuslo, rollPierna, yawCadera, 0, -lenMuslo * 0.5, 0, 0.15, lenMuslo + 0.03, 0.16, piel);

            double[] kRel = rotarPuntoLocal(0, -lenMuslo, 0, pitchMuslo, rollPierna, yawCadera);
            double kneeX = hipX + kRel[0];
            double kneeY = hipY + kRel[1];
            double kneeZ = hipZ + kRel[2];

            motor.construirParteArticulada(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                pitchRodilla, rollPierna, yawCadera, 0, -0.03, 0.0, 0.172, 0.15, 0.182, cueroOscuro);
            motor.construirParteArticulada(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                pitchRodilla, rollPierna, yawCadera, 0, -0.19, 0.01, 0.168, 0.23, 0.178, bronceDorado);
            motor.construirParteArticulada(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                pitchRodilla, rollPierna, yawCadera, 0, -0.32, 0.045, 0.162, 0.11, 0.24, cueroOscuro);

            if (!esPatata) {
                construirCajaSuave(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                    pitchRodilla, rollPierna, yawCadera, 0, 0.055, 0.082, 0.095, 0.075, 0.032, cueroOscuro, true);
                construirCajaSuave(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                    pitchRodilla, rollPierna, yawCadera, 0, -0.06, 0.0, 0.188, 0.038, 0.198, cuero, true);
                construirCajaSuave(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                    pitchRodilla, rollPierna, yawCadera, 0, -0.06, 0.102, 0.048, 0.044, 0.024, oroBrillo, false);
                construirCajaSuave(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                    pitchRodilla, rollPierna, yawCadera, 0, -0.085, 0.094, 0.115, 0.045, 0.024, oroBrillo, false);
                construirCajaSuave(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                    pitchRodilla, rollPierna, yawCadera, 0, -0.19, 0.096, 0.042, 0.20, 0.024, oroBrillo, false);
                construirCajaSuave(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                    pitchRodilla, rollPierna, yawCadera, -lado * 0.018, -0.18, 0.092, 0.026, 0.15, 0.022, bronceSombra, false);
                construirCajaSuave(lista, x, yBase, z, rot, kneeX, kneeY, kneeZ,
                    pitchRodilla, rollPierna, yawCadera, 0, -0.365, 0.05, 0.168, 0.032, 0.25, cuero, true);
            }
        }

        // =========================================================================
        // 2. CINTURA Y FALDA VERDE ESMERALDA CON ONDEO ENCADENADO
        // =========================================================================
        motor.construirParteArticulada(lista, x, yBase, z, rot, swayX, 0.84, 0,
            pitchTorso * 0.35, rollCadera, yawCadera, 0, 0, 0, 0.46, 0.13, 0.27, verdeEsmeralda);

        double empujeFaldaFront = Math.max(0.0, Math.abs(Math.sin(ciclo))) * 0.12 * vel;
        motor.construirParteArticulada(lista, x, yBase, z, rot, swayX, 0.78, 0.135,
            pitchTorso * 0.25 - empujeFaldaFront, rollCadera, yawCadera, 0, -0.11, 0, 0.21, 0.22, 0.032, verdeEsmeralda);
        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, swayX, 0.78, 0.145,
                pitchTorso * 0.25 - empujeFaldaFront, rollCadera, yawCadera, 0, -0.11, 0.012, 0.14, 0.18, 0.016, verdeBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, swayX, 0.78, 0.135,
                pitchTorso * 0.25 - empujeFaldaFront, rollCadera, yawCadera, 0, -0.25, 0, 0.10, 0.11, 0.028, verdeSombra, false);
        }

        motor.construirParteArticulada(lista, x, yBase, z, rot, swayX, 0.78, -0.135,
            pitchTorso * 0.3 + 0.08, rollCadera, yawCadera, 0, -0.13, 0, 0.31, 0.26, 0.032, verdeEsmeralda);

        double rollColas = -swayX * 2.2 - velocidadGiroSuave * 0.14;
        double angCola1 = 0.12 + vel * 0.44 + Math.sin(idle * 1.4) * 0.030 * quieto + Math.sin(ciclo * 2.0) * 0.07 * vel;
        double lenCola1 = 0.42;
        motor.construirParteArticulada(lista, x, yBase, z, rot, swayX - 0.12, 0.78, -0.13,
            angCola1, -0.15 + rollColas, yawCadera, 0, -lenCola1 * 0.5, 0, 0.145, lenCola1, 0.026, verdeEsmeralda);

        double[] c1Rel = rotarPuntoLocal(0, -lenCola1, 0, angCola1, -0.15 + rollColas, yawCadera);
        double c1PivX = swayX - 0.12 + c1Rel[0];
        double c1PivY = 0.78 + c1Rel[1];
        double c1PivZ = -0.13 + c1Rel[2];
        double angCola1Inf = angCola1 * 1.18 + Math.sin(ciclo * 2.0 - 0.65) * 0.07 * vel;
        motor.construirParteArticulada(lista, x, yBase, z, rot, c1PivX, c1PivY, c1PivZ,
            angCola1Inf, -0.18 + rollColas * 1.25, yawCadera, 0, -0.16, 0, 0.085, 0.32, 0.022, verdeSombra);

        if (!esPatata) {
            double angCola2 = 0.10 + vel * 0.38 + Math.sin(idle * 1.4 + 0.5) * 0.025 * quieto + Math.sin(ciclo * 2.0 - 0.3) * 0.06 * vel;
            double lenCola2 = 0.36;
            construirCajaSuave(lista, x, yBase, z, rot, swayX - 0.02, 0.77, -0.14,
                angCola2, -0.11 + rollColas, yawCadera, 0, -lenCola2 * 0.5, 0, 0.115, lenCola2, 0.024, verdeSombra, true);

            double[] c2Rel = rotarPuntoLocal(0, -lenCola2, 0, angCola2, -0.11 + rollColas, yawCadera);
            double c2PivX = swayX - 0.02 + c2Rel[0];
            double c2PivY = 0.77 + c2Rel[1];
            double c2PivZ = -0.14 + c2Rel[2];
            double angCola2Inf = angCola2 * 1.16 + Math.sin(ciclo * 2.0 - 0.85) * 0.06 * vel;
            construirCajaSuave(lista, x, yBase, z, rot, c2PivX, c2PivY, c2PivZ,
                angCola2Inf, -0.14 + rollColas * 1.25, yawCadera, 0, -0.13, 0, 0.068, 0.26, 0.020, verdeEsmeralda, true);
        }

        // =========================================================================
        // 3. TORSO: CORSÉ DE BRONCE DORADO Y CARCAJ
        // =========================================================================
        double torsoPivX = swayX;
        double torsoPivY = 1.11;
        double torsoPivZ = 0.0;

        motor.construirParteArticulada(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
            pitchTorso, rollTorso, yawTorso, 0, 0, 0, 0.44, 0.43, 0.25, bronceDorado);

        double expansionPecho = Math.sin(idle * 2.4) * 0.008 * quieto;
        motor.construirParteArticulada(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
            pitchTorso, rollTorso, yawTorso, 0, 0.26, 0, 0.45 + expansionPecho, 0.20, 0.23 + expansionPecho, piel);
        motor.construirParteArticulada(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
            pitchTorso * 0.75, rollTorso * 0.8, yawTorso, 0, 0.39, 0.01, 0.145, 0.14, 0.155, pielSombra);

        motor.construirParteArticulada(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
            pitchTorso, rollTorso, yawTorso, -0.10, 0.12, 0.115, 0.175, 0.14, 0.055, bronceDorado);
        motor.construirParteArticulada(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
            pitchTorso, rollTorso, yawTorso, 0.10, 0.12, 0.115, 0.175, 0.14, 0.055, bronceDorado);
        motor.construirParteArticulada(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
            pitchTorso, rollTorso, yawTorso, 0, -0.24, 0.12, 0.20, 0.11, 0.036, bronceDorado);

        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso, yawTorso, 0, -0.305, 0.122, 0.095, 0.075, 0.034, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso, yawTorso, -0.10, 0.182, 0.132, 0.175, 0.026, 0.035, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso, yawTorso, 0.10, 0.182, 0.132, 0.175, 0.026, 0.035, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso, yawTorso, 0, -0.02, 0.132, 0.038, 0.36, 0.024, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso - 0.16, yawTorso, -0.105, -0.03, 0.130, 0.028, 0.29, 0.022, bronceSombra, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso + 0.16, yawTorso, 0.105, -0.03, 0.130, 0.028, 0.29, 0.022, bronceSombra, false);

            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso, yawTorso, 0, 0.19, -0.128, 0.38, 0.028, 0.024, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso, yawTorso, 0, -0.01, -0.130, 0.036, 0.35, 0.022, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso + 0.15, yawTorso, -0.11, -0.02, -0.128, 0.028, 0.28, 0.020, bronceSombra, false);
            construirCajaSuave(lista, x, yBase, z, rot, torsoPivX, torsoPivY, torsoPivZ,
                pitchTorso, rollTorso - 0.15, yawTorso, 0.11, -0.02, -0.128, 0.028, 0.28, 0.020, bronceSombra, false);
        }

        double[] corrFrontPos = rotarPuntoLocal(0, 0.05, 0.148, pitchTorso, rollTorso, yawTorso);
        motor.construirParteArticulada(lista, x, yBase, z, rot,
            torsoPivX + corrFrontPos[0], torsoPivY + corrFrontPos[1], torsoPivZ + corrFrontPos[2],
            pitchTorso, rollTorso - 0.58, yawTorso, 0, 0, 0, 0.060, 0.66, 0.026, cueroOscuro);

        if (!esPatata) {
            double[] corrBackPos = rotarPuntoLocal(0, 0.05, -0.148, pitchTorso, rollTorso, yawTorso);
            motor.construirParteArticulada(lista, x, yBase, z, rot,
                torsoPivX + corrBackPos[0], torsoPivY + corrBackPos[1], torsoPivZ + corrBackPos[2],
                pitchTorso, rollTorso + 0.58, yawTorso, 0, 0, 0, 0.060, 0.66, 0.026, cueroOscuro);

            double[] hebF = rotarPuntoLocal(-0.11, 0.20, 0.158, pitchTorso, rollTorso, yawTorso);
            construirCajaSuave(lista, x, yBase, z, rot,
                torsoPivX + hebF[0], torsoPivY + hebF[1], torsoPivZ + hebF[2],
                pitchTorso, rollTorso - 0.58, yawTorso, 0, 0, 0, 0.075, 0.055, 0.030, oroBrillo, false);

            double[] hebB = rotarPuntoLocal(0.11, -0.08, -0.158, pitchTorso, rollTorso, yawTorso);
            construirCajaSuave(lista, x, yBase, z, rot,
                torsoPivX + hebB[0], torsoPivY + hebB[1], torsoPivZ + hebB[2],
                pitchTorso, rollTorso + 0.58, yawTorso, 0, 0, 0, 0.075, 0.055, 0.030, oroBrillo, false);
        }

        double reboteCarcaj = Math.sin(ciclo * 2.0) * 0.012 * vel;
        double[] carcajPos = rotarPuntoLocal(0.04, -0.15 + reboteCarcaj, -0.205, pitchTorso, rollTorso, yawTorso);
        double carcajX = torsoPivX + carcajPos[0];
        double carcajY = torsoPivY + carcajPos[1];
        double carcajZ = torsoPivZ + carcajPos[2];
        double tiltCarcaj = rollTorso - 0.78 + Math.sin(ciclo * 2.0) * 0.025 * vel;

        motor.construirParteArticulada(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
            pitchTorso, tiltCarcaj, yawTorso, 0, 0, 0, 0.135, 0.56, 0.135, cueroOscuro);
        motor.construirParteArticulada(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
            pitchTorso, tiltCarcaj, yawTorso, 0, 0.24, 0, 0.16, 0.085, 0.16, bronceDorado);
        motor.construirParteArticulada(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
            pitchTorso, tiltCarcaj, yawTorso, 0, -0.27, 0, 0.15, 0.065, 0.15, bronceDorado);

        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
                pitchTorso, tiltCarcaj, yawTorso, 0, 0.275, 0, 0.168, 0.026, 0.168, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
                pitchTorso, tiltCarcaj, yawTorso, 0, 0.04, 0, 0.144, 0.04, 0.144, cuero, true);

            double[][] offsetsFlechas = {{-0.03, 0.02, 0.39}, {0.03, -0.02, 0.41}, {0.0, 0.03, 0.40}, {-0.02, -0.03, 0.38}};
            for (double[] f : offsetsFlechas) {
                construirCajaSuave(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
                    pitchTorso, tiltCarcaj, yawTorso, f[0], f[2], f[1], 0.022, 0.22, 0.022, maderaVeta, false);
                construirCajaSuave(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
                    pitchTorso, tiltCarcaj, yawTorso, f[0], f[2] + 0.09, f[1], 0.052, 0.075, 0.016, plumaBlanca, false);
                construirCajaSuave(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
                    pitchTorso, tiltCarcaj, yawTorso, f[0], f[2] + 0.09, f[1], 0.016, 0.075, 0.052, plumaBlanca, false);
                construirCajaSuave(lista, x, yBase, z, rot, carcajX, carcajY, carcajZ,
                    pitchTorso, tiltCarcaj, yawTorso, f[0], f[2] + 0.135, f[1], 0.024, 0.025, 0.024, enTrance ? oroBrillo : aceroPunta, false);
            }
        }

        // =========================================================================
        // 4. CABEZA EXPRESIVA CON PARPADEO, OREJAS DE ELFA Y MELENA
        // =========================================================================
        double[] cabBaseRel = rotarPuntoLocal(0, 0.60, 0.02, pitchTorso, rollTorso, yawTorso);
        double cabPivX = torsoPivX + cabBaseRel[0];
        double cabPivY = torsoPivY + cabBaseRel[1];
        double cabPivZ = torsoPivZ + cabBaseRel[2];

        double miradaIdle = (Math.sin(idle * 0.85) * 0.085 + Math.sin(idle * 0.41 + 1.1) * 0.045) * quieto * (1.0 - tensar) * (1.0 - pulsoBloqueo);
        double giroCabeza = yawTorso * 0.35 + miradaIdle + velocidadGiroSuave * 0.14 + tensar * 0.42;
        double pitchCabeza = Math.sin(idle * 2.4 - 0.5) * 0.025 * quieto * (1.0 - tensar) - tensar * 0.03;
        double rollCabeza = Math.sin(idle * 0.65) * 0.035 * quieto * (1.0 - tensar) + tensar * 0.04;

        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, 0, 0.01, 0, 0.32, 0.33, 0.31, piel);
        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza - 0.22, giroCabeza, -0.202, 0.015, -0.005, 0.105, 0.044, 0.032, piel);
        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza + 0.22, giroCabeza, 0.202, 0.015, -0.005, 0.105, 0.044, 0.032, piel);

        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, 0, 0.168, -0.015, 0.356, 0.084, 0.356, cabello);
        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, 0, 0.002, -0.122, 0.352, 0.340, 0.122, cabello);
        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, 0, -0.135, -0.132, 0.310, 0.120, 0.095, cabelloOscuro);

        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, -0.156, -0.035, 0.065, 0.064, 0.40, 0.145, cabello);
        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, 0.156, -0.035, 0.065, 0.064, 0.40, 0.145, cabello);
        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, -0.164, -0.025, -0.082, 0.068, 0.42, 0.165, cabelloOscuro);
        motor.construirParteArticulada(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
            pitchCabeza, rollCabeza, giroCabeza, 0.164, -0.025, -0.082, 0.068, 0.42, 0.165, cabelloOscuro);

        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, 0, 0.045, -0.172, 0.275, 0.240, 0.042, cabelloBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, -0.115, 0.015, -0.165, 0.085, 0.280, 0.038, cabelloOscuro, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, 0.115, 0.015, -0.165, 0.085, 0.280, 0.038, cabelloOscuro, false);

            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza - 0.22, giroCabeza, -0.197, 0.015, 0.007, 0.075, 0.022, 0.014, pielSombra, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza + 0.22, giroCabeza, 0.197, 0.015, 0.007, 0.075, 0.022, 0.014, pielSombra, false);

            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza + 0.24, giroCabeza, -0.088, 0.132, 0.142, 0.145, 0.052, 0.060, cabelloOscuro, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza - 0.24, giroCabeza, 0.088, 0.132, 0.142, 0.145, 0.052, 0.060, cabelloOscuro, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, 0, 0.192, -0.015, 0.030, 0.055, 0.35, cabelloOscuro, false);

            double cejaApuntar = Math.max(tensar, pulsoBloqueo) * 0.004;
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza - 0.08 - tensar * 0.06, giroCabeza, -0.068, 0.052 - cejaApuntar, 0.161, 0.062, 0.013, 0.012, cabelloOscuro, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza + 0.08 + tensar * 0.06, giroCabeza, 0.068, 0.052 - cejaApuntar, 0.161, 0.062, 0.013, 0.012, cabelloOscuro, false);

            double cicloParpadeo = idle % 3.6;
            boolean parpadeando = (cicloParpadeo > 3.46);
            if (parpadeando) {
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, -0.068, 0.020, 0.161, 0.056, 0.009, 0.012, cabelloOscuro, false);
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, 0.068, 0.020, 0.161, 0.056, 0.009, 0.012, cabelloOscuro, false);
            } else {
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, -0.068, 0.022, 0.159, 0.056, 0.026, 0.012, ojoBlanco, false);
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, 0.068, 0.022, 0.159, 0.056, 0.026, 0.012, ojoBlanco, false);
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, -0.064, 0.021, 0.163, 0.028, 0.024, 0.012, ojoIris, false);
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, 0.064, 0.021, 0.163, 0.028, 0.024, 0.012, ojoIris, false);
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, -0.058, 0.026, 0.166, 0.009, 0.009, 0.010, ojoBrillo, false);
                construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                    pitchCabeza, rollCabeza, giroCabeza, 0.058, 0.026, 0.166, 0.009, 0.009, 0.010, ojoBrillo, false);
            }

            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, 0, -0.016, 0.164, 0.022, 0.050, 0.020, pielSombra, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, -0.088, -0.024, 0.157, 0.044, 0.024, 0.010, pielRubor, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, 0.088, -0.024, 0.157, 0.044, 0.024, 0.010, pielRubor, false);
            construirCajaSuave(lista, x, yBase, z, rot, cabPivX, cabPivY, cabPivZ,
                pitchCabeza, rollCabeza, giroCabeza, 0, -0.076, 0.160, 0.058, 0.017, 0.014, labios, false);
        }

        // Melena larga anclada dentro del casquete trasero
        double[] peloBaseRel = rotarPuntoLocal(0, 0.01, -0.145, pitchCabeza, rollCabeza, giroCabeza);
        double peloPivX = cabPivX + peloBaseRel[0];
        double peloPivY = cabPivY + peloBaseRel[1];
        double peloPivZ = cabPivZ + peloBaseRel[2];

        double angPeloSup = 0.07 + vel * 0.34 + (enTrance ? 0.10 : 0.0)
                          + Math.sin(idle * (enTrance ? 4.2 : 1.5)) * (enTrance ? 0.04 : 0.018) * quieto
                          + Math.sin(ciclo * 2.0) * 0.045 * vel;
        double rollPelo = rollCabeza * 0.6 - swayX * 1.8 - velocidadGiroSuave * 0.12;
        double lenPeloSup = 0.45;

        motor.construirParteArticulada(lista, x, yBase, z, rot, peloPivX, peloPivY, peloPivZ,
            angPeloSup, rollPelo, giroCabeza, 0, -lenPeloSup * 0.5, -0.02, 0.42, lenPeloSup, 0.090, cabello);
        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, peloPivX, peloPivY, peloPivZ,
                angPeloSup, rollPelo, giroCabeza, -0.115, -lenPeloSup * 0.48, -0.054, 0.095, lenPeloSup * 0.88, 0.028, cabelloBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, peloPivX, peloPivY, peloPivZ,
                angPeloSup, rollPelo, giroCabeza, 0.115, -lenPeloSup * 0.48, -0.054, 0.095, lenPeloSup * 0.88, 0.028, cabelloBrillo, false);
        }

        double[] p2Rel = rotarPuntoLocal(0, -lenPeloSup, -0.02, angPeloSup, rollPelo, giroCabeza);
        double p2X = peloPivX + p2Rel[0];
        double p2Y = peloPivY + p2Rel[1];
        double p2Z = peloPivZ + p2Rel[2];
        double angPeloInf = angPeloSup * 1.18 + Math.sin(ciclo * 2.0 - 0.65) * 0.048 * vel;
        double rollPeloInf = rollPelo * 1.25;

        motor.construirParteArticulada(lista, x, yBase, z, rot, p2X, p2Y, p2Z,
            angPeloInf, rollPeloInf, giroCabeza, 0, -0.12, 0, 0.23, 0.24, 0.062, cabelloOscuro);
        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, p2X, p2Y, p2Z,
                angPeloInf * 0.96, rollPeloInf - 0.06, giroCabeza, -0.135, -0.09, 0.004, 0.125, 0.19, 0.055, cabello, true);
            construirCajaSuave(lista, x, yBase, z, rot, p2X, p2Y, p2Z,
                angPeloInf * 0.96, rollPeloInf + 0.06, giroCabeza, 0.135, -0.09, 0.004, 0.125, 0.19, 0.055, cabello, true);
            construirCajaSuave(lista, x, yBase, z, rot, p2X, p2Y, p2Z,
                angPeloInf * 1.05, rollPeloInf, giroCabeza, 0, -0.22, -0.005, 0.105, 0.12, 0.045, cabelloBrillo, false);
        }

        // =========================================================================
        // 5. BRAZOS CON CODO, ARCO (GUARDIA / TENSADO / BLOQUEO) Y BOOMERANG EN MANO
        // =========================================================================
        double lenBrazoSup = 0.23;

        // --- BRAZO IZQUIERDO ---
        double[] shIzqRel = rotarPuntoLocal(-0.29, 0.25, 0, pitchTorso, rollTorso, yawTorso);
        double shIzqX = torsoPivX + shIzqRel[0];
        double shIzqY = torsoPivY + shIzqRel[1];
        double shIzqZ = torsoPivZ + shIzqRel[2];

        double balanceoIzq = Math.sin(ciclo + Math.PI) * 0.34 * vel * (1.0 - tensar) * (1.0 - pulsoBloqueo);
        double respBrazoIzq = Math.sin(idle * 2.4 + 0.4) * 0.035 * quieto * (1.0 - tensar);

        double pitchBrazoIzq;
        double rollBrazoIzq;
        double yawBrazoIzq;
        double flexionCodoIzq;

        if (bloqueando) {
            pitchBrazoIzq = -1.05;
            rollBrazoIzq = -0.35;
            yawBrazoIzq = yawTorso + 0.48;
            flexionCodoIzq = 0.52;
        } else {
            double elevLluvia = (anim == Arquera.TipoAnimacion.LLUVIA) ? -Math.sin(progAnim * Math.PI) * 0.48 : 0.0;
            pitchBrazoIzq = (-0.28 + balanceoIzq + respBrazoIzq) * (1.0 - tensar)
                          + (-1.45 - arquera.getProgresoCarga() * 0.25 + retroceso * 0.22) * tensar
                          + elevLluvia;
            rollBrazoIzq = (0.14 + Math.sin(idle * 2.4) * 0.025 * quieto) * (1.0 - tensar)
                         + 0.04 * tensar;
            yawBrazoIzq = yawTorso + 0.12 * (1.0 - tensar) + 0.54 * tensar;
            flexionCodoIzq = (0.42 + Math.max(0.0, -Math.sin(ciclo + Math.PI)) * 0.25 * vel) * (1.0 - tensar)
                           + 0.10 * tensar;
        }
        double pitchAntebrazoIzq = pitchBrazoIzq - flexionCodoIzq;

        motor.construirParteArticulada(lista, x, yBase, z, rot, shIzqX, shIzqY, shIzqZ,
            pitchBrazoIzq, rollBrazoIzq, yawBrazoIzq, 0, -lenBrazoSup * 0.5, 0, 0.12, lenBrazoSup + 0.02, 0.12, piel);

        double[] elbIzqRel = rotarPuntoLocal(0, -lenBrazoSup, 0, pitchBrazoIzq, rollBrazoIzq, yawBrazoIzq);
        double elbIzqX = shIzqX + elbIzqRel[0];
        double elbIzqY = shIzqY + elbIzqRel[1];
        double elbIzqZ = shIzqZ + elbIzqRel[2];

        motor.construirParteArticulada(lista, x, yBase, z, rot, elbIzqX, elbIzqY, elbIzqZ,
            pitchAntebrazoIzq, rollBrazoIzq, yawBrazoIzq, 0, -0.12, 0, 0.136, 0.26, 0.136, cueroOscuro);
        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, elbIzqX, elbIzqY, elbIzqZ,
                pitchAntebrazoIzq, rollBrazoIzq, yawBrazoIzq, 0, -0.03, 0, 0.146, 0.030, 0.146, cuero, true);
            construirCajaSuave(lista, x, yBase, z, rot, elbIzqX, elbIzqY, elbIzqZ,
                pitchAntebrazoIzq, rollBrazoIzq, yawBrazoIzq, 0, -0.12, 0, 0.146, 0.030, 0.146, cuero, true);
            construirCajaSuave(lista, x, yBase, z, rot, elbIzqX, elbIzqY, elbIzqZ,
                pitchAntebrazoIzq, rollBrazoIzq, yawBrazoIzq, 0, -0.21, 0, 0.146, 0.030, 0.146, oroBrillo, false);
        }

        // Arco recurvo (cruzado en diagonal al bloquear con Q, recto al disparar)
        double rollArco = bloqueando
                ? -0.92
                : (rollBrazoIzq + 0.25 * (1.0 - tensar) + 0.12 * tensar);
        double pitchArco = bloqueando ? -0.18 : pitchAntebrazoIzq;
        double yawArco = bloqueando ? (yawTorso + 0.08) : yawBrazoIzq;
        double arcoPivX = bloqueando ? 0.0 : elbIzqX;
        double arcoPivY = bloqueando ? 1.32 : elbIzqY;
        double arcoPivZ = bloqueando ? 0.36 : elbIzqZ;
        double arcoOffY = bloqueando ? 0.0 : -0.23;
        double arcoOffZ = bloqueando ? 0.0 : 0.14;

        motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
            pitchArco, rollArco, yawArco, -0.02, arcoOffY, arcoOffZ, 0.050, 0.22, 0.060, cueroOscuro);
        motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
            pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.25, arcoOffZ - 0.03, 0.044, 0.32, 0.054, maderaOscura);
        motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
            pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.52, arcoOffZ - 0.12, 0.036, 0.26, 0.046, maderaOscura);
        motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
            pitchArco, rollArco, yawArco, -0.02, arcoOffY - 0.25, arcoOffZ - 0.03, 0.044, 0.32, 0.054, maderaOscura);
        motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
            pitchArco, rollArco, yawArco, -0.02, arcoOffY - 0.52, arcoOffZ - 0.12, 0.036, 0.26, 0.046, maderaOscura);

        double tironCuerda = (!bloqueando ? tensar : 0.0) * 0.26 - retroceso * 0.04;
        if (!bloqueando && tensar > 0.04) {
            double angCuerda = Math.atan2(tironCuerda, 0.56);
            double lenCuerda = Math.hypot(0.56, tironCuerda);
            motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco + angCuerda, rollArco, yawArco, -0.02, arcoOffY + 0.28, arcoOffZ - 0.17 - tironCuerda * 0.5, 0.015, lenCuerda, 0.015, cuerdaPlata);
            motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco - angCuerda, rollArco, yawArco, -0.02, arcoOffY - 0.28, arcoOffZ - 0.17 - tironCuerda * 0.5, 0.015, lenCuerda, 0.015, cuerdaPlata);

            // Flecha cargada (brilla verde cuando la lluvia está lista, o dorada en Trance del Viento)
            Color puntaCol = (arquera.getProgresoCarga() >= 1.0)
                    ? new Color(110, 255, 170)
                    : (enTrance ? new Color(255, 226, 85) : aceroPunta);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.04, arcoOffZ - 0.02 - tironCuerda * 0.5, 0.018, 0.018, 0.62, maderaVeta, false);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.04, arcoOffZ + 0.30 - tironCuerda * 0.5, 0.032, 0.026, 0.065, puntaCol, false);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.04, arcoOffZ - 0.29 - tironCuerda * 0.5, 0.044, 0.014, 0.09, plumaBlanca, false);
        } else {
            motor.construirParteArticulada(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY, arcoOffZ - 0.17, 0.015, 1.12, 0.015, cuerdaPlata);
        }

        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.12, arcoOffZ - 0.005, 0.056, 0.055, 0.066, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY - 0.12, arcoOffZ - 0.005, 0.056, 0.055, 0.066, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.40, arcoOffZ - 0.06, 0.052, 0.065, 0.062, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY - 0.40, arcoOffZ - 0.06, 0.052, 0.065, 0.062, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY + 0.64, arcoOffZ - 0.16, 0.044, 0.065, 0.054, oroBrillo, false);
            construirCajaSuave(lista, x, yBase, z, rot, arcoPivX, arcoPivY, arcoPivZ,
                pitchArco, rollArco, yawArco, -0.02, arcoOffY - 0.64, arcoOffZ - 0.16, 0.044, 0.065, 0.054, oroBrillo, false);
        }

        // --- BRAZO DERECHO ---
        double[] shDerRel = rotarPuntoLocal(0.29, 0.25, 0, pitchTorso, rollTorso, yawTorso);
        double shDerX = torsoPivX + shDerRel[0];
        double shDerY = torsoPivY + shDerRel[1];
        double shDerZ = torsoPivZ + shDerRel[2];

        double balanceoDer = Math.sin(ciclo) * 0.56 * vel * (1.0 - tensar) * (1.0 - pulsoBloqueo);
        double respBrazoDer = Math.sin(idle * 2.4 + 0.9) * 0.04 * quieto * (1.0 - tensar);

        double pitchBrazoDer;
        double rollBrazoDer;
        double yawBrazoDer;
        double flexionCodoDer;

        if (bloqueando) {
            pitchBrazoDer = -1.05;
            rollBrazoDer = 0.35;
            yawBrazoDer = yawTorso - 0.48;
            flexionCodoDer = 0.52;
        } else if (anim == Arquera.TipoAnimacion.LANZAR_BOOMERANG) {
            pitchBrazoDer = -1.35;
            rollBrazoDer = -0.35;
            yawBrazoDer = yawTorso + 1.15 - progAnim * 2.35;
            flexionCodoDer = 0.22;
        } else if (atrapando) {
            pitchBrazoDer = -1.30 + Math.sin(progAnim * Math.PI) * 0.25;
            rollBrazoDer = -0.18;
            yawBrazoDer = yawTorso - 0.15;
            flexionCodoDer = 0.40 + progAnim * 0.45;
        } else {
            pitchBrazoDer = (-0.12 + balanceoDer + respBrazoDer) * (1.0 - tensar)
                          + (-1.15 - retroceso * 0.25) * tensar;
            rollBrazoDer = (-0.09 - Math.sin(idle * 2.4) * 0.025 * quieto) * (1.0 - tensar)
                         - 0.24 * tensar;
            yawBrazoDer = yawTorso - 0.06 * (1.0 - tensar) - 0.32 * tensar;
            flexionCodoDer = (0.24 + Math.max(0.0, -balanceoDer) * 0.65 + 0.12 * vel) * (1.0 - tensar)
                           + (1.42 + tensar * 0.22) * tensar;
        }
        double pitchAntebrazoDer = pitchBrazoDer - flexionCodoDer;

        motor.construirParteArticulada(lista, x, yBase, z, rot, shDerX, shDerY, shDerZ,
            pitchBrazoDer, rollBrazoDer, yawBrazoDer, 0, -lenBrazoSup * 0.5, 0, 0.12, lenBrazoSup + 0.02, 0.12, piel);

        double[] elbDerRel = rotarPuntoLocal(0, -lenBrazoSup, 0, pitchBrazoDer, rollBrazoDer, yawBrazoDer);
        double elbDerX = shDerX + elbDerRel[0];
        double elbDerY = shDerY + elbDerRel[1];
        double elbDerZ = shDerZ + elbDerRel[2];

        motor.construirParteArticulada(lista, x, yBase, z, rot, elbDerX, elbDerY, elbDerZ,
            pitchAntebrazoDer, rollBrazoDer, yawBrazoDer, 0, -0.12, 0, 0.136, 0.26, 0.136, cueroOscuro);
        if (!esPatata) {
            construirCajaSuave(lista, x, yBase, z, rot, elbDerX, elbDerY, elbDerZ,
                pitchAntebrazoDer, rollBrazoDer, yawBrazoDer, 0, -0.03, 0, 0.146, 0.030, 0.146, cuero, true);
            construirCajaSuave(lista, x, yBase, z, rot, elbDerX, elbDerY, elbDerZ,
                pitchAntebrazoDer, rollBrazoDer, yawBrazoDer, 0, -0.12, 0, 0.146, 0.030, 0.146, cuero, true);
            construirCajaSuave(lista, x, yBase, z, rot, elbDerX, elbDerY, elbDerZ,
                pitchAntebrazoDer, rollBrazoDer, yawBrazoDer, 0, -0.21, 0, 0.146, 0.030, 0.146, oroBrillo, false);
        }

        // Boomerang en mano derecha mientras lo atrapa
        if (atrapando) {
            construirCajaSuave(lista, x, yBase, z, rot, elbDerX, elbDerY, elbDerZ,
                pitchAntebrazoDer, rollBrazoDer + 0.45, yawBrazoDer, 0.04, -0.26, 0.06, 0.34, 0.045, 0.08, oroBrillo, true);
            construirCajaSuave(lista, x, yBase, z, rot, elbDerX, elbDerY, elbDerZ,
                pitchAntebrazoDer, rollBrazoDer - 0.55, yawBrazoDer, -0.04, -0.26, 0.12, 0.34, 0.045, 0.08, bronceDorado, true);
        }

        // =========================================================================
        // 6. RENDERIZADO 3D DE PROYECTILES, ZONA DE LLUVIA Y BOOMERANG
        // =========================================================================
        construirProyectiles3D(lista, esPatata, maderaVeta, aceroPunta, plumaBlanca, bronceDorado, oroBrillo, verdeBrillo);
    }

    private void construirProyectiles3D(List<Motor3D.Poligono3D> lista, boolean esPatata,
                                        Color maderaVeta, Color aceroPunta, Color plumaBlanca,
                                        Color bronceDorado, Color oroBrillo, Color verdeBrillo) {
        // 1. Previsualización del área objetivo mientras carga el ataque pesado
        if (ultimaZonaPreviaLluvia != null && arquera.isCargandoAtaque()) {
            double carga = arquera.getProgresoCarga();
            Color colDisco = (carga >= 1.0)
                    ? new Color(80, 240, 145, 78)
                    : new Color(245, 210, 85, 55);
            motor.construirDiscoSuelo(lista, ultimaZonaPreviaLluvia[0], ultimaZonaPreviaLluvia[1],
                    Arquera.RADIO_LLUVIA, 16, colDisco);
            motor.construirDiscoSuelo(lista, ultimaZonaPreviaLluvia[0], ultimaZonaPreviaLluvia[1],
                    Arquera.RADIO_LLUVIA * carga, 14, new Color(255, 245, 160, 75));
        }

        // 2. Flechas del ataque básico en vuelo (con estela dorada 3D en Trance del Viento)
        for (Arquera.FlechaBasica f : arquera.getFlechasBasicas()) {
            Color colPunta = f.enTrance ? new Color(255, 228, 78) : aceroPunta;
            Color colAstil = f.enTrance ? new Color(230, 182, 65) : maderaVeta;

            motor.construirParteArticulada(lista, f.x, f.y, f.z, f.rotY,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0.032, 0.032, 0.80, colAstil);
            motor.construirParteArticulada(lista, f.x, f.y, f.z, f.rotY,
                    0, 0, 0, 0, 0, 0, 0, 0, 0.42, 0.065, 0.045, 0.14, colPunta);

            if (f.enTrance) {
                construirCajaSuave(lista, f.x, f.y, f.z, f.rotY,
                        0, 0, 0, 0, 0, 0, 0, 0, -0.78, 0.062, 0.022, 0.95, new Color(255, 212, 55, 155), false);
                if (!esPatata) {
                    construirCajaSuave(lista, f.x, f.y, f.z, f.rotY,
                            0, 0, 0, 0, 0, 0, 0, 0, -0.58, 0.028, 0.056, 0.72, new Color(255, 245, 155, 190), false);
                }
            }

            if (!esPatata) {
                construirCajaSuave(lista, f.x, f.y, f.z, f.rotY,
                        0, 0, 0, 0, 0, 0, 0, 0, -0.35, 0.095, 0.018, 0.16, plumaBlanca, false);
                construirCajaSuave(lista, f.x, f.y, f.z, f.rotY,
                        0, 0, 0, 0, 0, 0, 0, 0, -0.35, 0.018, 0.095, 0.16, plumaBlanca, false);
            }
        }

        // 3. Lluvias de 8 flechas activas
        for (Arquera.LluviaFlechas lluvia : arquera.getLluviasActivas()) {
            int alpha = (int) Math.max(15, 85 - lluvia.tiempoVida * 55);
            motor.construirDiscoSuelo(lista, lluvia.centroX, lluvia.centroZ, lluvia.radio, 18,
                    new Color(75, 225, 130, alpha));

            for (Arquera.FlechaLluvia fl : lluvia.flechas) {
                if (fl.impactoEnemigo) continue;
                motor.construirParteArticulada(lista, fl.x, fl.y, fl.z, 0,
                        0, 0, 0, 0, 0, 0, 0, 0.45, 0, 0.036, 0.85, 0.036, lluvia.enTrance ? new Color(230, 182, 65) : maderaVeta);
                motor.construirParteArticulada(lista, fl.x, fl.y, fl.z, 0,
                        0, 0, 0, 0, 0, 0, 0, 0.02, 0, 0.068, 0.15, 0.068, oroBrillo);
                if (lluvia.enTrance && !fl.tocoSuelo) {
                    construirCajaSuave(lista, fl.x, fl.y, fl.z, 0,
                            0, 0, 0, 0, 0, 0, 0, 1.25, 0, 0.055, 0.85, 0.055, new Color(255, 222, 75, 155), false);
                }
                if (!esPatata) {
                    construirCajaSuave(lista, fl.x, fl.y, fl.z, 0,
                            0, 0, 0, 0, 0, 0, 0, 0.84, 0, 0.10, 0.16, 0.02, plumaBlanca, false);
                }
            }
        }

        // 4. Boomerang girando por el coliseo
        Arquera.Boomerang b = arquera.getBoomerangActivo();
        if (b != null) {
            motor.construirDiscoSuelo(lista, b.x, b.z, 0.42, 8, new Color(0, 0, 0, 70));

            Color colAla = b.regresando ? verdeBrillo : bronceDorado;
            Color colFilo = b.regresando ? new Color(135, 255, 195) : oroBrillo;

            motor.construirParteArticulada(lista, b.x, b.y, b.z, b.giroVisual,
                    0, 0, 0, 0, 0, 0.55, 0.24, 0, 0.05, 0.56, 0.06, 0.13, colAla);
            motor.construirParteArticulada(lista, b.x, b.y, b.z, b.giroVisual,
                    0, 0, 0, 0, 0, -0.55, -0.24, 0, 0.05, 0.56, 0.06, 0.13, colAla);
            construirCajaSuave(lista, b.x, b.y, b.z, b.giroVisual,
                    0, 0, 0, 0, 0, 0, 0, 0.01, -0.05, 0.20, 0.07, 0.16, colFilo, false);
            if (!esPatata) {
                construirCajaSuave(lista, b.x, b.y, b.z, b.giroVisual,
                        0, 0, 0, 0, 0, 0.55, 0.46, 0.01, 0.05, 0.16, 0.05, 0.14, colFilo, false);
                construirCajaSuave(lista, b.x, b.y, b.z, b.giroVisual,
                        0, 0, 0, 0, 0, -0.55, -0.46, 0.01, 0.05, 0.16, 0.05, 0.14, colFilo, false);
            }
        }
    }

    // --- HUD DE LA ARQUERA ---

    @Override
    public void dibujarHUD(Graphics2D g2, int ancho, int alto, boolean miradaFijaCamara) {
        boolean enTrance = arquera.isTranceVientoActivo();

        // Panel Vida y Resistencia
        g2.setColor(new Color(0, 0, 0, 165));
        g2.fillRoundRect(20, 20, 290, 120, 12, 12);

        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        g2.setColor(Color.WHITE);
        g2.drawString("VIDA: " + arquera.getVidaActual() + " / " + arquera.getVidaMaxima(), 35, 45);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(35, 52, 255, 16);
        g2.setColor(new Color(215, 45, 45));
        int anchoVida = (int) (255 * ((double) arquera.getVidaActual() / arquera.getVidaMaxima()));
        g2.fillRect(35, 52, anchoVida, 16);

        g2.setColor(Color.WHITE);
        g2.drawString(String.format("RESISTENCIA: %.0f / %.0f", arquera.getResistenciaActual(), arquera.getResistenciaMaxima()), 35, 90);
        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(35, 97, 255, 16);
        g2.setColor(new Color(55, 205, 110));
        int anchoRes = (int) (255 * (arquera.getResistenciaActual() / arquera.getResistenciaMaxima()));
        g2.fillRect(35, 97, anchoRes, 16);

        // Panel Trance del Viento (ubicado justo entre Vida/Resistencia y el aviso de Mirada Fija)
        g2.setColor(new Color(0, 0, 0, 175));
        g2.fillRoundRect(20, 146, 290, 38, 10, 10);
        if (enTrance) {
            g2.setColor(new Color(60, 245, 160));
            g2.drawRoundRect(20, 146, 290, 38, 10, 10);
        } else if (arquera.isTranceVientoListo()) {
            g2.setColor(new Color(255, 220, 80));
            g2.drawRoundRect(20, 146, 290, 38, 10, 10);
        }

        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(32, 169, 266, 9);
        int anchoTrance = (int) (266 * arquera.getProgresoTrance());
        g2.setColor(enTrance
                ? new Color(55, 245, 165)
                : (arquera.isTranceVientoListo() ? new Color(255, 215, 70) : new Color(40, 155, 100)));
        g2.fillRect(32, 169, anchoTrance, 9);

        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        if (enTrance) {
            g2.setColor(new Color(125, 255, 195));
            g2.drawString(String.format("TRANCE DEL VIENTO: %.1fs  (50%% EVA | x5 CRÍT)", arquera.getTiempoRestanteTrance()), 32, 162);
        } else if (arquera.isTranceVientoListo()) {
            g2.setColor(new Color(255, 232, 105));
            g2.drawString("¡TRANCE DEL VIENTO LISTO!  [Pulsa F]", 32, 162);
        } else {
            g2.setColor(new Color(195, 235, 210));
            g2.drawString("TRANCE DEL VIENTO: " + arquera.getBajasParaTrance() + " / " + Arquera.BAJAS_PARA_TRANCE + " bajas  [F]", 32, 162);
        }

        // Panel derecho: Estado de Arco, Bloqueo y Boomerang
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        g2.setColor(arquera.isBloqueando() ? Color.CYAN : (enTrance ? new Color(115, 255, 185) : new Color(224, 182, 88)));
        g2.drawString(arquera.isBloqueando()
                ? "ARCO: Bloqueando (-2 HP) [Q]"
                : (enTrance ? "ARCO: 3 Flechas Gratis [TRANCE]" : "ARCO: Listo [Q: Bloquear]"),
                ancho - 300, 70);

        Arquera.Boomerang b = arquera.getBoomerangActivo();
        if (b != null) {
            if (b.regresando) {
                g2.setColor(new Color(105, 245, 175));
                g2.drawString("BOOMERANG: ¡Regresando!", ancho - 300, 95);
            } else {
                double restante = Math.max(0.0, b.duracionVuelo - b.tiempoVuelo);
                g2.setColor(Color.ORANGE);
                g2.drawString(String.format("BOOMERANG: En vuelo (%.1fs)", restante), ancho - 300, 95);
            }
        } else if (arquera.estaAtrapandoBoomerang()) {
            g2.setColor(Color.YELLOW);
            g2.drawString("BOOMERANG: ¡Atrapando!", ancho - 300, 95);
        } else {
            g2.setColor(Color.LIGHT_GRAY);
            g2.drawString("BOOMERANG: Listo [R] (30 Res.)", ancho - 300, 95);
        }

        // Mensaje temporal superior
        String msg = arquera.getMensajeHUD();
        if (!msg.isEmpty()) {
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            FontMetrics fm = g2.getFontMetrics();
            int w = fm.stringWidth(msg);
            g2.setColor(new Color(0, 0, 0, 160));
            g2.fillRoundRect(ancho / 2 - w / 2 - 14, 14, w + 28, 30, 10, 10);
            g2.setColor(enTrance ? new Color(115, 255, 190) : new Color(240, 215, 120));
            g2.drawString(msg, ancho / 2 - w / 2, 35);
        }

        // Barra de carga de la lluvia de flechas (1.5s normal / 0.9s en Trance)
        double carga = arquera.getProgresoCarga();
        if (arquera.isCargandoAtaque() && carga > 0) {
            g2.setColor(new Color(0, 0, 0, 185));
            g2.fillRoundRect(ancho / 2 - 115, alto - 95, 230, 24, 8, 8);
            boolean listo = carga >= 1.0 && arquera.getResistenciaActual() >= Arquera.COSTE_PESADO;
            g2.setColor(listo ? new Color(85, 245, 155) : new Color(255, 210, 60));
            g2.fillRoundRect(ancho / 2 - 112, alto - 92, (int) (224 * carga), 18, 6, 6);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            String txtCarga = (carga >= 1.0)
                    ? (arquera.getResistenciaActual() >= Arquera.COSTE_PESADO ? "¡LLUVIA DE FLECHAS LISTA!" : "Falta resistencia (40)")
                    : (enTrance ? "Cargando lluvia rápida (0.9s)..." : "Cargando lluvia de flechas...");
            FontMetrics fmC = g2.getFontMetrics();
            g2.drawString(txtCarga, ancho / 2 - fmC.stringWidth(txtCarga) / 2, alto - 104);
        }

        // Barra de controles inferior
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        String estadoMiradaTxt = miradaFijaCamara ? "Desbloquear Mirada" : "Fijar Mirada";
        String txtControles = "AWSD: Mover | Clic Der.: Cámara | Ctrl Izq.: " + estadoMiradaTxt
                + " | Clic Izq.: Flecha/Lluvia | Q: Bloq. | R: Boomerang | F: Trance | ESC: Menú";
        FontMetrics fmCtrl = g2.getFontMetrics();
        int wCtrl = fmCtrl.stringWidth(txtControles) + 22;
        g2.setColor(new Color(0, 0, 0, 125));
        g2.fillRoundRect(20, alto - 44, wCtrl, 26, 8, 8);
        g2.setColor(Color.WHITE);
        g2.drawString(txtControles, 31, alto - 27);
    }
}