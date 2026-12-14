package personajes.arquera;

import entidades.Entidad;
import entidades.Personaje;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class Arquera extends Personaje {

    // Constantes de combate
    public static final double ALCANCE_BASICO = 12.0;
    public static final int DANIO_BASICO = 10;
    public static final double COSTE_BASICO = 2.0;

    public static final double TIEMPO_CARGA_PESADO = 1.5;
    public static final double COSTE_PESADO = 40.0;
    public static final int DANIO_LLUVIA_AREA = 32;
    public static final int DANIO_LLUVIA_IMPACTO = 15;
    public static final double RADIO_LLUVIA = 3.6;
    public static final int CANTIDAD_FLECHAS_LLUVIA = 8;

    public static final int DANIO_BOOMERANG = 25;
    public static final double COSTE_BOOMERANG = 30.0;
    public static final double DURACION_BOOMERANG_MIN = 5.0;
    public static final double DURACION_BOOMERANG_MAX = 7.0;
    public static final double DURACION_PARADA_ATRAPAR = 0.45;

    public static final int DANIO_BLOQUEO_ARCO = 2;
    private static final double REGEN_RESISTENCIA = 6.0;

    // Constantes de habilidad definitiva: Trance del Viento
    public static final int BAJAS_PARA_TRANCE = 5;
    public static final double DURACION_TRANCE_VIENTO = 20.0;
    public static final double DURACION_ANIM_ACTIVAR_TRANCE = 0.75;
    public static final double BONUS_VELOCIDAD_TRANCE = 1.35; // +35%
    public static final double TIEMPO_CARGA_PESADO_TRANCE = 0.9; // 0,9s en lugar de 1,5s
    public static final double PROB_EVASION_TRANCE = 0.50; // 50% de evasión
    public static final double PROB_CRITICO_BASE = 0.0314; // 3,14% inicial
    public static final double MULTIPLICADOR_CRITICO_TRANCE = 5.0; // x5 -> 15,7%
    public static final double ANGULO_ABANICO_TRANCE = Math.toRadians(11.0);

    private final Random random = new Random();

    // --- CLASES DE PROYECTILES ---

    public static class FlechaBasica {
        public double x, y, z;
        public double vx, vy, vz;
        public double rotY;
        public double distanciaRecorrida = 0.0;
        public boolean activa = true;
        public boolean enTrance = false;
    }

    public static class FlechaLluvia {
        public double x, y, z;
        public double vy;
        public boolean tocoSuelo = false;
        public boolean impactoEnemigo = false;
        public double tiempoClavada = 0.0;
    }

    public static class LluviaFlechas {
        public double centroX, centroZ;
        public double radio;
        public double tiempoVida = 0.0;
        public boolean danioAreaAplicado = false;
        public boolean enTrance = false;
        public final List<FlechaLluvia> flechas = new ArrayList<>();
        public final Set<Entidad> enemigosDanioArea = new HashSet<>();
        public boolean activa = true;
    }

    public static class Boomerang {
        public double x, y, z;
        public double giroVisual = 0.0;
        public double tiempoVuelo = 0.0;
        public double duracionVuelo;
        public boolean regresando = false;

        // Parámetros de órbita dentro del coliseo
        public double anguloOrbita;
        public double direccionOrbita;
        public double faseRadio;
        public double radioActual;
        public double radioMaxArena;

        // Evita golpear al mismo enemigo varios frames seguidos en un mismo pase
        public final Map<Entidad, Double> cooldownPorEnemigo = new HashMap<>();
    }

    // Listas activas
    private final List<FlechaBasica> flechasBasicas = new ArrayList<>();
    private final List<LluviaFlechas> lluviasActivas = new ArrayList<>();
    private Boomerang boomerangActivo = null;

    // Estados de combate y animaciones
    private boolean botonAtaquePresionado = false;
    private boolean cargandoAtaque = false;
    private double tiempoCarga = 0.0;
    private boolean bloqueando = false;

    private double tiempoParadaAtrapar = 0.0;
    private double radioArenaActual = 20.0;

    // Estado de Trance del Viento
    private int bajasParaTrance = 0;
    private boolean tranceVientoActivo = false;
    private double tiempoRestanteTrance = 0.0;
    private double tiempoEvasionVisual = 0.0;
    private int ladoEvasionVisual = 1;

    public enum TipoAnimacion {
        NINGUNA, DISPARO, LLUVIA, LANZAR_BOOMERANG, ATRAPAR_BOOMERANG, ACTIVAR_TRANCE
    }
    private TipoAnimacion animacionActual = TipoAnimacion.NINGUNA;
    private double tiempoAnimacion = 0.0;
    private double duracionAnimacion = 0.0;

    // Variables de animación y vida visual
    private double cicloCaminata = 0.0;
    private double tiempoIdle = 0.0;
    private double velocidadVisual = 0.0;

    // Mensajes HUD y eventos para partículas/efectos en Motor3DArquera
    private String mensajeHUD = "";
    private double tiempoMensajeHUD = 0.0;
    private final List<double[]> eventosImpactoFlecha = new ArrayList<>();
    private final List<double[]> eventosImpactoLluvia = new ArrayList<>();
    private final List<double[]> eventosZonaLluvia = new ArrayList<>();
    private final List<double[]> eventosImpactoBoomerang = new ArrayList<>();
    private boolean eventoBloqueoArco = false;
    private boolean eventoAtraparBoomerang = false;
    private boolean eventoActivarTrance = false;
    private boolean eventoFinTrance = false;
    private boolean eventoEvasionTrance = false;

    public Arquera(double x, double z) {
        // 120 vida, 150 resistencia, 7.2 velocidad (más ágil que el caballero)
        super("Arquera", x, z, 120, 150.0, 7.2); //stats
    }

    public void setRadioArena(double radioArena) {
        if (radioArena > 5.0) {
            this.radioArenaActual = radioArena;
        }
    }

    public int curarPorcentaje(double porcentaje) {
        if (!estaVivo()) return 0;
        int cantidad = (int) Math.round(vidaMaxima * porcentaje);
        int vidaAntes = vidaActual;
        vidaActual = Math.min(vidaMaxima, vidaActual + cantidad);
        return vidaActual - vidaAntes;
    }

    // --- HABILIDAD DEFINITIVA: TRANCE DEL VIENTO ---

    public void registrarBajaEnemigo() {
        if (!estaVivo() || tranceVientoActivo) return;
        if (bajasParaTrance < BAJAS_PARA_TRANCE) {
            bajasParaTrance++;
            if (bajasParaTrance >= BAJAS_PARA_TRANCE) {
                mostrarMensaje("¡TRANCE DEL VIENTO LISTO! [F]");
            }
        }
    }

    public void activarTranceViento() {
        if (!estaVivo()) return;

        if (tranceVientoActivo) {
            mostrarMensaje(String.format("Trance del Viento activo (%.1fs)", tiempoRestanteTrance));
            return;
        }

        if (bajasParaTrance < BAJAS_PARA_TRANCE) {
            mostrarMensaje("Trance del Viento: " + bajasParaTrance + "/" + BAJAS_PARA_TRANCE + " bajas");
            return;
        }

        tranceVientoActivo = true;
        tiempoRestanteTrance = DURACION_TRANCE_VIENTO;
        bajasParaTrance = 0;

        // Interrumpe estados de carga o bloqueo para lucir la activación con fluidez
        botonAtaquePresionado = false;
        cargandoAtaque = false;
        tiempoCarga = 0.0;
        bloqueando = false;
        estaAtacando = false;

        iniciarAnimacion(TipoAnimacion.ACTIVAR_TRANCE, DURACION_ANIM_ACTIVAR_TRANCE);
        eventoActivarTrance = true;
        mostrarMensaje("¡TRANCE DEL VIENTO! (+35% Vel, 3 Flechas, 50% Evasión, Crít x5)");
    }

    private int calcularDanioArquera(int danioBase) {
        if (!tranceVientoActivo) {
            return calcularDanio(danioBase);
        }
        // Durante el Trance del Viento el crítico sube x5 (3,14% -> 15,7%)
        if (random.nextDouble() < PROB_CRITICO_BASE * MULTIPLICADOR_CRITICO_TRANCE) {
            return danioBase * 2;
        }
        return danioBase;
    }

    public double getTiempoCargaPesadoActual() {
        return tranceVientoActivo ? TIEMPO_CARGA_PESADO_TRANCE : TIEMPO_CARGA_PESADO;
    }

    public void mover(double avance, double lateral, double camYaw, double deltaTiempo) {
        // Al atrapar el boomerang, la arquera se detiene por completo
        if (estaAtrapandoBoomerang()) {
            velocidadVisual = Math.max(0.0, velocidadVisual - deltaTiempo * 12.0);
            return;
        }

        if (avance != 0 || lateral != 0) {
            double moveX = Math.sin(camYaw) * avance + Math.cos(camYaw) * lateral;
            double moveZ = Math.cos(camYaw) * avance - Math.sin(camYaw) * lateral;
            double longitud = Math.hypot(moveX, moveZ);
            if (longitud > 0) {
                moveX /= longitud;
                moveZ /= longitud;
            }

            double factorVelocidad = 1.0;
            if (animacionActual == TipoAnimacion.ACTIVAR_TRANCE) {
                factorVelocidad = 0.55;
            } else if (bloqueando) {
                factorVelocidad = 0.58;
            } else if (cargandoAtaque) {
                factorVelocidad = 0.68;
            }

            double factorTrance = tranceVientoActivo ? BONUS_VELOCIDAD_TRANCE : 1.0;
            double velActual = velocidadMovimiento * factorVelocidad * factorTrance;
            this.x += moveX * velActual * deltaTiempo;
            this.z += moveZ * velActual * deltaTiempo;

            double anguloObjetivo = (bloqueando || cargandoAtaque || animacionActual != TipoAnimacion.NINGUNA)
                    ? camYaw
                    : Math.atan2(moveX, moveZ);
            rotarSuavementeHacia(anguloObjetivo, 13.5 * factorTrance * deltaTiempo);

            cicloCaminata += deltaTiempo * (bloqueando || cargandoAtaque ? 8.2 : 12.6) * factorTrance;
            velocidadVisual = Math.min(1.0, velocidadVisual + deltaTiempo * 8.5);
        } else {
            velocidadVisual = Math.max(0.0, velocidadVisual - deltaTiempo * 8.5);
        }
    }

    public void rotarSuavementeHacia(double anguloObjetivo, double paso) {
        double diff = Math.atan2(Math.sin(anguloObjetivo - rotacionY), Math.cos(anguloObjetivo - rotacionY));
        if (Math.abs(diff) <= paso) {
            rotacionY = anguloObjetivo;
        } else {
            rotacionY += Math.signum(diff) * paso;
        }
    }

    public void setBloqueando(boolean quiereBloquear) {
        if (quiereBloquear && !estaAtrapandoBoomerang() && !botonAtaquePresionado
                && animacionActual == TipoAnimacion.NINGUNA) {
            this.bloqueando = true;
        } else {
            this.bloqueando = false;
        }
    }

    @Override
    public void recibirDanio(int cantidad) {
        if (cantidad <= 0) return;

        // 50% de evasión ante cualquier golpe durante el Trance del Viento
        if (tranceVientoActivo && random.nextDouble() < PROB_EVASION_TRANCE) {
            tiempoEvasionVisual = 0.34;
            ladoEvasionVisual = random.nextBoolean() ? 1 : -1;
            eventoEvasionTrance = true;
            mostrarMensaje("¡EVASIÓN DEL VIENTO!");
            return;
        }

        // Bloquea con el arco: siempre recibe 2 de daño por cada ataque bloqueado
        if (bloqueando) {
            super.recibirDanio(DANIO_BLOQUEO_ARCO);
            eventoBloqueoArco = true;
            mostrarMensaje("¡Bloqueado con arco! (-" + DANIO_BLOQUEO_ARCO + " HP)");
            return;
        }

        super.recibirDanio(cantidad);
    }

    @Override
    public void actualizar(double deltaTiempo) {
        tiempoIdle += deltaTiempo;

        // 0. Temporizador del Trance del Viento (20s) y animación de evasión
        if (tiempoEvasionVisual > 0.0) {
            tiempoEvasionVisual = Math.max(0.0, tiempoEvasionVisual - deltaTiempo);
        }

        if (tranceVientoActivo) {
            tiempoRestanteTrance -= deltaTiempo;
            if (tiempoRestanteTrance <= 0.0) {
                tiempoRestanteTrance = 0.0;
                tranceVientoActivo = false;
                eventoFinTrance = true;
                mostrarMensaje("El Trance del Viento ha finalizado");
            }
        }

        // 1. Pausa obligatoria mientras atrapa el boomerang
        if (tiempoParadaAtrapar > 0.0) {
            tiempoParadaAtrapar = Math.max(0.0, tiempoParadaAtrapar - deltaTiempo);
        }

        // 2. Carga del ataque pesado (1.5s normal / 0.9s en Trance del Viento)
        if (botonAtaquePresionado && !bloqueando && !estaAtrapandoBoomerang()) {
            tiempoCarga += deltaTiempo;
            cargandoAtaque = (tiempoCarga > 0.12);
        } else {
            tiempoCarga = 0.0;
            cargandoAtaque = false;
        }

        // 3. Animación activa
        if (animacionActual != TipoAnimacion.NINGUNA) {
            tiempoAnimacion += deltaTiempo;
            if (tiempoAnimacion >= duracionAnimacion) {
                animacionActual = TipoAnimacion.NINGUNA;
                tiempoAnimacion = 0.0;
            }
        }

        // 4. Regeneración de resistencia cuando no ataca ni bloquea
        if (!estaAtacando && !botonAtaquePresionado && !bloqueando
                && animacionActual == TipoAnimacion.NINGUNA && resistenciaActual < resistenciaMaxima) {
            resistenciaActual = Math.min(resistenciaMaxima, resistenciaActual + REGEN_RESISTENCIA * deltaTiempo);
        }

        // 5. Temporizador del mensaje en pantalla
        if (tiempoMensajeHUD > 0.0) {
            tiempoMensajeHUD -= deltaTiempo;
        }
    }

    /**
     * Actualiza en tiempo real las flechas básicas, lluvias de flechas y el boomerang
     * comprobando colisiones con los enemigos vivos.
     */
    public void actualizarProyectiles(List<Entidad> enemigos, double dt) {
        actualizarFlechasBasicas(enemigos, dt);
        actualizarLluviasFlechas(enemigos, dt);
        actualizarBoomerang(enemigos, dt);
    }

    // --- ATAQUE BÁSICO Y PESADO (CLIC IZQ.) ---

    @Override
    public void ataquePrincipalPresionado() {
        if (bloqueando || estaAtrapandoBoomerang() || animacionActual != TipoAnimacion.NINGUNA) return;

        botonAtaquePresionado = true;
        estaAtacando = true;
        tiempoCarga = 0.0;
    }

    @Override
    public void ataquePrincipalSoltado(List<Entidad> enemigos) {
        if (!botonAtaquePresionado) {
            cargandoAtaque = false;
            tiempoCarga = 0.0;
            estaAtacando = false;
            return;
        }

        if (bloqueando || estaAtrapandoBoomerang()) {
            botonAtaquePresionado = false;
            cargandoAtaque = false;
            tiempoCarga = 0.0;
            estaAtacando = false;
            return;
        }

        if (tiempoCarga >= getTiempoCargaPesadoActual()) {
            // ATAQUE PESADO: Lluvia de 8 flechas (40 resistencia)
            if (resistenciaActual >= COSTE_PESADO) {
                resistenciaActual -= COSTE_PESADO;
                lanzarLluviaFlechas(enemigos);
                iniciarAnimacion(TipoAnimacion.LLUVIA, 0.42);
                mostrarMensaje("¡LLUVIA DE FLECHAS! (8 flechas)");
            } else {
                mostrarMensaje("Resistencia insuficiente para Lluvia (40)");
            }
        } else {
            // ATAQUE BÁSICO:
            // En Trance del Viento: 3 flechas en abanico SIN coste de resistencia
            // Normal: 1 flecha rápida (2 resistencia, 10 daño, 12m alcance)
            if (tranceVientoActivo) {
                dispararFlechaBasica(enemigos);
                iniciarAnimacion(TipoAnimacion.DISPARO, 0.18);
            } else if (resistenciaActual >= COSTE_BASICO) {
                resistenciaActual -= COSTE_BASICO;
                dispararFlechaBasica(enemigos);
                iniciarAnimacion(TipoAnimacion.DISPARO, 0.24);
            } else {
                mostrarMensaje("Sin resistencia suficiente");
            }
        }

        botonAtaquePresionado = false;
        cargandoAtaque = false;
        tiempoCarga = 0.0;
        estaAtacando = false;
    }

    private void dispararFlechaBasica(List<Entidad> enemigos) {
        double dirX = Math.sin(rotacionY);
        double dirZ = Math.cos(rotacionY);

        // Ligera asistencia hacia enemigo en el cono frontal dentro del alcance
        Entidad objetivo = buscarEnemigoEnCono(enemigos, ALCANCE_BASICO, Math.PI / 7.0);
        if (objetivo != null) {
            double dx = objetivo.x - this.x;
            double dz = objetivo.z - this.z;
            double d = Math.hypot(dx, dz);
            if (d > 0.01) {
                dirX = dx / d;
                dirZ = dz / d;
            }
        }

        double angBase = Math.atan2(dirX, dirZ);

        if (tranceVientoActivo) {
            crearFlechaBasica(angBase - ANGULO_ABANICO_TRANCE, true);
            crearFlechaBasica(angBase, true);
            crearFlechaBasica(angBase + ANGULO_ABANICO_TRANCE, true);
        } else {
            crearFlechaBasica(angBase, false);
        }
    }

    private void crearFlechaBasica(double angulo, boolean enTrance) {
        double dirX = Math.sin(angulo);
        double dirZ = Math.cos(angulo);
        double velFlecha = 24.0;

        FlechaBasica f = new FlechaBasica();
        f.x = this.x + dirX * 0.55;
        f.y = 1.32;
        f.z = this.z + dirZ * 0.55;
        f.vx = dirX * velFlecha;
        f.vy = -0.35;
        f.vz = dirZ * velFlecha;
        f.rotY = angulo;
        f.enTrance = enTrance;
        flechasBasicas.add(f);
    }

    private void actualizarFlechasBasicas(List<Entidad> enemigos, double dt) {
        Iterator<FlechaBasica> it = flechasBasicas.iterator();
        while (it.hasNext()) {
            FlechaBasica f = it.next();
            double stepX = f.vx * dt;
            double stepZ = f.vz * dt;
            f.x += stepX;
            f.y += f.vy * dt;
            f.z += stepZ;
            f.distanciaRecorrida += Math.hypot(stepX, stepZ);

            // Colisión con muro del coliseo o alcance máximo (12m)
            double distCentro = Math.hypot(f.x, f.z);
            if (f.distanciaRecorrida >= ALCANCE_BASICO || distCentro >= radioArenaActual - 0.3 || f.y <= 0.05) {
                eventosImpactoFlecha.add(new double[]{f.x, Math.max(0.15, f.y), f.z, 0});
                it.remove();
                continue;
            }

            // Colisión con enemigos vivos
            boolean impacto = false;
            for (Entidad e : enemigos) {
                if (e instanceof Personaje && ((Personaje) e).estaVivo()) {
                    double d = Math.hypot(f.x - e.x, f.z - e.z);
                    if (d <= e.radioColision + 0.48) {
                        int danio = calcularDanioArquera(DANIO_BASICO);
                        ((Personaje) e).recibirDanio(danio);
                        eventosImpactoFlecha.add(new double[]{e.x, 1.15, e.z, f.enTrance ? 2 : 1});
                        mostrarMensaje(danio > DANIO_BASICO
                                ? "¡FLECHA CRÍTICA! (" + danio + ")"
                                : "Flecha (" + danio + ")");
                        impacto = true;
                        break;
                    }
                }
            }

            if (impacto) {
                it.remove();
            }
        }
    }

    public double[] calcularCentroLluviaObjetivo(List<Entidad> enemigos) {
        double distDefecto = 7.2;
        double zx = this.x + Math.sin(rotacionY) * distDefecto;
        double zz = this.z + Math.cos(rotacionY) * distDefecto;

        if (enemigos != null) {
            Entidad objetivo = buscarEnemigoEnCono(enemigos, ALCANCE_BASICO, Math.PI / 4.5);
            if (objetivo != null) {
                zx = objetivo.x;
                zz = objetivo.z;
            }
        }

        // Mantener la zona dentro de los muros del coliseo
        double maxR = Math.max(2.0, radioArenaActual - RADIO_LLUVIA * 0.65);
        double dCentro = Math.hypot(zx, zz);
        if (dCentro > maxR) {
            zx = (zx / dCentro) * maxR;
            zz = (zz / dCentro) * maxR;
        }
        return new double[]{zx, zz};
    }

    private void lanzarLluviaFlechas(List<Entidad> enemigos) {
        double[] centro = calcularCentroLluviaObjetivo(enemigos);
        LluviaFlechas lluvia = new LluviaFlechas();
        lluvia.centroX = centro[0];
        lluvia.centroZ = centro[1];
        lluvia.radio = RADIO_LLUVIA;
        lluvia.enTrance = tranceVientoActivo;

        // Crear exactamente 8 flechas distribuidas en la zona (1 central + 7 repartidas en el área)
        for (int i = 0; i < CANTIDAD_FLECHAS_LLUVIA; i++) {
            FlechaLluvia fl = new FlechaLluvia();
            double ang;
            double rad;
            if (i == 0) {
                ang = random.nextDouble() * Math.PI * 2.0;
                rad = random.nextDouble() * 0.75;
            } else {
                ang = (2.0 * Math.PI / (CANTIDAD_FLECHAS_LLUVIA - 1)) * (i - 1)
                        + (random.nextDouble() - 0.5) * 0.35;
                rad = 1.15 + random.nextDouble() * (RADIO_LLUVIA - 1.35);
            }
            fl.x = lluvia.centroX + Math.cos(ang) * rad;
            fl.z = lluvia.centroZ + Math.sin(ang) * rad;
            fl.y = 10.5 + i * 0.65 + random.nextDouble() * 0.8;
            fl.vy = -(21.5 + random.nextDouble() * 3.5);
            lluvia.flechas.add(fl);
        }

        lluviasActivas.add(lluvia);
        eventosZonaLluvia.add(new double[]{lluvia.centroX, lluvia.centroZ, lluvia.radio});
    }

    private void actualizarLluviasFlechas(List<Entidad> enemigos, double dt) {
        Iterator<LluviaFlechas> it = lluviasActivas.iterator();
        while (it.hasNext()) {
            LluviaFlechas lluvia = it.next();
            lluvia.tiempoVida += dt;

            boolean algunaActiva = false;
            boolean algunaTocoSuelo = false;

            for (FlechaLluvia fl : lluvia.flechas) {
                if (!fl.tocoSuelo && !fl.impactoEnemigo) {
                    algunaActiva = true;
                    fl.y += fl.vy * dt;

                    // Comprobar impacto directo contra un enemigo ANTES de tocar el suelo (+15 daño)
                    if (fl.y > 0.08 && fl.y <= 2.35) {
                        for (Entidad e : enemigos) {
                            if (e instanceof Personaje && ((Personaje) e).estaVivo()) {
                                double d = Math.hypot(fl.x - e.x, fl.z - e.z);
                                if (d <= e.radioColision + 0.52) {
                                    fl.impactoEnemigo = true;
                                    int danioExtra = calcularDanioArquera(DANIO_LLUVIA_IMPACTO);
                                    ((Personaje) e).recibirDanio(danioExtra);
                                    eventosImpactoLluvia.add(new double[]{e.x, Math.max(0.8, fl.y), e.z, 1});
                                    mostrarMensaje(danioExtra > DANIO_LLUVIA_IMPACTO
                                            ? "¡IMPACTO DIRECTO CRÍTICO! (+" + danioExtra + ")"
                                            : "¡Impacto directo de flecha! (+" + danioExtra + ")");
                                    break;
                                }
                            }
                        }
                    }

                    // Llega al suelo
                    if (!fl.impactoEnemigo && fl.y <= 0.08) {
                        fl.y = 0.08;
                        fl.tocoSuelo = true;
                        algunaTocoSuelo = true;
                        eventosImpactoLluvia.add(new double[]{fl.x, 0.12, fl.z, 0});
                    }
                } else if (fl.tocoSuelo) {
                    fl.tiempoClavada += dt;
                    if (fl.tiempoClavada < 0.85) {
                        algunaActiva = true;
                    }
                }
            }

            // Aplicar el daño garantizado de 32 a todos los enemigos en la zona en cuanto cae la lluvia
            if ((algunaTocoSuelo || lluvia.tiempoVida >= 0.50) && !lluvia.danioAreaAplicado) {
                lluvia.danioAreaAplicado = true;
                int golpeados = 0;
                for (Entidad e : enemigos) {
                    if (e instanceof Personaje && ((Personaje) e).estaVivo()
                            && !lluvia.enemigosDanioArea.contains(e)) {
                        double d = Math.hypot(e.x - lluvia.centroX, e.z - lluvia.centroZ);
                        if (d <= lluvia.radio + e.radioColision) {
                            lluvia.enemigosDanioArea.add(e);
                            int danioZona = calcularDanioArquera(DANIO_LLUVIA_AREA);
                            ((Personaje) e).recibirDanio(danioZona);
                            eventosImpactoLluvia.add(new double[]{e.x, 1.0, e.z, 2});
                            golpeados++;
                        }
                    }
                }
                if (golpeados > 0) {
                    mostrarMensaje("Lluvia de flechas: " + golpeados + " objetivo(s) (-" + DANIO_LLUVIA_AREA + "+)");
                }
            }

            if (!algunaActiva && lluvia.tiempoVida > 1.2) {
                lluvia.activa = false;
                it.remove();
            }
        }
    }

    // --- TERCER ATAQUE: BOOMERANG (TECLA R) ---

    @Override
    public void habilidadEspecial(List<Entidad> enemigos) {
        if (bloqueando || estaAtrapandoBoomerang()
                || animacionActual == TipoAnimacion.ACTIVAR_TRANCE) return;

        // Solo puede haber un boomerang activo en todo momento
        if (boomerangActivo != null) {
            mostrarMensaje("¡El boomerang ya está en el aire!");
            return;
        }

        if (resistenciaActual < COSTE_BOOMERANG) {
            mostrarMensaje("Resistencia insuficiente para Boomerang (30)");
            return;
        }

        resistenciaActual -= COSTE_BOOMERANG;

        Boomerang b = new Boomerang();
        double dirX = Math.sin(rotacionY);
        double dirZ = Math.cos(rotacionY);
        b.x = this.x + dirX * 0.85;
        b.y = 1.28;
        b.z = this.z + dirZ * 0.85;
        b.duracionVuelo = DURACION_BOOMERANG_MIN
                + random.nextDouble() * (DURACION_BOOMERANG_MAX - DURACION_BOOMERANG_MIN);
        b.radioMaxArena = Math.max(6.0, radioArenaActual - 1.6);

        // Posición polar inicial respecto al centro del coliseo
        double distCentro = Math.hypot(b.x, b.z);
        b.anguloOrbita = (distCentro > 0.2) ? Math.atan2(b.z, b.x) : (rotacionY - Math.PI / 2.0);
        b.radioActual = Math.max(1.0, distCentro);
        // Decide sentido de giro según hacia dónde mira la arquera
        double tangenteX = -Math.sin(b.anguloOrbita);
        double tangenteZ = Math.cos(b.anguloOrbita);
        double dot = dirX * tangenteX + dirZ * tangenteZ;
        b.direccionOrbita = (dot >= 0) ? 1.0 : -1.0;
        b.faseRadio = 0.0;

        boomerangActivo = b;
        iniciarAnimacion(TipoAnimacion.LANZAR_BOOMERANG, 0.32);
        mostrarMensaje(String.format("¡Boomerang lanzado! (%.1fs)", b.duracionVuelo));
    }

    private void actualizarBoomerang(List<Entidad> enemigos, double dt) {
        if (boomerangActivo == null) return;

        Boomerang b = boomerangActivo;
        b.giroVisual += dt * 16.5;

        // Actualizar cooldown por enemigo
        b.cooldownPorEnemigo.replaceAll((enemigo, tiempo) -> tiempo - dt);
        b.cooldownPorEnemigo.values().removeIf(tiempo -> tiempo <= 0.0);

        if (!b.regresando) {
            b.tiempoVuelo += dt;
            b.faseRadio += dt;

            // Recorrido dando amplias vueltas por el coliseo sin salirse de la arena
            double radioObjetivo = b.radioMaxArena * (0.60 + 0.24 * Math.sin(b.faseRadio * 1.85));
            b.radioActual += (radioObjetivo - b.radioActual) * Math.min(1.0, dt * 3.2);
            b.anguloOrbita += b.direccionOrbita * dt * 2.15;

            double targetX = Math.cos(b.anguloOrbita) * b.radioActual;
            double targetZ = Math.sin(b.anguloOrbita) * b.radioActual;

            // Desplazamiento suave y rápido hacia el punto orbital
            double dx = targetX - b.x;
            double dz = targetZ - b.z;
            double dist = Math.hypot(dx, dz);
            double velMax = 21.0;
            if (dist > 0.001) {
                double paso = Math.min(dist, velMax * dt);
                b.x += (dx / dist) * paso;
                b.z += (dz / dist) * paso;
            }
            b.y = 1.25 + Math.sin(b.tiempoVuelo * 5.0) * 0.16;

            if (b.tiempoVuelo >= b.duracionVuelo) {
                b.regresando = true;
                mostrarMensaje("¡El boomerang está regresando!");
            }
        } else {
            // Regreso directo hacia la arquera
            double dx = this.x - b.x;
            double dz = this.z - b.z;
            double dist = Math.hypot(dx, dz);
            double velRegreso = 18.5;

            if (dist <= 1.05) {
                // La arquera se para para cogerlo
                boomerangActivo = null;
                tiempoParadaAtrapar = DURACION_PARADA_ATRAPAR;
                botonAtaquePresionado = false;
                cargandoAtaque = false;
                tiempoCarga = 0.0;
                bloqueando = false;
                iniciarAnimacion(TipoAnimacion.ATRAPAR_BOOMERANG, DURACION_PARADA_ATRAPAR);
                eventoAtraparBoomerang = true;
                mostrarMensaje("¡Boomerang atrapado!");
                return;
            } else {
                double paso = Math.min(dist, velRegreso * dt);
                b.x += (dx / dist) * paso;
                b.z += (dz / dist) * paso;
                b.y = 1.26 + Math.sin(b.giroVisual * 0.35) * 0.08;
            }
        }

        // Daño del boomerang al impactar enemigos (25 de daño)
        for (Entidad e : enemigos) {
            if (e instanceof Personaje && ((Personaje) e).estaVivo()
                    && !b.cooldownPorEnemigo.containsKey(e)) {
                double d = Math.hypot(b.x - e.x, b.z - e.z);
                if (d <= e.radioColision + 0.85) {
                    int danio = calcularDanioArquera(DANIO_BOOMERANG);
                    ((Personaje) e).recibirDanio(danio);
                    b.cooldownPorEnemigo.put(e, 0.55);
                    eventosImpactoBoomerang.add(new double[]{e.x, 1.20, e.z});
                    mostrarMensaje(danio > DANIO_BOOMERANG
                            ? "¡BOOMERANG CRÍTICO! (" + danio + ")"
                            : "¡Boomerang! (" + danio + ")");
                }
            }
        }
    }

    private Entidad buscarEnemigoEnCono(List<Entidad> enemigos, double maxDist, double medioAngulo) {
        Entidad mejor = null;
        double mejorPuntuacion = Double.MAX_VALUE;
        for (Entidad e : enemigos) {
            if (!(e instanceof Personaje) || !((Personaje) e).estaVivo()) continue;
            double d = this.distanciaA(e);
            if (d > maxDist) continue;
            double ang = Math.atan2(e.x - this.x, e.z - this.z);
            double diff = Math.abs(Math.atan2(Math.sin(ang - rotacionY), Math.cos(ang - rotacionY)));
            if (diff <= medioAngulo) {
                double puntuacion = d + diff * 4.0;
                if (puntuacion < mejorPuntuacion) {
                    mejorPuntuacion = puntuacion;
                    mejor = e;
                }
            }
        }
        return mejor;
    }

    private void iniciarAnimacion(TipoAnimacion tipo, double duracion) {
        this.animacionActual = tipo;
        this.duracionAnimacion = duracion;
        this.tiempoAnimacion = 0.0;
    }

    private void mostrarMensaje(String msg) {
        this.mensajeHUD = msg;
        this.tiempoMensajeHUD = 2.2;
    }

    // --- CONSUMO DE EVENTOS VISUALES ---

    public List<double[]> consumirEventosImpactoFlecha() {
        List<double[]> copia = new ArrayList<>(eventosImpactoFlecha);
        eventosImpactoFlecha.clear();
        return copia;
    }

    public List<double[]> consumirEventosImpactoLluvia() {
        List<double[]> copia = new ArrayList<>(eventosImpactoLluvia);
        eventosImpactoLluvia.clear();
        return copia;
    }

    public List<double[]> consumirEventosZonaLluvia() {
        List<double[]> copia = new ArrayList<>(eventosZonaLluvia);
        eventosZonaLluvia.clear();
        return copia;
    }

    public List<double[]> consumirEventosImpactoBoomerang() {
        List<double[]> copia = new ArrayList<>(eventosImpactoBoomerang);
        eventosImpactoBoomerang.clear();
        return copia;
    }

    public boolean consumirEventoBloqueoArco() {
        boolean v = eventoBloqueoArco;
        eventoBloqueoArco = false;
        return v;
    }

    public boolean consumirEventoAtraparBoomerang() {
        boolean v = eventoAtraparBoomerang;
        eventoAtraparBoomerang = false;
        return v;
    }

    public boolean consumirEventoActivarTrance() {
        boolean v = eventoActivarTrance;
        eventoActivarTrance = false;
        return v;
    }

    public boolean consumirEventoFinTrance() {
        boolean v = eventoFinTrance;
        eventoFinTrance = false;
        return v;
    }

    public boolean consumirEventoEvasionTrance() {
        boolean v = eventoEvasionTrance;
        eventoEvasionTrance = false;
        return v;
    }

    // --- GETTERS DE ESTADO, TRANCE, PROYECTILES Y ANIMACIÓN ---

    public boolean isTranceVientoActivo() { return tranceVientoActivo; }
    public boolean isTranceVientoListo() { return !tranceVientoActivo && bajasParaTrance >= BAJAS_PARA_TRANCE; }
    public int getBajasParaTrance() { return bajasParaTrance; }
    public double getTiempoRestanteTrance() { return tiempoRestanteTrance; }
    public double getProgresoTrance() {
        if (tranceVientoActivo) {
            return Math.max(0.0, Math.min(1.0, tiempoRestanteTrance / DURACION_TRANCE_VIENTO));
        }
        return Math.min(1.0, (double) bajasParaTrance / BAJAS_PARA_TRANCE);
    }

    public double getIntensidadEvasionVisual() {
        return Math.min(1.0, tiempoEvasionVisual / 0.34);
    }
    public int getLadoEvasionVisual() { return ladoEvasionVisual; }

    public List<FlechaBasica> getFlechasBasicas() { return flechasBasicas; }
    public List<LluviaFlechas> getLluviasActivas() { return lluviasActivas; }
    public Boomerang getBoomerangActivo() { return boomerangActivo; }
    public boolean tieneBoomerangActivo() { return boomerangActivo != null; }
    public boolean estaAtrapandoBoomerang() { return tiempoParadaAtrapar > 0.0; }

    public boolean isBloqueando() { return bloqueando; }
    public boolean isCargandoAtaque() { return cargandoAtaque; }
    public boolean isBotonAtaquePresionado() { return botonAtaquePresionado; }
    public double getProgresoCarga() { return Math.min(1.0, tiempoCarga / getTiempoCargaPesadoActual()); }

    public boolean isEstaMoviendose() { return velocidadVisual > 0.1; }
    public double getVelocidadVisual() { return velocidadVisual; }
    public double getCicloCaminata() { return cicloCaminata; }
    public double getTiempoIdle() { return tiempoIdle; }

    public TipoAnimacion getAnimacionActual() { return animacionActual; }
    public double getProgresoAnimacion() {
        return (duracionAnimacion > 0) ? Math.min(1.0, tiempoAnimacion / duracionAnimacion) : 0.0;
    }

    public String getMensajeHUD() { return tiempoMensajeHUD > 0 ? mensajeHUD : ""; }
}