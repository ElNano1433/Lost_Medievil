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

    // Habilidad Especial: Inmunidad Divina
    private static final double DURACION_INMUNIDAD_DIVINA = 30.0;
    private int bajasParaEspecial = 7;
    private int bajasEspecialActuales = 0;
    private boolean inmunidadDivinaActiva = false;
    private double tiempoInmunidadDivina = 0.0;
    private double temporizadorDanioDivino = 0.0;
    private boolean eventoActivacionDivina = false;
    private boolean eventoPulsoDanioDivino = false;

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
        super("Caballero", x, z, 200, 100.0, 5.5); //stats
    }

    public int curarPorcentaje(double porcentaje) {
        if (!estaVivo()) return 0;
        int cantidad = (int) Math.round(vidaMaxima * porcentaje);
        int vidaAntes = vidaActual;
        vidaActual = Math.min(vidaMaxima, vidaActual + cantidad);
        return vidaActual - vidaAntes;
    }

    // Suma progreso a Inmunidad Divina solo si NO está activada
    public void registrarBajaEnemigo() {
        if (!inmunidadDivinaActiva && bajasEspecialActuales < bajasParaEspecial) {
            bajasEspecialActuales++;
            if (bajasEspecialActuales == bajasParaEspecial) {
                mostrarMensaje("¡INMUNIDAD DIVINA LISTA! Pulsa [E]");
            }
        }
    }

    public void activarInmunidadDivina() {
        if (!estaVivo() || inmunidadDivinaActiva) return;

        if (bajasEspecialActuales < bajasParaEspecial) {
            mostrarMensaje("Inmunidad Divina: " + bajasEspecialActuales + " / " + bajasParaEspecial + " bajas");
            return;
        }

        inmunidadDivinaActiva = true;
        tiempoInmunidadDivina = DURACION_INMUNIDAD_DIVINA;
        temporizadorDanioDivino = 0.0;
        bajasEspecialActuales = 0;
        bajasParaEspecial++; // Aumenta en +1 enemigo derrotado para el siguiente uso
        eventoActivacionDivina = true;
        mostrarMensaje("¡INMUNIDAD DIVINA ACTIVADA! (30s)");
    }

    private int calcularDanioCaballero(int danioBase) {
        if (!inmunidadDivinaActiva) {
            return calcularDanio(danioBase);
        }
        // Durante Inmunidad Divina: X10 probabilidad de crítico y X2 de daño total
        boolean critico = false;
        for (int i = 0; i < 10; i++) {
            if (calcularDanio(danioBase) > danioBase) {
                critico = true;
                break;
            }
        }
        int danioConCritico = critico ? (danioBase * 2) : danioBase;
        return danioConCritico * 2;
    }

    public double getTiempoCargaRequerido() {
        return inmunidadDivinaActiva ? 0.5 : 2.0;
    }

    public void mover(double avance, double lateral, double camYaw, double deltaTiempo) {
        if (avance != 0 || lateral != 0) {
            seMovioEnEsteFrame = true;

            if (cargandoAtaque || tiempoCarga > 0.0) {
                if (tiempoCarga > 0.25) {
                    mostrarMensaje("Carga pesada cancelada al moverte");
                }
                cargandoAtaque = false;
                tiempoCarga = 0.0;
            }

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
        // Inmortalidad absoluta durante Inmunidad Divina
        if (inmunidadDivinaActiva) {
            return;
        }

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

        // 0. Temporizador de Inmunidad Divina y daño por segundo en área
        if (inmunidadDivinaActiva) {
            tiempoInmunidadDivina -= deltaTiempo;
            temporizadorDanioDivino += deltaTiempo;

            if (temporizadorDanioDivino >= 1.0) {
                temporizadorDanioDivino -= 1.0;
                eventoPulsoDanioDivino = true;
            }

            if (tiempoInmunidadDivina <= 0) {
                inmunidadDivinaActiva = false;
                tiempoInmunidadDivina = 0.0;
                temporizadorDanioDivino = 0.0;
                mostrarMensaje("Inmunidad Divina terminada (Próx.: " + bajasParaEspecial + " bajas)");
            }
        }

        // 1. Control de carga del ataque pesado (2.0s normal, 0.5s con Inmunidad Divina)
        if (botonAtaquePresionado && tieneEspada && !bloqueando) {
            if (!seMovioEnEsteFrame) {
                tiempoCarga += deltaTiempo;
                cargandoAtaque = (tiempoCarga > 0.12);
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

        int multDivino = inmunidadDivinaActiva ? 2 : 1;

        if (!tieneEspada) {
            // ATAQUE SIN ESPADA: 5 daño (10 crítico) -> X2 en Inmunidad Divina
            if (resistenciaActual >= 1.0) {
                resistenciaActual -= 1.0;
                int danio = calcularDanioCaballero(5);
                boolean esCritico = danio > 5 * multDivino;
                aplicarDanioCuerpoACuerpo(enemigos, 2.0, danio);
                iniciarAnimacion(TipoAnimacion.PUNIO, 0.28);
                mostrarMensaje(esCritico ? "¡PUÑETAZO CRÍTICO! (" + danio + ")" : "Puñetazo (" + danio + ")");
            }
        } else {
            double reqCarga = getTiempoCargaRequerido();
            if (tiempoCarga >= reqCarga && resistenciaActual >= 33.0) {
                // ATAQUE PESADO (2.0s normal / 0.5s divino): 125 daño (250 crítico) -> X2 en Inmunidad Divina
                resistenciaActual -= 33.0;
                int danio = calcularDanioCaballero(125);
                boolean esCritico = danio > 125 * multDivino;
                aplicarDanioCuerpoACuerpo(enemigos, 3.4, danio);
                iniciarAnimacion(TipoAnimacion.PESADO, 0.55);
                eventoGolpePesado = true;
                mostrarMensaje(esCritico ? "¡ATAQUE PESADO CRÍTICO! (" + danio + ")" : "¡ATAQUE PESADO! (" + danio + ")");
            } else if (resistenciaActual >= 1.0) {
                // ATAQUE NORMAL: 15 daño (30 crítico) -> X2 en Inmunidad Divina
                resistenciaActual -= 1.0;
                int danio = calcularDanioCaballero(15);
                boolean esCritico = danio > 15 * multDivino;
                aplicarDanioCuerpoACuerpo(enemigos, 2.6, danio);
                iniciarAnimacion(TipoAnimacion.NORMAL, 0.32);
                eventoCorteNormal = true;
                mostrarMensaje(esCritico ? "¡CORTE CRÍTICO! (" + danio + ")" : "Corte normal (" + danio + ")");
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

            int multDivino = inmunidadDivinaActiva ? 2 : 1;
            int danio = calcularDanioCaballero(40);
            boolean esCritico = danio > 40 * multDivino;

            if (objetivoMasCercano instanceof Personaje) {
                ((Personaje) objetivoMasCercano).recibirDanio(danio);
            }

            this.espadaX = objetivoMasCercano.x;
            this.espadaZ = objetivoMasCercano.z;
            iniciarAnimacion(TipoAnimacion.NORMAL, 0.30);
            mostrarMensaje(esCritico ? "¡ESPADA CRÍTICA! (" + danio + ")" : "¡Espada lanzada! (" + danio + ")");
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
        this.tiempoMensajeHUD = 2.2;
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

    // Consumo de eventos visuales y de habilidad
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

    public boolean consumirEventoActivacionDivina() {
        boolean v = eventoActivacionDivina;
        eventoActivacionDivina = false;
        return v;
    }

    public boolean consumirEventoPulsoDanioDivino() {
        boolean v = eventoPulsoDanioDivino;
        eventoPulsoDanioDivino = false;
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
    public double getProgresoCarga() {
        return Math.min(1.0, tiempoCarga / getTiempoCargaRequerido());
    }
    public String getMensajeHUD() { return tiempoMensajeHUD > 0 ? mensajeHUD : ""; }
    public boolean estaCercaDeEspada() {
        return !tieneEspada && Math.hypot(this.x - espadaX, this.z - espadaZ) <= RADIO_RECOGIDA;
    }

    // Getters de Inmunidad Divina
    public boolean isInmunidadDivinaActiva() { return inmunidadDivinaActiva; }
    public double getTiempoInmunidadDivina() { return tiempoInmunidadDivina; }
    public double getDuracionInmunidadDivina() { return DURACION_INMUNIDAD_DIVINA; }
    public int getBajasEspecialActuales() { return bajasEspecialActuales; }
    public int getBajasParaEspecial() { return bajasParaEspecial; }
    public boolean isEspecialListo() {
        return !inmunidadDivinaActiva && bajasEspecialActuales >= bajasParaEspecial;
    }
}