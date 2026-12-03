package enemigos.ogropesado;

import enemigos.Enemigo;
import entidades.Entidad;
import entidades.Personaje;
import java.util.List;

public class OgroPesado extends Enemigo {

    public static final int OLEADA_APARICION = 7;
    public static final int MAX_BASE_EN_ARENA = 1;
    public static final int INCREMENTO_OLEADA_15 = 2;

    public enum EstadoMiniboss {
        PERSIGUIENDO,
        PREP_TAJO,
        EJECUTANDO_TAJO,
        PREP_APLASTAMIENTO,
        PREP_EMBESTIDA,
        EMBESTIDA,
        ATURDIDO
    }

    private EstadoMiniboss estado = EstadoMiniboss.PERSIGUIENDO;
    private double tiempoEstado = 0.0;
    private double duracionEstado = 0.0;

    // Cooldowns de habilidades especiales
    private double cdAplastamiento = 4.5;
    private double cdEmbestida = 6.5;

    // Fase 2 (Furia bajo 50% de vida)
    private boolean enfurecido = false;
    private boolean eventoEnfurecer = false;

    // Variables de embestida y empujón
    private double dirEmbX = 0.0;
    private double dirEmbZ = 0.0;
    private boolean impactoAplicado = false;
    private double empujePendienteX = 0.0;
    private double empujePendienteZ = 0.0;

    // Eventos visuales y sonoros para Motor3D
    private boolean eventoGolpeTajo = false;
    private boolean eventoAplastamiento = false;
    private boolean eventoChoqueMuro = false;
    private String avisoAtaqueHUD = "";

    public static final double RADIO_APLASTAMIENTO = 4.2;

    public OgroPesado(double x, double z) {
        // 500 vida, 1.75 velocidad base, 0.88 radio, 55 daño, 90 crítico, 2% prob, 2.75 rango, 2.2s cooldown
        super("Ogro Pesado", x, z, 500, 1.75, 0.88, 55, 90, 2.0, 2.75, 2.2);
    }

    public static int getMaxEnArena(int oleada) {
        if (oleada < OLEADA_APARICION || oleada % 2 == 0) {
            return 0;
        }
        return (oleada >= 15) ? (MAX_BASE_EN_ARENA + INCREMENTO_OLEADA_15) : MAX_BASE_EN_ARENA;
    }

    @Override
    public void recibirDanio(int cantidad) {
        if (cantidad <= 0) return;

        int danioFinal = cantidad;
        // Armadura pesada: reduce 20% cortes ligeros (respeta el 1 de daño/seg divino y golpes pesados >= 100)
        if (cantidad > 1 && cantidad < 100) {
            danioFinal = Math.max(1, (int) Math.round(cantidad * 0.80));
        }

        super.recibirDanio(danioFinal);

        // Un Ataque Pesado del Caballero (>= 100) interrumpe sus preparaciones y lo aturde
        if (estaVivo() && cantidad >= 100 &&
                (estado == EstadoMiniboss.PREP_APLASTAMIENTO ||
                 estado == EstadoMiniboss.PREP_EMBESTIDA ||
                 estado == EstadoMiniboss.EMBESTIDA)) {
            cambiarEstado(EstadoMiniboss.ATURDIDO, 0.95);
            avisoAtaqueHUD = "¡POSTURA ROTA!";
        }

        // Activar Fase 2 al caer al 50% de vida (250 HP)
        if (estaVivo() && !enfurecido && vidaActual <= vidaMaxima / 2) {
            enfurecido = true;
            eventoEnfurecer = true;
            this.velocidadMovimiento = 2.30;
            this.probabilidadCritico = 5.0;
            this.cooldownAtaque = 1.65;
            cdAplastamiento = Math.min(cdAplastamiento, 1.5);
            avisoAtaqueHUD = "¡FURIA DEL COLOSO!";
        }
    }

