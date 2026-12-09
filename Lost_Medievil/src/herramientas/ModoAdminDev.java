package herramientas;

import enemigos.Enemigo;
import entidades.Entidad;
import personajes.caballero.Caballero;

import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HERRAMIENTA DE DESARROLLO (Temporal).
 * Tecla [Ñ]: Activa/desactiva el Modo Admin (Inmortalidad + 777 de daño).
 * Para eliminarla del proyecto: borra esta clase y las líneas marcadas con // [DEV-ADMIN] en Motor3D.java.
 */
public final class ModoAdminDev {

    private static final int DANIO_ADMIN = 777;

    private static boolean activo = false;
    private static boolean teclaEnieBloqueada = false;

    private ModoAdminDev() {}

    public static boolean isActivo() {
        return activo;
    }

    private static boolean esTeclaEnie(KeyEvent e) {
        char c = e.getKeyChar();
        if (c == 'ñ' || c == 'Ñ') {
            return true;
        }
        int ext = e.getExtendedKeyCode();
        return ext != KeyEvent.VK_UNDEFINED && ext == KeyEvent.getExtendedKeyCodeForChar('ñ');
    }

    public static void procesarKeyPressed(KeyEvent e, Caballero caballero) {
        if (esTeclaEnie(e) && !teclaEnieBloqueada) {
            teclaEnieBloqueada = true;
            alternarModo(caballero);
        }
    }

    public static void procesarKeyTyped(KeyEvent e, Caballero caballero) {
        if (esTeclaEnie(e) && !teclaEnieBloqueada) {
            teclaEnieBloqueada = true;
            alternarModo(caballero);
        }
    }

    public static void procesarKeyReleased(KeyEvent e) {
        if (esTeclaEnie(e) || e.getKeyCode() == KeyEvent.VK_UNDEFINED || e.getKeyCode() == KeyEvent.VK_DEAD_TILDE) {
            teclaEnieBloqueada = false;
        }
    }

    private static void alternarModo(Caballero caballero) {
        activo = !activo;
        if (activo && caballero != null && caballero.estaVivo()) {
            caballero.curarPorcentaje(1.0);
        }
        System.out.println("[DEV] Modo Admin: " + (activo ? "ACTIVADO (Inmortal | 777 daño)" : "DESACTIVADO"));
    }

    /**
     * Mantiene al personaje inmortal restaurando su salud al máximo en cada fotograma.
     */
    public static void mantenerInmortalidad(Caballero caballero) {
        if (activo && caballero != null && caballero.estaVivo()) {
            if (caballero.getVidaActual() < caballero.getVidaMaxima()) {
                caballero.curarPorcentaje(1.0);
            }
        }
    }

    /**
     * Envuelve cualquier ataque del jugador para que inflija exactamente 777 de daño a los enemigos golpeados.
     */
    public static void ejecutarConDanioAdmin(List<Entidad> enemigos, Runnable accionAtaque) {
        if (!activo) {
            accionAtaque.run();
            return;
        }

        Map<Enemigo, Integer> vidaAntes = new HashMap<>();
        for (Entidad e : enemigos) {
            if (e instanceof Enemigo && ((Enemigo) e).estaVivo()) {
                Enemigo en = (Enemigo) e;
                vidaAntes.put(en, en.getVidaActual());
            }
        }

        accionAtaque.run();

        for (Map.Entry<Enemigo, Integer> entry : vidaAntes.entrySet()) {
            Enemigo en = entry.getKey();
            int hpPrevio = entry.getValue();
            int danioRealizado = hpPrevio - en.getVidaActual();

            if (danioRealizado > 0 && en.estaVivo()) {
                int danioRestante = DANIO_ADMIN - danioRealizado;
                if (danioRestante > 0) {
                    en.recibirDanio(danioRestante);
                }
            }
        }
    }

    /**
     * Muestra un aviso discreto en el HUD cuando el modo desarrollo está activo.
     */
    public static void dibujarIndicadorHUD(Graphics2D g2, int anchoPantalla) {
        if (!activo) return;

        String texto = "[DEV] MODO ADMIN ACTIVO  |  INMORTAL  |  DAÑO: 777  [Ñ]";
        g2.setFont(new Font("Monospaced", Font.BOLD, 13));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(texto);
        int x = anchoPantalla / 2 - w / 2;
        int y = 16;

        g2.setColor(new Color(145, 25, 165, 210));
        g2.fillRoundRect(x - 12, y - 14, w + 24, 22, 8, 8);
        g2.setColor(new Color(255, 235, 120));
        g2.drawRoundRect(x - 12, y - 14, w + 24, 22, 8, 8);
        g2.drawString(texto, x, y + 2);
    }
}