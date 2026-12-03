package entidades;

public abstract class Entidad {
    public double x, y, z;
    public double rotacionY; // Ángulo hacia donde mira (en radianes)
    public double radioColision;

    public Entidad(double x, double y, double z, double radioColision) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.radioColision = radioColision;
    }

    public double distanciaA(Entidad otra) {
        double dx = this.x - otra.x;
        double dz = this.z - otra.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public abstract void actualizar(double deltaTiempo);
}