package entidades;

import java.util.List;

public abstract class Personaje extends Entidad {
    protected String nombre;
    protected int vidaMaxima;
    protected int vidaActual;
    protected double resistenciaMaxima;
    protected double resistenciaActual;
    protected double velocidadMovimiento;
    protected boolean estaAtacando = false;

    public Personaje(String nombre, double x, double z, int vidaMax, double resMax, double velocidad) {
        super(x, 0, z, 0.6);
        this.nombre = nombre;
        this.vidaMaxima = vidaMax;
        this.vidaActual = vidaMax;
        this.resistenciaMaxima = resMax;
        this.resistenciaActual = resMax;
        this.velocidadMovimiento = velocidad;
    }

    // Cálculo de probabilidad de crítico (3.14%)
    protected int calcularDanio(int danioBase) {
        if (Math.random() * 100.0 < 3.14) {
            System.out.println("¡GOLPE CRÍTICO!");
            return danioBase * 2;
        }
        return danioBase;
    }

    public void recibirDanio(int cantidad) {
        this.vidaActual = Math.max(0, this.vidaActual - cantidad);
    }
    
    public int curarPorcentaje(double porcentaje) {
        if (!estaVivo()) return 0;
        int cantidad = (int) Math.round(vidaMaxima * porcentaje);
        int vidaAntes = vidaActual;
        vidaActual = Math.min(vidaMaxima, vidaActual + cantidad);
        return vidaActual - vidaAntes;
    }

    public boolean estaVivo() {
        return vidaActual > 0;
    }

    // Getters para la interfaz (HUD)
    public int getVidaActual() { return vidaActual; }
    public int getVidaMaxima() { return vidaMaxima; }
    public double getResistenciaActual() { return resistenciaActual; }
    public double getResistenciaMaxima() { return resistenciaMaxima; }

    public abstract void ataquePrincipalPresionado();
    public abstract void ataquePrincipalSoltado(List<Entidad> enemigos);
    public abstract void habilidadEspecial(List<Entidad> enemigos);
}