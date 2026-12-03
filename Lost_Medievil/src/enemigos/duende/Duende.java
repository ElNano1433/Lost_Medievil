package enemigos.duende;

import enemigos.Enemigo;

public class Duende extends Enemigo {

    public static final int MAX_EN_ARENA = 12;

    public Duende(double x, double z) {
        // Nombre: "Duende"
        // Vida: 25
        // Velocidad: 6.8 (media-alta, más ágil que el Caballero que va a 5.5)
        // Radio de colisión: 0.42 (pequeño)
        // Daño: 5 normal, 9 crítico (1.0% probabilidad)
        // Rango de daga: 1.45 | Cooldown de ataque: 1.05s
        super("Duende", x, z, 25, 6.8, 0.42, 5, 9, 1.0, 1.45, 1.05);
    }
}