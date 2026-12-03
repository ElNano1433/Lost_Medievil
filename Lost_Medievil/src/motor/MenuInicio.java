package motor;

import herramientas.MonitorRendimiento; // [DEV-ADMIN]

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class MenuInicio extends JPanel implements MouseListener, MouseMotionListener, KeyListener {

    @FunctionalInterface
    public interface LanzadorPartida {
        void iniciar(String idPersonaje, Motor3D.CalidadGrafica calidad, int fpsObjetivo);
    }

    private final int ANCHO = 1024;
    private final int ALTO = 720;

    private enum PantallaMenu { PRINCIPAL, SELECCION_PERSONAJE }
    private PantallaMenu pantallaActual = PantallaMenu.PRINCIPAL;

    public static class InfoPersonaje {
        public final String id;
        public final String nombre;
        public final String subtitulo;
        public final String estadisticas;
        public final Color colorTema;
        public final boolean desbloqueado;

        public InfoPersonaje(String id, String nombre, String subtitulo, String estadisticas, Color colorTema, boolean desbloqueado) {
            this.id = id;
            this.nombre = nombre;
            this.subtitulo = subtitulo;
            this.estadisticas = estadisticas;
            this.colorTema = colorTema;
            this.desbloqueado = desbloqueado;
        }
    }

    private final List<InfoPersonaje> personajes = new ArrayList<>();
    private int indiceSeleccionado = 0;

    // Selector de calidad gráfica
    private final Motor3D.CalidadGrafica[] opcionesGraficos = Motor3D.CalidadGrafica.values();
    private Motor3D.CalidadGrafica calidadSeleccionada = Motor3D.CalidadGrafica.NORMAL;
    private final Rectangle[] botonesGraficos = new Rectangle[3];

    // Selector de límite de FPS (60 o 90)
    private final int[] opcionesFps = {60, 90};
    private int fpsSeleccionado = 60;
    private final Rectangle[] botonesFps = new Rectangle[2];

    // Botones del menú principal
    private final Rectangle btnJugar = new Rectangle(ANCHO / 2 - 160, 235, 320, 48);
    private final Rectangle btnPersonaje = new Rectangle(ANCHO / 2 - 160, 295, 320, 48);
    private final Rectangle btnSalir = new Rectangle(ANCHO / 2 - 160, 355, 320, 48);

    // Botones de selección de personaje
    private final Rectangle btnVolver = new Rectangle(ANCHO / 2 - 130, 595, 260, 52);
    private final List<Rectangle> tarjetasPersonajes = new ArrayList<>();

    private Point ratonPos = new Point(-1, -1);
    private final LanzadorPartida alPulsarJugar;
    private boolean bloqueoAltEnye = false; // [DEV-ADMIN]

    private static class ChispaMenu {
        double x, y, vy, vx, tamano, alpha;
    }
    private final List<ChispaMenu> chispas = new ArrayList<>();
    private final Random random = new Random();
    private final Timer timerAnimacion;

    public MenuInicio(Consumer<String> alPulsarJugar) {
        this((id, calidad, fps) -> alPulsarJugar.accept(id));
    }

    public MenuInicio(BiConsumer<String, Motor3D.CalidadGrafica> alPulsarJugar) {
        this((id, calidad, fps) -> alPulsarJugar.accept(id, calidad));
    }

    public MenuInicio(LanzadorPartida alPulsarJugar) {
        this.alPulsarJugar = alPulsarJugar;
        setPreferredSize(new Dimension(ANCHO, ALTO));
        setFocusable(true);
        addMouseListener(this);
        addMouseMotionListener(this);
        addKeyListener(this);

        inicializarPersonajes();
        calcularTarjetas();
        calcularBotonesGraficos();
        calcularBotonesFps();

        for (int i = 0; i < 45; i++) {
            chispas.add(crearChispa(true));
        }

        timerAnimacion = new Timer(30, e -> {
            actualizarChispas();
            repaint();
        });
        timerAnimacion.start();
    }

    private void inicializarPersonajes() {
        personajes.add(new InfoPersonaje(
            "caballero",
            "Caballero",
            "Espada y Escudo",
            "Vida: 200  |  Resistencia: 100",
            new Color(185, 45, 45),
            true
        ));
        personajes.add(new InfoPersonaje(
            "arquero",
            "???",
            "Próximamente",
            "Personaje bloqueado",
            new Color(85, 85, 95),
            false
        ));
        personajes.add(new InfoPersonaje(
            "mago",
            "???",
            "Próximamente",
            "Personaje bloqueado",
            new Color(85, 85, 95),
            false
        ));
    }

    private void calcularTarjetas() {
        tarjetasPersonajes.clear();
        int anchoCard = 250;
        int altoCard = 320;
        int separacion = 35;
        int totalAncho = personajes.size() * anchoCard + (personajes.size() - 1) * separacion;
        int inicioX = (ANCHO - totalAncho) / 2;

        for (int i = 0; i < personajes.size(); i++) {
            tarjetasPersonajes.add(new Rectangle(inicioX + i * (anchoCard + separacion), 215, anchoCard, altoCard));
        }
    }

    private void calcularBotonesGraficos() {
        int anchoOpcion = 136;
        int altoOpcion = 38;
        int separacion = 12;
        int totalAncho = opcionesGraficos.length * anchoOpcion + (opcionesGraficos.length - 1) * separacion;
        int inicioX = (ANCHO - totalAncho) / 2;
        int y = 446;

        for (int i = 0; i < opcionesGraficos.length; i++) {
            botonesGraficos[i] = new Rectangle(inicioX + i * (anchoOpcion + separacion), y, anchoOpcion, altoOpcion);
        }
    }

    private void calcularBotonesFps() {
        int anchoOpcion = 148;
        int altoOpcion = 38;
        int separacion = 16;
        int totalAncho = opcionesFps.length * anchoOpcion + (opcionesFps.length - 1) * separacion;
        int inicioX = (ANCHO - totalAncho) / 2;
        int y = 548;

        for (int i = 0; i < opcionesFps.length; i++) {
            botonesFps[i] = new Rectangle(inicioX + i * (anchoOpcion + separacion), y, anchoOpcion, altoOpcion);
        }
    }

    private ChispaMenu crearChispa(boolean aleatoriaEnY) {
        ChispaMenu c = new ChispaMenu();
        c.x = random.nextDouble() * ANCHO;
        c.y = aleatoriaEnY ? random.nextDouble() * ALTO : ALTO + 10;
        c.vy = 0.6 + random.nextDouble() * 1.4;
        c.vx = (random.nextDouble() - 0.5) * 0.5;
        c.tamano = 2 + random.nextDouble() * 3.5;
        c.alpha = 80 + random.nextDouble() * 140;
        return c;
    }

    private void actualizarChispas() {
        for (int i = 0; i < chispas.size(); i++) {
            ChispaMenu c = chispas.get(i);
            c.x += c.vx;
            c.y -= c.vy;
            if (c.y < -10) {
                chispas.set(i, crearChispa(false));
            }
        }
    }

    public void activarAnimacion(boolean activa) {
        if (activa && !timerAnimacion.isRunning()) {
            timerAnimacion.start();
        } else if (!activa && timerAnimacion.isRunning()) {
            timerAnimacion.stop();
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        MonitorRendimiento.inicioRender(); // [DEV-ADMIN]

        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        GradientPaint fondo = new GradientPaint(0, 0, new Color(20, 18, 26), 0, ALTO, new Color(42, 26, 22));
        g2.setPaint(fondo);
        g2.fillRect(0, 0, ANCHO, ALTO);

        g2.setColor(new Color(180, 145, 65, 110));
        g2.setStroke(new BasicStroke(2f));
        g2.drawRect(24, 24, ANCHO - 48, ALTO - 48);
        g2.drawRect(30, 30, ANCHO - 60, ALTO - 60);

        for (ChispaMenu c : chispas) {
            g2.setColor(new Color(255, 180, 70, (int) c.alpha));
            g2.fillOval((int) c.x, (int) c.y, (int) c.tamano, (int) c.tamano);
        }

        if (pantallaActual == PantallaMenu.PRINCIPAL) {
            dibujarMenuPrincipal(g2);
        } else {
            dibujarSeleccionPersonaje(g2);
        }

        MonitorRendimiento.finRender(0, chispas.size(), calidadSeleccionada.getNombre() + " (Menú)", false, fpsSeleccionado); // [DEV-ADMIN]
        MonitorRendimiento.dibujarHUD(g2, ANCHO, ALTO); // [DEV-ADMIN]
    }

    private void dibujarMenuPrincipal(Graphics2D g2) {
        String titulo = "LOST MEDIEVIL";
        g2.setFont(new Font("Serif", Font.BOLD, 66));
        FontMetrics fm = g2.getFontMetrics();
        int tx = (ANCHO - fm.stringWidth(titulo)) / 2;

        g2.setColor(new Color(0, 0, 0, 180));
        g2.drawString(titulo, tx + 4, 134);
        g2.setColor(new Color(230, 190, 85));
        g2.drawString(titulo, tx, 130);

        g2.setColor(new Color(210, 170, 70));
        g2.fillRect(ANCHO / 2 - 180, 150, 360, 3);

        InfoPersonaje actual = personajes.get(indiceSeleccionado);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 17));
        String sub = "Campeón seleccionado: " + actual.nombre + " (" + actual.subtitulo + ")";
        FontMetrics fmSub = g2.getFontMetrics();
        g2.setColor(new Color(215, 210, 195));
        g2.drawString(sub, (ANCHO - fmSub.stringWidth(sub)) / 2, 195);

        dibujarBoton(g2, btnJugar, "JUGAR", true);
        dibujarBoton(g2, btnPersonaje, "CAMBIAR PERSONAJE", false);
        dibujarBoton(g2, btnSalir, "SALIR", false);

        dibujarSelectorGraficos(g2);
        dibujarSelectorFps(g2);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g2.setColor(new Color(150, 145, 135));
        String pie = "Pulsa ESC durante el combate para volver a este menú  |  Alt + Ñ: Monitor de rendimiento"; // [DEV-ADMIN]
        FontMetrics fmPie = g2.getFontMetrics();
        g2.drawString(pie, (ANCHO - fmPie.stringWidth(pie)) / 2, ALTO - 38);
    }

    private void dibujarSelectorGraficos(Graphics2D g2) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        String etiqueta = "CALIDAD GRÁFICA";
        FontMetrics fmEt = g2.getFontMetrics();
        g2.setColor(new Color(220, 185, 85));
        g2.drawString(etiqueta, (ANCHO - fmEt.stringWidth(etiqueta)) / 2, 436);

        for (int i = 0; i < opcionesGraficos.length; i++) {
            Motor3D.CalidadGrafica opcion = opcionesGraficos[i];
            Rectangle rect = botonesGraficos[i];
            boolean activa = (opcion == calidadSeleccionada);
            boolean hover = rect.contains(ratonPos);

            Color fondo;
            Color borde;
            Color textoColor;

            if (activa) {
                switch (opcion) {
                    case PATATA:
                        fondo = new Color(62, 92, 54);
                        borde = new Color(145, 225, 115);
                        textoColor = new Color(220, 255, 205);
                        break;
                    case PLUS_ULTRA:
                        fondo = new Color(145, 45, 32);
                        borde = new Color(255, 185, 65);
                        textoColor = new Color(255, 235, 160);
                        break;
                    case NORMAL:
                    default:
                        fondo = new Color(68, 60, 82);
                        borde = new Color(240, 200, 80);
                        textoColor = Color.WHITE;
                        break;
                }
            } else {
                fondo = hover ? new Color(56, 50, 66) : new Color(34, 30, 42);
                borde = hover ? new Color(195, 165, 85) : new Color(115, 100, 72);
                textoColor = new Color(185, 180, 170);
            }

            g2.setColor(fondo);
            g2.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);

            g2.setStroke(new BasicStroke(activa ? 2.5f : 1.5f));
            g2.setColor(borde);
            g2.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);

            g2.setFont(new Font("Serif", Font.BOLD, 16));
            FontMetrics fmOp = g2.getFontMetrics();
            int tx = rect.x + (rect.width - fmOp.stringWidth(opcion.getNombre())) / 2;
            int ty = rect.y + (rect.height + fmOp.getAscent() - fmOp.getDescent()) / 2;
            g2.setColor(textoColor);
            g2.drawString(opcion.getNombre(), tx, ty);
        }

        String desc;
        switch (calidadSeleccionada) {
            case PATATA:
                desc = "Modo optimizado: sin bordes, sombras ni efectos extra para máximos FPS";
                break;
            case PLUS_ULTRA:
                desc = "Detalle máximo: texturas, escenario completo y 3er hilo de CPU activo";
                break;
            case NORMAL:
            default:
                desc = "Configuración estándar: equilibrio entre detalle visual y fluidez";
                break;
        }
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        FontMetrics fmDesc = g2.getFontMetrics();
        g2.setColor(new Color(190, 185, 175));
        g2.drawString(desc, (ANCHO - fmDesc.stringWidth(desc)) / 2, 503);
    }

    private void dibujarSelectorFps(Graphics2D g2) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        String etiqueta = "LÍMITE DE FOTOGRAMAS";
        FontMetrics fmEt = g2.getFontMetrics();
        g2.setColor(new Color(120, 215, 245));
        g2.drawString(etiqueta, (ANCHO - fmEt.stringWidth(etiqueta)) / 2, 538);

        for (int i = 0; i < opcionesFps.length; i++) {
            int valorFps = opcionesFps[i];
            Rectangle rect = botonesFps[i];
            boolean activa = (valorFps == fpsSeleccionado);
            boolean hover = rect.contains(ratonPos);

            Color fondo;
            Color borde;
            Color textoColor;

            if (activa) {
                if (valorFps == 90) {
                    fondo = new Color(36, 86, 112);
                    borde = new Color(95, 225, 255);
                    textoColor = new Color(215, 250, 255);
                } else {
                    fondo = new Color(68, 60, 82);
                    borde = new Color(240, 200, 80);
                    textoColor = Color.WHITE;
                }
            } else {
                fondo = hover ? new Color(56, 50, 66) : new Color(34, 30, 42);
                borde = hover ? new Color(150, 185, 205) : new Color(100, 95, 85);
                textoColor = new Color(185, 180, 170);
            }

            g2.setColor(fondo);
            g2.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);

            g2.setStroke(new BasicStroke(activa ? 2.5f : 1.5f));
            g2.setColor(borde);
            g2.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);

            String textoBtn = valorFps + " FPS";
            g2.setFont(new Font("Serif", Font.BOLD, 16));
            FontMetrics fmOp = g2.getFontMetrics();
            int tx = rect.x + (rect.width - fmOp.stringWidth(textoBtn)) / 2;
            int ty = rect.y + (rect.height + fmOp.getAscent() - fmOp.getDescent()) / 2;
            g2.setColor(textoColor);
            g2.drawString(textoBtn, tx, ty);
        }

        String descFps = (fpsSeleccionado == 90)
                ? "Alta fluidez (90 FPS / 11.1 ms): cámara y animaciones más suaves"
                : "Estándar (60 FPS / 16.7 ms): menor consumo de CPU y GPU";
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        FontMetrics fmDesc = g2.getFontMetrics();
        g2.setColor(new Color(190, 185, 175));
        g2.drawString(descFps, (ANCHO - fmDesc.stringWidth(descFps)) / 2, 605);
    }

    private void dibujarSeleccionPersonaje(Graphics2D g2) {
        String titulo = "CAMBIAR PERSONAJE";
        g2.setFont(new Font("Serif", Font.BOLD, 44));
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(new Color(230, 190, 85));
        g2.drawString(titulo, (ANCHO - fm.stringWidth(titulo)) / 2, 120);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 16));
        String instruccion = "Selecciona un héroe disponible para entrar al Coliseo";
        FontMetrics fmInst = g2.getFontMetrics();
        g2.setColor(new Color(200, 195, 185));
        g2.drawString(instruccion, (ANCHO - fmInst.stringWidth(instruccion)) / 2, 160);

        for (int i = 0; i < personajes.size(); i++) {
            InfoPersonaje p = personajes.get(i);
            Rectangle card = tarjetasPersonajes.get(i);
            boolean seleccionado = (i == indiceSeleccionado);
            boolean hover = card.contains(ratonPos) && p.desbloqueado;

            g2.setColor(hover ? new Color(58, 50, 66) : new Color(36, 32, 44));
            g2.fillRoundRect(card.x, card.y, card.width, card.height, 14, 14);

            g2.setStroke(new BasicStroke(seleccionado ? 3.5f : 1.5f));
            g2.setColor(seleccionado ? new Color(240, 200, 80) : (p.desbloqueado ? new Color(140, 125, 95) : new Color(75, 72, 82)));
            g2.drawRoundRect(card.x, card.y, card.width, card.height, 14, 14);

            int cx = card.x + card.width / 2;
            int cy = card.y + 85;
            g2.setColor(p.colorTema);
            g2.fillOval(cx - 42, cy - 42, 84, 84);
            g2.setColor(new Color(230, 200, 110));
            g2.setStroke(new BasicStroke(2f));
            g2.drawOval(cx - 42, cy - 42, 84, 84);

            g2.setColor(Color.WHITE);
            if (p.desbloqueado) {
                g2.fillRect(cx - 4, cy - 26, 8, 44);
                g2.fillRect(cx - 16, cy + 4, 32, 6);
            } else {
                g2.drawRect(cx - 12, cy - 2, 24, 20);
                g2.drawArc(cx - 8, cy - 14, 16, 20, 0, 180);
            }

            g2.setFont(new Font("Serif", Font.BOLD, 24));
            FontMetrics fmNom = g2.getFontMetrics();
            g2.setColor(p.desbloqueado ? Color.WHITE : new Color(130, 125, 135));
            g2.drawString(p.nombre, cx - fmNom.stringWidth(p.nombre) / 2, card.y + 170);

            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            FontMetrics fmSub = g2.getFontMetrics();
            g2.setColor(p.desbloqueado ? new Color(230, 190, 95) : new Color(110, 105, 115));
            g2.drawString(p.subtitulo, cx - fmSub.stringWidth(p.subtitulo) / 2, card.y + 200);

            g2.setFont(new Font("SansSerif", Font.PLAIN, 13));
            FontMetrics fmEst = g2.getFontMetrics();
            g2.setColor(new Color(195, 190, 180));
            g2.drawString(p.estadisticas, cx - fmEst.stringWidth(p.estadisticas) / 2, card.y + 235);

            if (seleccionado) {
                g2.setFont(new Font("SansSerif", Font.BOLD, 13));
                String sel = "★ SELECCIONADO ★";
                FontMetrics fmSel = g2.getFontMetrics();
                g2.setColor(new Color(110, 230, 130));
                g2.drawString(sel, cx - fmSel.stringWidth(sel) / 2, card.y + 288);
            }
        }

        dibujarBoton(g2, btnVolver, "VOLVER AL MENÚ", false);
    }

    private void dibujarBoton(Graphics2D g2, Rectangle rect, String texto, boolean destacado) {
        boolean hover = rect.contains(ratonPos);

        Color fondoBtn;
        if (destacado) {
            fondoBtn = hover ? new Color(175, 48, 42) : new Color(135, 34, 30);
        } else {
            fondoBtn = hover ? new Color(68, 60, 78) : new Color(42, 38, 50);
        }

        g2.setColor(fondoBtn);
        g2.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 12, 12);

        g2.setStroke(new BasicStroke(hover ? 3f : 2f));
        g2.setColor(hover ? new Color(250, 215, 105) : new Color(195, 160, 75));
        g2.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 12, 12);

        g2.setFont(new Font("Serif", Font.BOLD, 21));
        FontMetrics fm = g2.getFontMetrics();
        int tx = rect.x + (rect.width - fm.stringWidth(texto)) / 2;
        int ty = rect.y + (rect.height + fm.getAscent() - fm.getDescent()) / 2;

        g2.setColor(Color.WHITE);
        g2.drawString(texto, tx, ty);
    }

    @Override
    public void keyPressed(KeyEvent e) {
        if (MonitorRendimiento.esAtajoActivacion(e)) { // [DEV-ADMIN]
            if (!bloqueoAltEnye) { // [DEV-ADMIN]
                MonitorRendimiento.alternar(); // [DEV-ADMIN]
                bloqueoAltEnye = true; // [DEV-ADMIN]
                repaint(); // [DEV-ADMIN]
            } // [DEV-ADMIN]
        } // [DEV-ADMIN]
    }

    @Override
    public void keyTyped(KeyEvent e) {
        if (MonitorRendimiento.esAtajoActivacion(e)) { // [DEV-ADMIN]
            if (!bloqueoAltEnye) { // [DEV-ADMIN]
                MonitorRendimiento.alternar(); // [DEV-ADMIN]
                bloqueoAltEnye = true; // [DEV-ADMIN]
                repaint(); // [DEV-ADMIN]
            } // [DEV-ADMIN]
        } // [DEV-ADMIN]
    }

    @Override
    public void keyReleased(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_ALT || MonitorRendimiento.esTeclaEnye(e)) { // [DEV-ADMIN]
            bloqueoAltEnye = false; // [DEV-ADMIN]
        } // [DEV-ADMIN]
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        ratonPos = e.getPoint();
        boolean sobreInteractivo = false;

        if (pantallaActual == PantallaMenu.PRINCIPAL) {
            sobreInteractivo = btnJugar.contains(ratonPos) || btnPersonaje.contains(ratonPos) || btnSalir.contains(ratonPos);
            for (Rectangle rectGraf : botonesGraficos) {
                if (rectGraf.contains(ratonPos)) {
                    sobreInteractivo = true;
                    break;
                }
            }
            for (Rectangle rectFps : botonesFps) {
                if (rectFps.contains(ratonPos)) {
                    sobreInteractivo = true;
                    break;
                }
            }
        } else {
            if (btnVolver.contains(ratonPos)) sobreInteractivo = true;
            for (int i = 0; i < tarjetasPersonajes.size(); i++) {
                if (tarjetasPersonajes.get(i).contains(ratonPos) && personajes.get(i).desbloqueado) {
                    sobreInteractivo = true;
                }
            }
        }

        setCursor(Cursor.getPredefinedCursor(sobreInteractivo ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        repaint();
    }

    @Override
    public void mousePressed(MouseEvent e) {
        if (!SwingUtilities.isLeftMouseButton(e)) return;
        Point p = e.getPoint();

        if (pantallaActual == PantallaMenu.PRINCIPAL) {
            if (btnJugar.contains(p)) {
                activarAnimacion(false);
                Motor3D.setFpsObjetivoGlobal(fpsSeleccionado);
                alPulsarJugar.iniciar(personajes.get(indiceSeleccionado).id, calidadSeleccionada, fpsSeleccionado);
                return;
            } else if (btnPersonaje.contains(p)) {
                pantallaActual = PantallaMenu.SELECCION_PERSONAJE;
                repaint();
                return;
            } else if (btnSalir.contains(p)) {
                System.exit(0);
            }

            for (int i = 0; i < botonesGraficos.length; i++) {
                if (botonesGraficos[i].contains(p)) {
                    calidadSeleccionada = opcionesGraficos[i];
                    repaint();
                    return;
                }
            }

            for (int i = 0; i < botonesFps.length; i++) {
                if (botonesFps[i].contains(p)) {
                    fpsSeleccionado = opcionesFps[i];
                    Motor3D.setFpsObjetivoGlobal(fpsSeleccionado);
                    repaint();
                    return;
                }
            }
        } else if (pantallaActual == PantallaMenu.SELECCION_PERSONAJE) {
            if (btnVolver.contains(p)) {
                pantallaActual = PantallaMenu.PRINCIPAL;
                repaint();
            } else {
                for (int i = 0; i < tarjetasPersonajes.size(); i++) {
                    if (tarjetasPersonajes.get(i).contains(p) && personajes.get(i).desbloqueado) {
                        indiceSeleccionado = i;
                        repaint();
                        break;
                    }
                }
            }
        }
    }

    @Override public void mouseDragged(MouseEvent e) { mouseMoved(e); }
    @Override public void mouseClicked(MouseEvent e) {}
    @Override public void mouseReleased(MouseEvent e) {}
    @Override public void mouseEntered(MouseEvent e) {}
    @Override public void mouseExited(MouseEvent e) {}
}