    @Override
    public void actualizarIA(Personaje objetivo, List<Entidad> otrosEnemigos, double dt) {
        tiempoIdle += dt;

        if (temporizadorAtaque > 0) temporizadorAtaque = Math.max(0, temporizadorAtaque - dt);
        if (cdAplastamiento > 0) cdAplastamiento = Math.max(0, cdAplastamiento - dt);
        if (cdEmbestida > 0) cdEmbestida = Math.max(0, cdEmbestida - dt);
        if (tiempoFlashDanio > 0) tiempoFlashDanio = Math.max(0, tiempoFlashDanio - dt);

        if (objetivo == null || !objetivo.estaVivo() || !this.estaVivo()) {
            velocidadVisual = Math.max(0.0, velocidadVisual - dt * 6.0);
            return;
        }

        double dx = objetivo.x - this.x;
        double dz = objetivo.z - this.z;
        double distancia = Math.hypot(dx, dz);
        double anguloObjetivo = Math.atan2(dx, dz);

        switch (estado) {
            case PERSIGUIENDO: {
                avisoAtaqueHUD = "";
                rotarSuavementeHacia(anguloObjetivo, (enfurecido ? 5.2 : 4.0) * dt);

                // Decisión 1: Embestida con hombrera si el jugador está a media-larga distancia
                if (cdEmbestida <= 0 && distancia >= 5.5 && distancia <= 13.5) {
                    dirEmbX = dx / distancia;
                    dirEmbZ = dz / distancia;
                    rotacionY = anguloObjetivo;
                    cambiarEstado(EstadoMiniboss.PREP_EMBESTIDA, enfurecido ? 0.68 : 0.85);
                    avisoAtaqueHUD = "¡PREPARA EMBESTIDA!";
                    return;
                }

                // Decisión 2: Aplastamiento Sísmico en área si está cerca
                if (cdAplastamiento <= 0 && distancia <= 4.3) {
                    cambiarEstado(EstadoMiniboss.PREP_APLASTAMIENTO, enfurecido ? 0.82 : 1.0);
                    avisoAtaqueHUD = "¡APLASTAMIENTO SÍSMICO!";
                    return;
                }

                // Decisión 3: Tajo horizontal cuerpo a cuerpo
                if (distancia <= rangoAtaque && temporizadorAtaque <= 0) {
                    cambiarEstado(EstadoMiniboss.PREP_TAJO, enfurecido ? 0.42 : 0.55);
                    return;
                }

                // Movimiento lento de avance con separación de aliados
                if (distancia > rangoAtaque * 0.88) {
                    double sepX = 0.0, sepZ = 0.0;
                    for (Entidad otro : otrosEnemigos) {
                        if (otro != this && otro instanceof Enemigo && ((Enemigo) otro).estaVivo()) {
                            double odx = this.x - otro.x;
                            double odz = this.z - otro.z;
                            double distOtro = Math.hypot(odx, odz);
                            double minSep = this.radioColision + otro.radioColision + 0.3;
                            if (distOtro > 0.001 && distOtro < minSep) {
                                double fuerza = (minSep - distOtro) / minSep;
                                sepX += (odx / distOtro) * fuerza * 2.0;
                                sepZ += (odz / distOtro) * fuerza * 2.0;
                            }
                        }
                    }

                    double dirX = (dx / distancia) + sepX;
                    double dirZ = (dz / distancia) + sepZ;
                    double norm = Math.hypot(dirX, dirZ);
                    if (norm > 0) {
                        this.x += (dirX / norm) * velocidadMovimiento * dt;
                        this.z += (dirZ / norm) * velocidadMovimiento * dt;
                    }
                    cicloCaminata += dt * (velocidadMovimiento * 2.5);
                    velocidadVisual = Math.min(1.0, velocidadVisual + dt * 5.0);
                } else {
                    velocidadVisual = Math.max(0.0, velocidadVisual - dt * 6.0);
                }
                break;
            }

            case PREP_TAJO: {
                velocidadVisual = Math.max(0.0, velocidadVisual - dt * 8.0);
                rotarSuavementeHacia(anguloObjetivo, 4.5 * dt);
                tiempoEstado += dt;
                if (tiempoEstado >= duracionEstado) {
                    cambiarEstado(EstadoMiniboss.EJECUTANDO_TAJO, 0.34);
                }
                break;
            }

            case EJECUTANDO_TAJO: {
                velocidadVisual = 0.0;
                tiempoEstado += dt;
                if (!impactoAplicado && tiempoEstado >= duracionEstado * 0.35) {
                    impactoAplicado = true;
                    eventoGolpeTajo = true;
                    // Verifica distancia y cono frontal de 120 grados
                    double angHaciaObj = Math.atan2(objetivo.x - this.x, objetivo.z - this.z);
                    double diffAng = Math.abs(Math.atan2(Math.sin(angHaciaObj - rotacionY), Math.cos(angHaciaObj - rotacionY)));
                    if (distancia <= rangoAtaque + 0.45 && diffAng <= Math.PI / 3.0) {
                        ejecutarAtaque(objetivo);
                    }
                }
                if (tiempoEstado >= duracionEstado) {
                    temporizadorAtaque = cooldownAtaque;
                    cambiarEstado(EstadoMiniboss.PERSIGUIENDO, 0.0);
                }
                break;
            }

            case PREP_APLASTAMIENTO: {
                velocidadVisual = 0.0;
                rotarSuavementeHacia(anguloObjetivo, 2.5 * dt);
                tiempoEstado += dt;
                if (tiempoEstado >= duracionEstado) {
                    eventoAplastamiento = true;
                    cdAplastamiento = enfurecido ? 5.2 : 7.0;
                    temporizadorAtaque = 1.1;

                    if (distancia <= RADIO_APLASTAMIENTO) {
                        int danioArea = enfurecido ? 48 : 40;
                        objetivo.recibirDanio(danioArea);
                        if (distancia > 0.05) {
                            empujePendienteX = (dx / distancia) * 2.4;
                            empujePendienteZ = (dz / distancia) * 2.4;
                        }
                    }
                    cambiarEstado(EstadoMiniboss.ATURDIDO, 0.55);
                    avisoAtaqueHUD = "";
                }
                break;
            }

            case PREP_EMBESTIDA: {
                velocidadVisual = 0.0;
                // Fija dirección ligeramente al inicio y luego bloquea trayectoria
                if (tiempoEstado < duracionEstado * 0.65) {
                    rotarSuavementeHacia(anguloObjetivo, 6.0 * dt);
                    dirEmbX = Math.sin(rotacionY);
                    dirEmbZ = Math.cos(rotacionY);
                }
                tiempoEstado += dt;
                if (tiempoEstado >= duracionEstado) {
                    cambiarEstado(EstadoMiniboss.EMBESTIDA, 0.90);
                    avisoAtaqueHUD = "¡EMBESTIDA EN CURSO!";
                }
                break;
            }

            case EMBESTIDA: {
                double velCarga = enfurecido ? 11.2 : 9.6;
                this.x += dirEmbX * velCarga * dt;
                this.z += dirEmbZ * velCarga * dt;
                cicloCaminata += dt * 16.0;
                velocidadVisual = 1.0;
                tiempoEstado += dt;

                // Impacto directo con la hombrera de pinchos al Caballero
                if (!impactoAplicado && distancia <= this.radioColision + 0.95) {
                    impactoAplicado = true;
                    int danioEmb = enfurecido ? 52 : 45;
                    objetivo.recibirDanio(danioEmb);
                    empujePendienteX = dirEmbX * 3.4;
                    empujePendienteZ = dirEmbZ * 3.4;
                    cdEmbestida = enfurecido ? 6.8 : 9.0;
                    cambiarEstado(EstadoMiniboss.ATURDIDO, 0.65);
                    avisoAtaqueHUD = "";
                    return;
                }

                if (tiempoEstado >= duracionEstado) {
                    cdEmbestida = enfurecido ? 6.8 : 9.0;
                    cambiarEstado(EstadoMiniboss.ATURDIDO, 0.75);
                    avisoAtaqueHUD = "";
                }
                break;
            }

            case ATURDIDO: {
                velocidadVisual = 0.0;
                tiempoEstado += dt;
                if (tiempoEstado >= duracionEstado) {
                    avisoAtaqueHUD = "";
                    cambiarEstado(EstadoMiniboss.PERSIGUIENDO, 0.0);
                }
                break;
            }
        }
    }

