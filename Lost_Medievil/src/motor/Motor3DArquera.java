package motor;

import entidades.Entidad;
import escenario.Coliseo;
import herramientas.ModoAdminDev; // [DEV-ADMIN]
import personajes.arquera.Arquera;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class Motor3DArquera {

    private final Motor3D motor;
    private Arquera arquera;
    private final Random random = new Random();

    public Motor3DArquera(Motor3D motor, double x, double z) {
        this.motor = motor;
        this.arquera = new Arquera(x, z);
    }

    public void reiniciar(double x, double z) {
        this.arquera = new Arquera(x, z);
    }

    public Arquera getArquera() {
        return arquera;
    }

    public void actualizar(boolean[] teclas, double camYaw, Coliseo coliseo, double dt) {
        if (!arquera.estaVivo()) return;

        double avance = 0.0;
        double lateral = 0.0;
        if (teclas[KeyEvent.VK_W]) avance += 1.0;
        if (teclas[KeyEvent.VK_S]) avance -= 1.0;
        if (teclas[KeyEvent.VK_D]) lateral += 1.0;
        if (teclas[KeyEvent.VK_A]) lateral -= 1.0;

        arquera.mover(avance, lateral, camYaw, dt);
        arquera.actualizar(dt);
        coliseo.resolverColisiones(arquera);
        ModoAdminDev.mantenerInmortalidad(arquera); // [DEV-ADMIN]
    }

    public void actualizarPostEnemigos(List<Entidad> enemigos, double dt) {
        ModoAdminDev.ejecutarConDanioAdmin(enemigos, () ->
            arquera.actualizarProyectiles(enemigos, motor.coliseo.radioArena, dt)
        );
        generarEfectos();
    }

    public void registrarBajaEnemigo() {
        arquera.registrarBajaEnemigo();
    }

    public int curarFinOleada(double porcentaje) {
        return arquera.curarPorcentaje(porcentaje);
    }

    public void procesarKeyPressed(KeyEvent e, boolean[] teclas, List<Entidad> enemigos) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_Q) {
            if (arquera.estaVivo()) {
                double av = 0.0;
                double lat = 0.0;
                if (teclas[KeyEvent.VK_W]) av += 1.0;
                if (teclas[KeyEvent.VK_S]) av -= 1.0;
                if (teclas[KeyEvent.VK_D]) lat += 1.0;
                if (teclas[KeyEvent.VK_A]) lat -= 1.0;
                arquera.activarVoltereta(av, lat, motor.camYaw);
            }
        } else if (code == KeyEvent.VK_R) {
            if (arquera.estaVivo()) {
                ModoAdminDev.ejecutarConDanioAdmin(enemigos, () -> arquera.habilidadEspecial(enemigos));
            }
        } else if (code == KeyEvent.VK_E) {
            if (arquera.estaVivo()) {
                arquera.activarOjoHalcon();
            }
        }
    }

    public void procesarKeyReleased(KeyEvent e) {
    }

    public void procesarKeyTyped(KeyEvent e) {
    }

    public void procesarMousePressed(MouseEvent e) {
        if (arquera.estaVivo() && SwingUtilities.isLeftMouseButton(e)) {
            arquera.ataquePrincipalPresionado();
        }
    }

    public void procesarMouseReleased(MouseEvent e, List<Entidad> enemigos) {
        if (arquera.estaVivo() && SwingUtilities.isLeftMouseButton(e)) {
            ModoAdminDev.ejecutarConDanioAdmin(enemigos, () -> arquera.ataquePrincipalSoltado(enemigos));
        }
    }

    private void generarEfectos() {
        if (arquera.consumirEventoActivacionEspecial()) {
            motor.setSacudidaCamara(0.22);
            motor.agregarOnda(new Motor3D.OndaChoque(
                arquera.x, arquera.z, 0.5, 5.5, new Color(80, 245, 130)
            ));
        }

        if (arquera.consumirEventoVoltereta()) {
            for (int i = 0; i < 12; i++) {
                double ang = (2 * Math.PI / 12) * i + random.nextDouble() * 0.3;
                double vel = 2.0 + random.nextDouble() * 2.5;
                motor.agregarParticula(new Motor3D.Particula(
                    arquera.x, 0.25, arquera.z,
                    Math.cos(ang) * vel, 0.8 + random.nextDouble() * 1.2, Math.sin(ang) * vel,
                    0.35 + random.nextDouble() * 0.2, 0.14,
                    new Color(195, 225, 180), true
                ));
            }
        }

        if (arquera.consumirEventoLluviaFlechas()) {
            double lx = arquera.getLluviaX();
            double lz = arquera.getLluviaZ();
            motor.setSacudidaCamara(0.28);
            motor.agregarOnda(new Motor3D.OndaChoque(
                lx, lz, 0.4, 4.8, new Color(110, 235, 140)
            ));

            for (int i = 0; i < 24; i++) {
                double ang = random.nextDouble() * Math.PI * 2;
                double rad = random.nextDouble() * 4.2;
                motor.agregarParticula(new Motor3D.Particula(
                    lx + Math.cos(ang) * rad, 6.5 + random.nextDouble() * 2.0, lz + Math.sin(ang) * rad,
                    0.0, -14.0 - random.nextDouble() * 4.0, 0.0,
                    0.45 + random.nextDouble() * 0.2, 0.16,
                    new Color(230, 242, 120), false
                ));
            }
        }
    }

    public void construirModelo3D(List<Motor3D.Poligono3D> lista) {
        double rot = arquera.rotacionY;
        double ciclo = arquera.getCicloCaminata();
        double vel = arquera.getVelocidadVisual();
        boolean halcon = arquera.isOjoHalconActivo();

        Color tunicaVerde = halcon ? new Color(46, 165, 58) : new Color(40, 145, 70);
        Color cueroMarron = new Color(105, 68, 42);
        Color piel = new Color(228, 188, 152);
        Color maderaArco = new Color(145, 92, 42);
        Color peloCastano = new Color(82, 50, 28);

        // Sombra proyectada en el suelo
        motor.construirDiscoSuelo(lista, arquera.x, arquera.z, 0.55, 12, new Color(20, 20, 25, 110));

        double bob = Math.abs(Math.sin(ciclo)) * 0.06 * vel;
        double yBase = arquera.y + bob;
        double angPiernaIzq = Math.sin(ciclo) * 0.65 * vel;
        double angPiernaDer = -Math.sin(ciclo) * 0.65 * vel;

        if (arquera.getAnimacionActual() == Arquera.TipoAnimacion.VOLTERETA) {
            yBase = arquera.y + 0.15;
            angPiernaIzq = 0.8;
            angPiernaDer = -0.5;
        }

        // Pierna izquierda y bota
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 0.78, arquera.z, rot,
            -0.14, 0.0, 0.0, angPiernaIzq, 0.0, 0.0,
            0.0, -0.38, 0.0, 0.16, 0.76, 0.18, cueroMarron
        );
        // Pierna derecha y bota
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 0.78, arquera.z, rot,
            0.14, 0.0, 0.0, angPiernaDer, 0.0, 0.0,
            0.0, -0.38, 0.0, 0.16, 0.76, 0.18, cueroMarron
        );

        // Torso y túnica de exploradora
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 0.78, arquera.z, rot,
            0.0, 0.0, 0.0, 0.05 * vel, 0.0, 0.0,
            0.0, 0.34, 0.0, 0.44, 0.68, 0.26, tunicaVerde
        );

        // Carcaj en la espalda con plumas
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 1.15, arquera.z, rot,
            0.0, 0.0, 0.0, 0.0, 0.0, -0.35,
            0.06, 0.05, -0.20, 0.14, 0.56, 0.14, cueroMarron
        );

        // Cabeza y capucha
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 1.48, arquera.z, rot,
            0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
            0.0, 0.16, 0.0, 0.28, 0.30, 0.28, piel
        );
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 1.48, arquera.z, rot,
            0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
            0.0, 0.24, -0.02, 0.31, 0.20, 0.31, tunicaVerde
        );
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 1.48, arquera.z, rot,
            0.0, 0.0, 0.0, 0.15, 0.0, 0.0,
            0.0, 0.06, -0.17, 0.12, 0.26, 0.10, peloCastano
        );

        double tensado = arquera.getProgresoCarga();

        // Brazo izquierdo extendido sosteniendo el arco largo
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 1.38, arquera.z, rot,
            -0.26, 0.0, 0.0, -1.42, 0.0, 0.15,
            0.0, -0.26, 0.0, 0.13, 0.54, 0.13, tunicaVerde
        );

        // Brazo derecho tensando la cuerda
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 1.38, arquera.z, rot,
            0.26, 0.0, 0.0, -1.35 + tensado * 0.45, 0.0, -0.22,
            0.0, -0.24, 0.0, 0.13, 0.50, 0.13, piel
        );

        // Arco largo
        motor.construirParteArticulada(
            lista, arquera.x, yBase + 1.38, arquera.z, rot,
            -0.26, 0.0, 0.0, -0.12, 0.0, 0.0,
            0.0, 0.02, 0.52, 0.06, 1.32, 0.08, maderaArco
        );

        // Proyectiles (flechas activas en vuelo)
        for (Arquera.Flecha3D f : arquera.getFlechasActivas()) {
            Color colFlecha = f.perforante
                ? new Color(90, 255, 140)
                : (f.tensada ? new Color(255, 215, 85) : new Color(225, 225, 230));
            motor.construirParteArticulada(
                lista, f.x, f.y, f.z, f.rotacionY,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.06, 0.06, 0.85, colFlecha
            );
        }
    }

    public void dibujarHUD(Graphics2D g2, int ancho, int alto, boolean miradaFijaCamara) {
        // Panel principal superior izquierdo (misma dimensión y estilo que el Caballero: 290x198)
        g2.setColor(new Color(15, 15, 20, 185));
        g2.fillRoundRect(16, 16, 290, 198, 14, 14);

        // --- 1. BARRA DE VIDA ---
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        String textoVida = ModoAdminDev.isActivo()
            ? "VIDA: " + arquera.getVidaActual() + " / " + arquera.getVidaMaxima() + " (INMORTAL)"
            : "VIDA: " + arquera.getVidaActual() + " / " + arquera.getVidaMaxima();
        g2.drawString(textoVida, 28, 38);

        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(28, 44, 250, 16);
        g2.setColor(ModoAdminDev.isActivo()
            ? new Color(190, 95, 245)
            : (arquera.getVidaActual() > 45 ? new Color(50, 200, 70) : new Color(220, 50, 50)));
        int anchoVida = (int) (250.0 * arquera.getVidaActual() / arquera.getVidaMaxima());
        g2.fillRect(28, 44, anchoVida, 16);

        // --- 2. BARRA DE RESISTENCIA ---
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        g2.drawString(
            String.format(Locale.US, "RESISTENCIA: %.0f / %.0f", arquera.getResistenciaActual(), arquera.getResistenciaMaxima()),
            28, 82
        );

        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(28, 88, 250, 14);
        g2.setColor(arquera.getResistenciaActual() >= 25.0 ? new Color(230, 180, 40) : new Color(235, 110, 45));
        int anchoRes = (int) (250.0 * arquera.getResistenciaActual() / arquera.getResistenciaMaxima());
        g2.fillRect(28, 88, anchoRes, 14);

        // --- 3. BARRA DE HABILIDAD DEFINITIVA (OJO DE HALCÓN [E]) ---
        int anchoEsp;
        if (arquera.isOjoHalconActivo()) {
            g2.setColor(new Color(110, 245, 235));
            g2.drawString(
                String.format(Locale.US, "OJO DE HALCÓN: %.1fs", arquera.getTiempoOjoHalcon()),
                28, 124
            );
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(28, 130, 250, 12);
            g2.setColor(new Color(80, 235, 220));
            anchoEsp = (int) (250.0 * arquera.getTiempoOjoHalcon() / arquera.getDuracionOjoHalcon());
            g2.fillRect(28, 130, anchoEsp, 12);
        } else if (arquera.isEspecialListo()) {
            g2.setColor(new Color(255, 225, 90));
            g2.drawString("OJO DE HALCÓN: ¡LISTO! [E]", 28, 124);
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(28, 130, 250, 12);
            g2.setColor(new Color(255, 210, 60));
            g2.fillRect(28, 130, 250, 12);
        } else {
            g2.setColor(new Color(190, 200, 215));
            g2.drawString(
                "OJO DE HALCÓN: " + arquera.getBajasEspecialActuales() + "/" + arquera.getBajasParaEspecial() + " bajas",
                28, 124
            );
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(28, 130, 250, 12);
            g2.setColor(new Color(110, 165, 235));
            anchoEsp = (int) (250.0 * arquera.getBajasEspecialActuales() / Math.max(1, arquera.getBajasParaEspecial()));
            g2.fillRect(28, 130, anchoEsp, 12);
        }

        // --- 4. INDICADORES DE ESTADO DE ARMAS Y HABILIDADES (estilo Espada / Escudo) ---
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        if (arquera.getResistenciaActual() >= 45.0) {
            g2.setColor(Color.WHITE);
            g2.drawString("LLUVIA DE FLECHAS: Lista [R]", 28, 162);
        } else {
            g2.setColor(Color.ORANGE);
            g2.drawString("LLUVIA DE FLECHAS: Sin energía [R]", 28, 162);
        }

        if (arquera.getAnimacionActual() == Arquera.TipoAnimacion.VOLTERETA) {
            g2.setColor(Color.CYAN);
            g2.drawString("VOLTERETA: Esquivando [Q]", 28, 182);
        } else if (arquera.getResistenciaActual() >= 25.0) {
            g2.setColor(Color.LIGHT_GRAY);
            g2.drawString("VOLTERETA: Lista [Q]", 28, 182);
        } else {
            g2.setColor(Color.ORANGE);
            g2.drawString("VOLTERETA: Sin energía [Q]", 28, 182);
        }

        // Aviso contextual inferior dentro del panel
        if (arquera.isOjoHalconActivo()) {
            g2.setColor(new Color(110, 245, 160));
            g2.drawString("FLECHAS PERFORANTES: Activas", 28, 202);
        } else if (arquera.isEspecialListo()) {
            g2.setColor(Color.YELLOW);
            g2.drawString("Pulsa [E] para activar Ojo de Halcón", 28, 202);
        } else if (arquera.isCargandoDisparo() && arquera.getProgresoCarga() >= 1.0) {
            g2.setColor(Color.YELLOW);
            g2.drawString("¡DISPARO TENSADO LISTO!", 28, 202);
        }

        // --- 5. MENSAJE DE ACCIÓN CENTRAL ---
        String msg = arquera.getMensajeHUD();
        if (msg != null && !msg.isEmpty()) {
            g2.setFont(new Font("SansSerif", Font.BOLD, 18));
            FontMetrics fm = g2.getFontMetrics();
            int w = fm.stringWidth(msg);
            g2.setColor(new Color(15, 15, 20, 190));
            g2.fillRoundRect(ancho / 2 - w / 2 - 14, alto - 115, w + 28, 34, 12, 12);
            g2.setColor(new Color(255, 225, 90));
            g2.drawString(msg, ancho / 2 - w / 2, alto - 92);
        }

        // --- 6. BARRA CENTRAL DE CARGA DE DISPARO ---
        if (arquera.isCargandoDisparo()) {
            double prog = arquera.getProgresoCarga();
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            String txtCarga = (prog >= 1.0) ? "¡DISPARO TENSADO LISTO!" : "Tensando arco largo...";
            FontMetrics fmCarga = g2.getFontMetrics();
            int wCarga = fmCarga.stringWidth(txtCarga);
            g2.setColor(prog >= 1.0 ? new Color(255, 230, 80) : Color.WHITE);
            g2.drawString(txtCarga, ancho / 2 - wCarga / 2, alto / 2 + 30);

            g2.setColor(new Color(15, 15, 20, 200));
            g2.fillRoundRect(ancho / 2 - 90, alto / 2 + 38, 180, 10, 6, 6);
            g2.setColor(prog >= 1.0 ? new Color(255, 215, 60) : new Color(90, 225, 130));
            g2.fillRoundRect(ancho / 2 - 90, alto / 2 + 38, (int) (180.0 * prog), 10, 6, 6);
            g2.setColor(Color.WHITE);
            g2.drawRoundRect(ancho / 2 - 90, alto / 2 + 38, 180, 10, 6, 6);
        }

        // --- 7. BARRA INFERIOR DE CONTROLES ---
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        String estadoMiradaTxt = miradaFijaCamara ? "Desbloquear Mirada" : "Fijar Mirada";
        String controles = "AWSD: Mover | Clic Der.: Cámara | Ctrl Izq.: " + estadoMiradaTxt
            + " | Clic Izq.: Disparar (Mantener: Tensado) | Q: Voltereta | R: Lluvia | E: Ojo de Halcón | ESC: Menú";
        FontMetrics fmCtrl = g2.getFontMetrics();
        int wCtrl = fmCtrl.stringWidth(controles);
        g2.setColor(new Color(15, 15, 20, 185));
        g2.fillRoundRect(ancho / 2 - wCtrl / 2 - 14, alto - 34, wCtrl + 28, 24, 10, 10);
        g2.setColor(Color.WHITE);
        g2.drawString(controles, ancho / 2 - wCtrl / 2, alto - 18);
    }
}