package motor;

import entidades.Entidad;
import entidades.Personaje;
import escenario.Coliseo;

import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.List;

public interface ControladorPersonaje {
    Personaje getPersonaje();
    void reiniciar(double x, double z);
    void actualizar(boolean[] teclas, double camYaw, Coliseo coliseo, double dt);
    void actualizarPostEnemigos(List<Entidad> enemigos, double dt);
    void registrarBajaEnemigo();
    int curarFinOleada(double porcentaje);
    void construirModelo3D(List<Motor3D.Poligono3D> lista);
    void dibujarHUD(Graphics2D g2, int ancho, int alto, boolean miradaFijaCamara);
    void procesarKeyPressed(KeyEvent e, boolean[] teclas, List<Entidad> enemigos);
    void procesarKeyReleased(KeyEvent e);
    void procesarKeyTyped(KeyEvent e);
    void procesarMousePressed(MouseEvent e);
    void procesarMouseReleased(MouseEvent e, List<Entidad> enemigos);
}