    private void cambiarEstado(EstadoMiniboss nuevo, double duracion) {
        this.estado = nuevo;
        this.tiempoEstado = 0.0;
        this.duracionEstado = duracion;
        this.impactoAplicado = false;
    }

    // Notifica si chocó contra el muro del coliseo durante la embestida
    public void notificarChoqueMuro() {
        if (estado == EstadoMiniboss.EMBESTIDA) {
            cdEmbestida = enfurecido ? 6.8 : 9.0;
            eventoChoqueMuro = true;
            avisoAtaqueHUD = "¡ATURDIDO!";
            cambiarEstado(EstadoMiniboss.ATURDIDO, 0.95);
        }
    }

    public double[] consumirEmpujeJugador() {
        if (empujePendienteX == 0.0 && empujePendienteZ == 0.0) return null;
        double[] res = new double[]{empujePendienteX, empujePendienteZ};
        empujePendienteX = 0.0;
        empujePendienteZ = 0.0;
        return res;
    }

    public boolean consumirEventoGolpeTajo() {
        boolean v = eventoGolpeTajo;
        eventoGolpeTajo = false;
        return v;
    }

    public boolean consumirEventoAplastamiento() {
        boolean v = eventoAplastamiento;
        eventoAplastamiento = false;
        return v;
    }

    public boolean consumirEventoChoqueMuro() {
        boolean v = eventoChoqueMuro;
        eventoChoqueMuro = false;
        return v;
    }

    public boolean consumirEventoEnfurecer() {
        boolean v = eventoEnfurecer;
        eventoEnfurecer = false;
        return v;
    }

    public EstadoMiniboss getEstado() { return estado; }
    public double getProgresoEstado() {
        return (duracionEstado > 0) ? Math.min(1.0, tiempoEstado / duracionEstado) : 0.0;
    }
    public boolean isEnfurecido() { return enfurecido; }
    public String getAvisoAtaqueHUD() { return avisoAtaqueHUD; }
}