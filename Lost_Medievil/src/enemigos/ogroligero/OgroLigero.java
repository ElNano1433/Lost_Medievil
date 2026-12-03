package enemigos.ogroligero;

import enemigos.Enemigo;

public class OgroLigero extends Enemigo {

    public static final int MAX_EN_ARENA = 5;

    public OgroLigero(double x, double z) {
        // Nombre: "Ogro ligero"
        // Vida: 95
        // Velocidad: 4.6 (un poco más lenta que el Caballero, que va a 5.5)
        // Radio de colisión: 0.62 (tamaño humano robusto)
        // Daño: 12 normal, 17 crítico (1.0% probabilidad)
        // Rango de hachas: 1.85 | Cooldown de ataque: 1.35s
        super("Ogro ligero", x, z, 95, 4.6, 0.62, 12, 17, 1.0, 1.85, 1.35);
    }
}