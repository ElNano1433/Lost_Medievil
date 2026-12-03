package enemigos;

import entidades.Entidad;
import entidades.Personaje;
import java.util.List;

public abstract class Enemigo extends Personaje {

    protected int danioBase;
    protected int danioCritico;
    protected double probabilidadCritico; // En porcentaje (ej. 1.0 = 1%)
    protected double rangoAtaque;
    protected double cooldownAtaque;
    protected double temporizadorAtaque = 0.0;

    // Variables de animación y feedback visual
    protected double cicloCaminata = 0.0;
    protected double tiempoIdle = 0.0;
    protected double velocidadVisual = 0.0;
    protected double tiempoAnimacionAtaque = 0.0;
    protected double duracionAnimacionAtaque = 0.35;
    protected double tiempoFlashDanio = 0.0;

    public Enemigo(String nombre, double x, double z, int vidaMax, double velocidad,
                   double radioColision, int danioBase, int danioCritico,
                   double probabilidadCritico, double rangoAtaque, double cooldownAtaque) {
        super(nombre, x, z, vidaMax, 0.0, velocidad);
        this.radioColision = radioColision;
        this.danioBase = danioBase;
        this.danioCritico = danioCritico;
        this.probabilidadCritico = probabilidadCritico;
        this.rangoAtaque = rangoAtaque;
        this.cooldownAtaque = cooldownAtaque;
    }

    @Override
    public void recibirDanio(int cantidad) {
        super.recibirDanio(cantidad);
        this.tiempoFlashDanio = 0.18; // Destello visual al recibir impacto
    }

    public void actualizarIA(Personaje objetivo, List<Entidad> otrosEnemigos, double dt) {
        tiempoIdle += dt;

        if (temporizadorAtaque > 0) {
            temporizadorAtaque -= dt;
        }
        if (tiempoFlashDanio > 0) {
            tiempoFlashDanio = Math.max(0, tiempoFlashDanio - dt);
        }
        if (tiempoAnimacionAtaque > 0) {
            tiempoAnimacionAtaque = Math.max(0, tiempoAnimacionAtaque - dt);
        }

        if (objetivo == null || !objetivo.estaVivo() || !this.estaVivo()) {
            velocidadVisual = Math.max(0.0, velocidadVisual - dt * 8.0);
            return;
        }

        double dx = objetivo.x - this.x;
        double dz = objetivo.z - this.z;
        double distancia = Math.hypot(dx, dz);

        // Mirar siempre hacia el objetivo
        double anguloObjetivo = Math.atan2(dx, dz);
        rotarSuavementeHacia(anguloObjetivo, 10.0 * dt);

        // Separación suave respecto a otros enemigos para que rodeen al jugador sin solaparse
        double sepX = 0.0, sepZ = 0.0;
        for (Entidad otro : otrosEnemigos) {
            if (otro != this && otro instanceof Enemigo && ((Enemigo) otro).estaVivo()) {
                double odx = this.x - otro.x;
                double odz = this.z - otro.z;
                double distOtro = Math.hypot(odx, odz);
                double minSep = this.radioColision + otro.radioColision + 0.25;
                if (distOtro > 0.001 && distOtro < minSep) {
                    double fuerza = (minSep - distOtro) / minSep;
                    sepX += (odx / distOtro) * fuerza * 2.5;
                    sepZ += (odz / distOtro) * fuerza * 2.5;
                }
            }
        }

        if (distancia > rangoAtaque) {
            // Perseguir al caballero
            double dirX = (dx / distancia) + sepX;
            double dirZ = (dz / distancia) + sepZ;
            double norm = Math.hypot(dirX, dirZ);
            if (norm > 0) {
                this.x += (dirX / norm) * velocidadMovimiento * dt;
                this.z += (dirZ / norm) * velocidadMovimiento * dt;
            }
            cicloCaminata += dt * (velocidadMovimiento * 2.2);
            velocidadVisual = Math.min(1.0, velocidadVisual + dt * 8.0);
        } else {
            // En rango de ataque: aplicar solo separación leve y atacar si el cooldown terminó
            this.x += sepX * 0.4 * dt;
            this.z += sepZ * 0.4 * dt;
            velocidadVisual = Math.max(0.0, velocidadVisual - dt * 8.0);

            if (temporizadorAtaque <= 0) {
                ejecutarAtaque(objetivo);
                temporizadorAtaque = cooldownAtaque;
                tiempoAnimacionAtaque = duracionAnimacionAtaque;
            }
        }
    }

    protected void ejecutarAtaque(Personaje objetivo) {
        int danio = danioBase;
        if (Math.random() * 100.0 < probabilidadCritico) {
            danio = danioCritico;
            System.out.println("¡" + nombre + " asesta un golpe crítico de " + danio + "!");
        }
        objetivo.recibirDanio(danio);
    }

    protected void rotarSuavementeHacia(double anguloObjetivo, double paso) {
        double diff = Math.atan2(Math.sin(anguloObjetivo - rotacionY), Math.cos(anguloObjetivo - rotacionY));
        if (Math.abs(diff) <= paso) {
            rotacionY = anguloObjetivo;
        } else {
            rotacionY += Math.signum(diff) * paso;
        }
    }

    @Override public void actualizar(double deltaTiempo) {}
    @Override public void ataquePrincipalPresionado() {}
    @Override public void ataquePrincipalSoltado(List<Entidad> enemigos) {}
    @Override public void habilidadEspecial(List<Entidad> enemigos) {}

    // Getters para el renderizado 3D
    public double getCicloCaminata() { return cicloCaminata; }
    public double getTiempoIdle() { return tiempoIdle; }
    public double getVelocidadVisual() { return velocidadVisual; }
    public boolean estaRecibiendoDanio() { return tiempoFlashDanio > 0; }
    public double getProgresoAtaque() {
        return (tiempoAnimacionAtaque > 0) ? 1.0 - (tiempoAnimacionAtaque / duracionAnimacionAtaque) : 0.0;
    }
}