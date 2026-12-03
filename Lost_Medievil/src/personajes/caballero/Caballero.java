package personajes.caballero;

import entidades.Entidad;
import entidades.Personaje;
import java.util.List;

public class Caballero extends Personaje {

    // Estados de la espada
    private boolean tieneEspada = true;
    private double espadaX, espadaZ;
    private double temporizadorEspada = 0.0;
    private static final double TIEMPO_RECUPERACION_ESPADA = 15.0;
    private static final double RADIO_LANZAMIENTO = 12.0;
    private static final double RADIO_RECOGIDA = 2.2;

    // Estados de ataque, carga y bloqueo
    private boolean botonAtaquePresionado = false;
    private boolean cargandoAtaque = false;
    private double tiempoCarga = 0.0;
    private boolean seMovioEnEsteFrame = false;
    private boolean bloqueando = false;

    // Variables de animación y vida visual
    private double cicloCaminata = 0.0;
    private double tiempoIdle = 0.0;
    private double velocidadVisual = 0.0;

    public enum TipoAnimacion { NINGUNA, NORMAL, PESADO, PUNIO }
    private TipoAnimacion animacionActual = TipoAnimacion.NINGUNA;
    private double tiempoAnimacion = 0.0;
    private double duracionAnimacion = 0.0;

    // Avisos en pantalla y eventos para partículas/cámara
    private String mensajeHUD = "";
    private double tiempoMensajeHUD = 0.0;
    private boolean eventoGolpePesado = false;
    private boolean eventoCorteNormal = false;

    public Caballero(double x, double z) {
        // 200 vida, 100 resistencia, 5.5 velocidad
        super("Caballero", x, z, 200, 100.0, 5.5);
    }

    public int curarPorcentaje(double porcentaje) {
        if (!estaVivo()) return 0;
        int cantidad = (int) Math.round(vidaMaxima * porcentaje);
        int vidaAntes = vidaActual;
        vidaActual = Math.min(vidaMaxima, vidaActual + cantidad);
        return vidaActual - vidaAntes;
    }

