package personajes.arquera;

import entidades.Entidad;
import entidades.Personaje;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class Arquera extends Personaje {

    public enum TipoAnimacion {
        NINGUNA, DISPARO_RAPIDO, DISPARO_TENSADO, LLUVIA_FLECHAS, VOLTERETA
    }

    public static class Flecha3D {
        public double x, y, z;
        public double vx, vz;
        public double rotacionY;
        public double vida;
        public int danio;
        public boolean tensada;
        public boolean perforante;
        public final List<Entidad> golpeados = new ArrayList<>();

        public Flecha3D(double x, double y, double z, double dirX, double dirZ, double velocidad,
                        int danio, boolean tensada, boolean perforante) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = dirX * velocidad;
            this.vz = dirZ * velocidad;
            this.rotacionY = Math.atan2(dirX, dirZ);
            this.vida = 1.6;
            this.danio = danio;
            this.tensada = tensada;
            this.perforante = perforante;
        }
    }

    private final List<Flecha3D> flechasActivas = new ArrayList<>();

    // Tenso del arco
    private boolean botonAtaquePresionado = false;
    private boolean cargandoDisparo = false;
    private double tiempoCarga = 0.0;
    private static final double TIEMPO_CARGA_TENSADO = 0.55;

    // Evasión (Voltereta con [Q])
    private double tiempoInvulnerable = 0.0;
    private double dashVx = 0.0;
    private double dashVz = 0.0;
    private double tiempoDash = 0.0;

    // Habilidad definitiva: Ojo de Halcón ([E])
    private int bajasParaEspecial = 5;
    private int bajasEspecialActuales = 0;
    private boolean ojoHalconActivo = false;
    private double tiempoOjoHalcon = 0.0;
    private static final double DURACION_OJO_HALCON = 20.0;

    // Eventos visuales para Motor3DArquera
    private boolean eventoDisparo = false;
    private boolean eventoLluviaFlechas = false;
    private double lluviaX = 0.0, lluviaZ = 0.0;
    private boolean eventoVoltereta = false;
    private boolean eventoActivacionEspecial = false;

    // Animación y HUD
    private double cicloCaminata = 0.0;
    private double tiempoIdle = 0.0;
    private double velocidadVisual = 0.0;
    private TipoAnimacion animacionActual = TipoAnimacion.NINGUNA;
    private double tiempoAnimacion = 0.0;
    private double duracionAnimacion = 0.3;
    private String mensajeHUD = "";
    private double tiempoMensajeHUD = 0.0;

    public Arquera(double x, double z) {
        // Vida: 150 | Resistencia: 120 | Velocidad: 6.4 (ágil a distancia)
        super("Arquera", x, z, 150, 120.0, 6.4);
    }

    public int curarPorcentaje(double porcentaje) {
        if (!estaVivo()) return 0;
        int cantidad = (int) Math.round(vidaMaxima * porcentaje);
        int vidaAntes = vidaActual;
        vidaActual = Math.min(vidaMaxima, vidaActual + cantidad);
        return vidaActual - vidaAntes;
    }

    public void registrarBajaEnemigo() {
        if (!ojoHalconActivo && bajasEspecialActuales < bajasParaEspecial) {
            bajasEspecialActuales++;
            if (bajasEspecialActuales >= bajasParaEspecial) {
                mostrarMensaje("¡OJO DE HALCÓN LISTO! Pulsa [E]");
            }
        }
    }

    public void activarOjoHalcon() {
        if (!estaVivo() || ojoHalconActivo) return;
        if (bajasEspecialActuales < bajasParaEspecial) {
            mostrarMensaje("Ojo de Halcón: " + bajasEspecialActuales + "/" + bajasParaEspecial + " bajas");
            return;
        }
        ojoHalconActivo = true;
        tiempoOjoHalcon = DURACION_OJO_HALCON;
        eventoActivacionEspecial = true;
        bajasEspecialActuales = 0;
        bajasParaEspecial += 3;
        resistenciaActual = resistenciaMaxima;
        mostrarMensaje("¡OJO DE HALCÓN ACTIVADO! (20s)");
    }

    public void activarVoltereta(double avance, double lateral, double camYaw) {
        if (!estaVivo() || tiempoDash > 0) return;
        if (resistenciaActual < 25.0) {
            mostrarMensaje("Sin resistencia para voltereta");
            return;
        }
        resistenciaActual -= 25.0;
        cargandoDisparo = false;
        tiempoCarga = 0.0;

        double dirX, dirZ;
        if (Math.abs(avance) > 0.01 || Math.abs(lateral) > 0.01) {
            double moveX = Math.sin(camYaw) * avance + Math.cos(camYaw) * lateral;
            double moveZ = Math.cos(camYaw) * avance - Math.sin(camYaw) * lateral;
            double norm = Math.hypot(moveX, moveZ);
            dirX = moveX / norm;
            dirZ = moveZ / norm;
        } else {
            // Voltereta evasiva hacia atrás
            dirX = -Math.sin(rotacionY);
            dirZ = -Math.cos(rotacionY);
        }

        dashVx = dirX * 15.5;
        dashVz = dirZ * 15.5;
        tiempoDash = 0.24;
        tiempoInvulnerable = 0.35;
        eventoVoltereta = true;
        iniciarAnimacion(TipoAnimacion.VOLTERETA, 0.28);
    }

    public void mover(double avance, double lateral, double camYaw, double deltaTiempo) {
        if (!estaVivo() || tiempoDash > 0) return;

        double moveX = Math.sin(camYaw) * avance + Math.cos(camYaw) * lateral;
        double moveZ = Math.cos(camYaw) * avance - Math.sin(camYaw) * lateral;
        double longitud = Math.hypot(moveX, moveZ);

        if (longitud > 0.001) {
            moveX /= longitud;
            moveZ /= longitud;

            // Al tensar el arco se mueve más despacio, pero no cancela el disparo
            double factorVel = cargandoDisparo ? 0.58 : 1.0;
            this.x += moveX * velocidadMovimiento * factorVel * deltaTiempo;
            this.z += moveZ * velocidadMovimiento * factorVel * deltaTiempo;

            double anguloObjetivo = Math.atan2(moveX, moveZ);
            rotarSuavementeHacia(anguloObjetivo, 14.0 * deltaTiempo);

            cicloCaminata += deltaTiempo * velocidadMovimiento * factorVel * 2.3;
            velocidadVisual = Math.min(1.0, velocidadVisual + deltaTiempo * 9.0);
        } else {
            velocidadVisual = Math.max(0.0, velocidadVisual - deltaTiempo * 9.0);
        }
    }

    private void rotarSuavementeHacia(double anguloObjetivo, double paso) {
        double diff = Math.atan2(Math.sin(anguloObjetivo - rotacionY), Math.cos(anguloObjetivo - rotacionY));
        if (Math.abs(diff) <= paso) {
            rotacionY = anguloObjetivo;
        } else {
            rotacionY += Math.signum(diff) * paso;
        }
    }

    @Override
    public void recibirDanio(int cantidad) {
        if (tiempoInvulnerable > 0) return;
        super.recibirDanio(cantidad);
    }

    @Override
    public void actualizar(double dt) {
        tiempoIdle += dt;

        if (tiempoMensajeHUD > 0) {
            tiempoMensajeHUD = Math.max(0, tiempoMensajeHUD - dt);
            if (tiempoMensajeHUD == 0) mensajeHUD = "";
        }

        if (tiempoInvulnerable > 0) tiempoInvulnerable = Math.max(0, tiempoInvulnerable - dt);

        if (tiempoDash > 0) {
            this.x += dashVx * dt;
            this.z += dashVz * dt;
            tiempoDash = Math.max(0, tiempoDash - dt);
        }

        if (ojoHalconActivo) {
            tiempoOjoHalcon -= dt;
            if (tiempoOjoHalcon <= 0) {
                ojoHalconActivo = false;
                tiempoOjoHalcon = 0;
                mostrarMensaje("Ojo de Halcón terminado (Próx.: " + bajasParaEspecial + " bajas)");
            }
        }

        if (cargandoDisparo) {
            double velCarga = ojoHalconActivo ? 1.8 : 1.0;
            tiempoCarga += dt * velCarga;
        } else if (!ojoHalconActivo) {
            resistenciaActual = Math.min(resistenciaMaxima, resistenciaActual + 18.0 * dt);
        } else {
            resistenciaActual = Math.min(resistenciaMaxima, resistenciaActual + 32.0 * dt);
        }

        if (animacionActual != TipoAnimacion.NINGUNA) {
            tiempoAnimacion += dt;
            if (tiempoAnimacion >= duracionAnimacion) {
                animacionActual = TipoAnimacion.NINGUNA;
                tiempoAnimacion = 0.0;
            }
        }
    }

    public void actualizarProyectiles(List<Entidad> enemigos, double radioArena, double dt) {
        Iterator<Flecha3D> it = flechasActivas.iterator();
        while (it.hasNext()) {
            Flecha3D f = it.next();
            f.x += f.vx * dt;
            f.z += f.vz * dt;
            f.vida -= dt;

            if (f.vida <= 0 || Math.hypot(f.x, f.z) >= radioArena - 0.3) {
                it.remove();
                continue;
            }

            boolean impactoUnico = false;
            for (Entidad e : enemigos) {
                if (!(e instanceof Personaje) || !((Personaje) e).estaVivo()) continue;
                if (f.golpeados.contains(e)) continue;

                double dist = Math.hypot(f.x - e.x, f.z - e.z);
                if (dist <= e.radioColision + 0.32) {
                    ((Personaje) e).recibirDanio(f.danio);
                    f.golpeados.add(e);
                    if (!f.perforante) {
                        impactoUnico = true;
                        break;
                    }
                }
            }

            if (impactoUnico) {
                it.remove();
            }
        }
    }

    @Override
    public void ataquePrincipalPresionado() {
        if (!estaVivo() || tiempoDash > 0) return;
        botonAtaquePresionado = true;
        cargandoDisparo = true;
        tiempoCarga = 0.0;
    }

    @Override
    public void ataquePrincipalSoltado(List<Entidad> enemigos) {
        if (!botonAtaquePresionado) return;
        botonAtaquePresionado = false;

        if (!estaVivo() || !cargandoDisparo) {
            cargandoDisparo = false;
            return;
        }

        boolean tensado = tiempoCarga >= TIEMPO_CARGA_TENSADO;
        double coste = tensado ? 18.0 : 8.0;

        if (!ojoHalconActivo && resistenciaActual < coste) {
            cargandoDisparo = false;
            tiempoCarga = 0.0;
            mostrarMensaje("Sin resistencia suficiente");
            return;
        }

        if (!ojoHalconActivo) {
            resistenciaActual -= coste;
        }

        double dirX = Math.sin(rotacionY);
        double dirZ = Math.cos(rotacionY);

        // Auto-apuntado suave hacia el enemigo frente a la arquera
        Entidad mejorObjetivo = buscarObjetivoEnCono(enemigos, 22.0, Math.toRadians(22));
        if (mejorObjetivo != null) {
            double dx = mejorObjetivo.x - this.x;
            double dz = mejorObjetivo.z - this.z;
            double d = Math.hypot(dx, dz);
            if (d > 0.01) {
                dirX = dx / d;
                dirZ = dz / d;
                rotacionY = Math.atan2(dirX, dirZ);
            }
        }

        int base = tensado ? 58 : 22;
        int danioFinal = ojoHalconActivo ? (base * 2) : calcularDanio(base);
        double velocidadFlecha = tensado ? 34.0 : 25.0;

        flechasActivas.add(new Flecha3D(
                this.x + dirX * 0.65, 1.18, this.z + dirZ * 0.65,
                dirX, dirZ, velocidadFlecha, danioFinal, tensado, ojoHalconActivo
        ));

        eventoDisparo = true;
        iniciarAnimacion(tensado ? TipoAnimacion.DISPARO_TENSADO : TipoAnimacion.DISPARO_RAPIDO, 0.28);
        cargandoDisparo = false;
        tiempoCarga = 0.0;
    }

    @Override
    public void habilidadEspecial(List<Entidad> enemigos) {
        // [R] Lluvia de flechas sobre el enemigo más cercano
        if (!estaVivo()) return;
        if (resistenciaActual < 45.0) {
            mostrarMensaje("Necesitas 45 de resistencia para Lluvia de Flechas");
            return;
        }

        Entidad objetivo = buscarObjetivoEnCono(enemigos, 18.0, Math.PI);
        if (objetivo == null) {
            mostrarMensaje("No hay enemigos en rango");
            return;
        }

        resistenciaActual -= 45.0;
        lluviaX = objetivo.x;
        lluviaZ = objetivo.z;
        rotacionY = Math.atan2(lluviaX - this.x, lluviaZ - this.z);
        eventoLluviaFlechas = true;
        iniciarAnimacion(TipoAnimacion.LLUVIA_FLECHAS, 0.42);

        int danioLluvia = ojoHalconActivo ? 65 : 38;
        for (Entidad e : enemigos) {
            if (e instanceof Personaje && ((Personaje) e).estaVivo()) {
                if (Math.hypot(e.x - lluviaX, e.z - lluviaZ) <= 3.6) {
                    ((Personaje) e).recibirDanio(danioLluvia);
                }
            }
        }
        mostrarMensaje("¡LLUVIA DE FLECHAS!");
    }

    private Entidad buscarObjetivoEnCono(List<Entidad> enemigos, double rangoMax, double anguloMax) {
        Entidad mejor = null;
        double mejorDist = rangoMax;
        for (Entidad e : enemigos) {
            if (!(e instanceof Personaje) || !((Personaje) e).estaVivo()) continue;
            double dx = e.x - this.x;
            double dz = e.z - this.z;
            double dist = Math.hypot(dx, dz);
            if (dist <= mejorDist) {
                double ang = Math.atan2(dx, dz);
                double diff = Math.abs(Math.atan2(Math.sin(ang - rotacionY), Math.cos(ang - rotacionY)));
                if (diff <= anguloMax) {
                    mejorDist = dist;
                    mejor = e;
                }
            }
        }
        return mejor;
    }

    private void iniciarAnimacion(TipoAnimacion tipo, double duracion) {
        this.animacionActual = tipo;
        this.tiempoAnimacion = 0.0;
        this.duracionAnimacion = duracion;
    }

    private void mostrarMensaje(String msg) {
        this.mensajeHUD = msg;
        this.tiempoMensajeHUD = 2.2;
    }

    public boolean consumirEventoDisparo() { boolean v = eventoDisparo; eventoDisparo = false; return v; }
    public boolean consumirEventoLluviaFlechas() { boolean v = eventoLluviaFlechas; eventoLluviaFlechas = false; return v; }
    public boolean consumirEventoVoltereta() { boolean v = eventoVoltereta; eventoVoltereta = false; return v; }
    public boolean consumirEventoActivacionEspecial() { boolean v = eventoActivacionEspecial; eventoActivacionEspecial = false; return v; }

    public List<Flecha3D> getFlechasActivas() { return flechasActivas; }
    public double getLluviaX() { return lluviaX; }
    public double getLluviaZ() { return lluviaZ; }
    public boolean isCargandoDisparo() { return cargandoDisparo; }
    public double getProgresoCarga() { return Math.min(1.0, tiempoCarga / TIEMPO_CARGA_TENSADO); }
    public boolean isOjoHalconActivo() { return ojoHalconActivo; }
    public double getTiempoOjoHalcon() { return tiempoOjoHalcon; }
    public double getDuracionOjoHalcon() { return DURACION_OJO_HALCON; }
    public int getBajasEspecialActuales() { return bajasEspecialActuales; }
    public int getBajasParaEspecial() { return bajasParaEspecial; }
    public boolean isEspecialListo() { return bajasEspecialActuales >= bajasParaEspecial; }
    public double getCicloCaminata() { return cicloCaminata; }
    public double getTiempoIdle() { return tiempoIdle; }
    public double getVelocidadVisual() { return velocidadVisual; }
    public TipoAnimacion getAnimacionActual() { return animacionActual; }
    public double getProgresoAnimacion() { return duracionAnimacion > 0 ? Math.min(1.0, tiempoAnimacion / duracionAnimacion) : 0.0; }
    public String getMensajeHUD() { return mensajeHUD; }
}