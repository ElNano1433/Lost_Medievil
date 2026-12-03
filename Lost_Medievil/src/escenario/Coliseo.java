package escenario;

import entidades.Entidad;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class Coliseo {
    public final double radioArena = 25.0;
    public final int segmentosMuro = 24;
    public final double alturaMuro = 5.0;
    public final List<Columna> columnas = new ArrayList<>();

    public static class Columna {
        public double x, z, radio, altura;
        public Columna(double x, double z, double radio, double altura) {
            this.x = x;
            this.z = z;
            this.radio = radio;
            this.altura = altura;
        }
    }

    public Coliseo() {
        // Colocar 8 columnas de piedra distribuidas en círculo dentro de la arena
        double radioAnilloColumnas = 14.0;
        for (int i = 0; i < 8; i++) {
            double angulo = (2 * Math.PI / 8) * i;
            double cx = Math.cos(angulo) * radioAnilloColumnas;
            double cz = Math.sin(angulo) * radioAnilloColumnas;
            columnas.add(new Columna(cx, cz, 1.1, 6.5));
        }
    }

    // Mantiene a cualquier entidad dentro de los muros y fuera de las columnas
    public void resolverColisiones(Entidad e) {
        // 1. Colisión con el muro circular exterior
        double distCentro = Math.hypot(e.x, e.z);
        double limiteMaximo = radioArena - e.radioColision;
        if (distCentro > limiteMaximo) {
            double angulo = Math.atan2(e.z, e.x);
            e.x = Math.cos(angulo) * limiteMaximo;
            e.z = Math.sin(angulo) * limiteMaximo;
        }

        // 2. Colisión con cada columna interior
        for (Columna col : columnas) {
            double dx = e.x - col.x;
            double dz = e.z - col.z;
            double dist = Math.hypot(dx, dz);
            double minDist = col.radio + e.radioColision;
            if (dist < minDist && dist > 0) {
                double solapamiento = minDist - dist;
                e.x += (dx / dist) * solapamiento;
                e.z += (dz / dist) * solapamiento;
            }
        }
    }
}