    public void mover(double avance, double lateral, double camYaw, double deltaTiempo) {
        if (avance != 0 || lateral != 0) {
            seMovioEnEsteFrame = true;

            // Si se mueve mientras cargaba el ataque pesado, se reinicia la carga,
            // pero mantiene botonAtaquePresionado para poder lanzar el ataque normal
            if (cargandoAtaque || tiempoCarga > 0.0) {
                if (tiempoCarga > 0.30) {
                    mostrarMensaje("Carga pesada cancelada al moverte");
                }
                cargandoAtaque = false;
                tiempoCarga = 0.0;
            }

            // Dirección de movimiento relativa a la cámara
            double moveX = Math.sin(camYaw) * avance + Math.cos(camYaw) * lateral;
            double moveZ = Math.cos(camYaw) * avance - Math.sin(camYaw) * lateral;
            double longitud = Math.hypot(moveX, moveZ);
            if (longitud > 0) {
                moveX /= longitud;
                moveZ /= longitud;
            }

            double factorVelocidad = bloqueando ? 0.65 : 1.0;
            double velActual = velocidadMovimiento * factorVelocidad;

            this.x += moveX * velActual * deltaTiempo;
            this.z += moveZ * velActual * deltaTiempo;

            double anguloObjetivo = (bloqueando || animacionActual != TipoAnimacion.NINGUNA)
                    ? camYaw
                    : Math.atan2(moveX, moveZ);
            rotarSuavementeHacia(anguloObjetivo, 12.0 * deltaTiempo);

            cicloCaminata += deltaTiempo * (bloqueando ? 7.5 : 11.5);
            velocidadVisual = Math.min(1.0, velocidadVisual + deltaTiempo * 8.0);
        } else {
            velocidadVisual = Math.max(0.0, velocidadVisual - deltaTiempo * 8.0);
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

    public void setBloqueando(boolean bloqueando) {
        if (bloqueando && resistenciaActual >= 5.0 && !cargandoAtaque && animacionActual == TipoAnimacion.NINGUNA) {
            this.bloqueando = true;
        } else {
            this.bloqueando = false;
        }
    }

    @Override
    public void recibirDanio(int cantidad) {
        if (bloqueando && resistenciaActual > 0) {
            int danioBloqueado = (int) (cantidad * 0.8);
            double costeStamina = danioBloqueado * 0.5;

            if (resistenciaActual >= costeStamina) {
                resistenciaActual -= costeStamina;
                int danioRestante = cantidad - danioBloqueado;
                super.recibirDanio(danioRestante);
                mostrarMensaje("¡Bloqueado! (-" + danioRestante + " HP)");
                return;
            } else {
                resistenciaActual = 0;
                bloqueando = false;
                mostrarMensaje("¡Guardia rota!");
            }
        }
        super.recibirDanio(cantidad);
    }

    @Override
    public void actualizar(double deltaTiempo) {
        tiempoIdle += deltaTiempo;

        // 1. Control de carga del ataque pesado (solo acumula si mantiene el botón SIN moverse)
        if (botonAtaquePresionado && tieneEspada && !bloqueando) {
            if (!seMovioEnEsteFrame) {
                tiempoCarga += deltaTiempo;
                cargandoAtaque = (tiempoCarga > 0.15);
            } else {
                tiempoCarga = 0.0;
                cargandoAtaque = false;
            }
        }

        // 2. Avance de animaciones de ataque
        if (animacionActual != TipoAnimacion.NINGUNA) {
            tiempoAnimacion += deltaTiempo;
            if (tiempoAnimacion >= duracionAnimacion) {
                animacionActual = TipoAnimacion.NINGUNA;
                tiempoAnimacion = 0.0;
            }
        }

        // 3. Regeneración de resistencia: 4 por segundo si no está atacando ni bloqueando
        if (!estaAtacando && !botonAtaquePresionado && !bloqueando
                && animacionActual == TipoAnimacion.NINGUNA && resistenciaActual < resistenciaMaxima) {
            resistenciaActual = Math.min(resistenciaMaxima, resistenciaActual + 4.0 * deltaTiempo);
        }

        // 4. Temporizador de 15 segundos para recuperar espada automáticamente
        if (!tieneEspada) {
            temporizadorEspada -= deltaTiempo;
            if (temporizadorEspada <= 0) {
                tieneEspada = true;
                temporizadorEspada = 0;
                mostrarMensaje("¡Nueva espada otorgada!");
            }
        }

        // 5. Temporizador del mensaje en pantalla
        if (tiempoMensajeHUD > 0) {
            tiempoMensajeHUD -= deltaTiempo;
        }

        seMovioEnEsteFrame = false;
    }

    @Override
    public void ataquePrincipalPresionado() {
        if (bloqueando || animacionActual != TipoAnimacion.NINGUNA) return;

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

        if (bloqueando) {
            botonAtaquePresionado = false;
            cargandoAtaque = false;
            tiempoCarga = 0.0;
            estaAtacando = false;
            return;
        }

        if (!tieneEspada) {
            // ATAQUE SIN ESPADA: 5 daño (10 crítico), 1 resistencia
            if (resistenciaActual >= 1.0) {
                resistenciaActual -= 1.0;
                int danio = calcularDanio(5);
                aplicarDanioCuerpoACuerpo(enemigos, 2.0, danio);
                iniciarAnimacion(TipoAnimacion.PUNIO, 0.28);
                mostrarMensaje(danio == 10 ? "¡PUÑETAZO CRÍTICO! (10)" : "Puñetazo (" + danio + ")");
            }
        } else {
            if (tiempoCarga >= 2.0 && resistenciaActual >= 33.0) {
                // ATAQUE PESADO (tras 2s quieto): 125 daño (250 crítico), 33 resistencia
                resistenciaActual -= 33.0;
                int danio = calcularDanio(125);
                aplicarDanioCuerpoACuerpo(enemigos, 3.4, danio);
                iniciarAnimacion(TipoAnimacion.PESADO, 0.55);
                eventoGolpePesado = true;
                mostrarMensaje(danio == 250 ? "¡ATAQUE PESADO CRÍTICO! (250)" : "¡ATAQUE PESADO! (" + danio + ")");
            } else if (resistenciaActual >= 1.0) {
                // ATAQUE NORMAL (quieto o en movimiento): 15 daño (30 crítico), 1 resistencia
                resistenciaActual -= 1.0;
                int danio = calcularDanio(15);
                aplicarDanioCuerpoACuerpo(enemigos, 2.6, danio);
                iniciarAnimacion(TipoAnimacion.NORMAL, 0.32);
                eventoCorteNormal = true;
                mostrarMensaje(danio == 30 ? "¡CORTE CRÍTICO! (30)" : "Corte normal (" + danio + ")");
            }
        }

        botonAtaquePresionado = false;
        cargandoAtaque = false;
        tiempoCarga = 0.0;
        estaAtacando = false;
    }

    @Override
    public void habilidadEspecial(List<Entidad> enemigos) {
        if (bloqueando) return;

        // CASO 1: Recoger espada con R si está cerca
        if (!tieneEspada) {
            double distEspada = Math.hypot(this.x - espadaX, this.z - espadaZ);
            if (distEspada <= RADIO_RECOGIDA) {
                tieneEspada = true;
                temporizadorEspada = 0;
                mostrarMensaje("¡Espada recogida!");
            } else {
                mostrarMensaje("Acércate más para recoger la espada");
            }
            return;
        }

        // CASO 2: Lanzar espada al enemigo más cercano en radio corto-medio
        if (resistenciaActual < 10.0) {
            mostrarMensaje("Sin resistencia suficiente");
            return;
        }

        Entidad objetivoMasCercano = null;
        double menorDistancia = RADIO_LANZAMIENTO;

        for (Entidad e : enemigos) {
            double d = this.distanciaA(e);
            if (d <= menorDistancia) {
                menorDistancia = d;
                objetivoMasCercano = e;
            }
        }

        if (objetivoMasCercano != null) {
            resistenciaActual -= 10.0;
            tieneEspada = false;
            temporizadorEspada = TIEMPO_RECUPERACION_ESPADA;

            int danio = calcularDanio(40);
            if (objetivoMasCercano instanceof Personaje) {
                ((Personaje) objetivoMasCercano).recibirDanio(danio);
            }

            this.espadaX = objetivoMasCercano.x;
            this.espadaZ = objetivoMasCercano.z;
            iniciarAnimacion(TipoAnimacion.NORMAL, 0.30);
            mostrarMensaje(danio == 80 ? "¡ESPADA CRÍTICA! (80)" : "¡Espada lanzada! (" + danio + ")");
        } else {
            mostrarMensaje("No hay enemigos en rango para lanzar");
        }
    }

    private void iniciarAnimacion(TipoAnimacion tipo, double duracion) {
        this.animacionActual = tipo;
        this.duracionAnimacion = duracion;
        this.tiempoAnimacion = 0.0;
    }

    private void mostrarMensaje(String msg) {
        this.mensajeHUD = msg;
        this.tiempoMensajeHUD = 2.0;
    }

    private void aplicarDanioCuerpoACuerpo(List<Entidad> enemigos, double alcance, int danio) {
        for (Entidad e : enemigos) {
            if (this.distanciaA(e) <= alcance && e instanceof Personaje) {
                double anguloHaciaEnemigo = Math.atan2(e.x - this.x, e.z - this.z);
                double diferenciaAngulo = Math.abs(Math.atan2(Math.sin(anguloHaciaEnemigo - rotacionY), Math.cos(anguloHaciaEnemigo - rotacionY)));
                if (diferenciaAngulo < Math.PI / 3) {
                    ((Personaje) e).recibirDanio(danio);
                }
            }
        }
    }

    // Consumo de eventos visuales
    public boolean consumirEventoGolpePesado() {
        boolean v = eventoGolpePesado;
        eventoGolpePesado = false;
        return v;
    }

    public boolean consumirEventoCorteNormal() {
        boolean v = eventoCorteNormal;
        eventoCorteNormal = false;
        return v;
    }

    // Getters de estado y animación
    public boolean isTieneEspada() { return tieneEspada; }
    public boolean isBloqueando() { return bloqueando; }
    public boolean isCargandoAtaque() { return cargandoAtaque; }
    public boolean isEstaMoviendose() { return velocidadVisual > 0.1; }
    public double getVelocidadVisual() { return velocidadVisual; }
    public double getCicloCaminata() { return cicloCaminata; }
    public double getTiempoIdle() { return tiempoIdle; }
    public TipoAnimacion getAnimacionActual() { return animacionActual; }
    public double getProgresoAnimacion() {
        return (duracionAnimacion > 0) ? Math.min(1.0, tiempoAnimacion / duracionAnimacion) : 0.0;
    }
    public double getEspadaX() { return espadaX; }
    public double getEspadaZ() { return espadaZ; }
    public double getTemporizadorEspada() { return temporizadorEspada; }
    public double getProgresoCarga() { return Math.min(1.0, tiempoCarga / 2.0); }
    public String getMensajeHUD() { return tiempoMensajeHUD > 0 ? mensajeHUD : ""; }
    public boolean estaCercaDeEspada() {
        return !tieneEspada && Math.hypot(this.x - espadaX, this.z - espadaZ) <= RADIO_RECOGIDA;
    }
}