package motor;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class FondoEpicoMenu {

    // Recursos cacheados del modo PATATA (animación clásica del menú original)
    private static final Color PATATA_FONDO_SUP = new Color(20, 18, 26);
    private static final Color PATATA_FONDO_INF = new Color(42, 26, 22);
    private static final Color PATATA_BORDE = new Color(180, 145, 65, 110);
    private static final Stroke PATATA_STROKE = new BasicStroke(2f);
    private static final int CANTIDAD_CHISPAS_PATATA = 45;

    private static class ChispaPatata {
        double x, y, vy, vx, tamano;
        Color color;
    }

    private static class ChispaForja {
        double x, y;
        double prevX, prevY;
        double vx, vy;
        double tamano;
        double alpha;
        double profundidad; // 0.35 (fondo) a 1.0 (primer plano)
        double fase;
        int tipo; // 0 = chispa blanca-dorada, 1 = pavesa ámbar-naranja, 2 = ceniza
    }

    private static class FocoCalor {
        double x, y;
        double radioBase;
        double frecuencia;
        double fase;
        double intensidad;
    }

    private static class LlamaCarbon {
        double x, y;
        double ancho;
        double altoBase;
        double fase;
        double velocidad;
        boolean esAzul;
    }

    private static class BocanadaHumo {
        double x, y;
        double vx, vy;
        double radio;
        float alpha;
        double fase;
    }

    private final int ancho;
    private final int alto;
    private final int margenParalaje = 48;

    private final Random random = new Random();
    private final List<ChispaPatata> chispasPatata = new ArrayList<>();
    private final GradientPaint fondoPatata;

    private final List<ChispaForja> particulas = new ArrayList<>();
    private final List<FocoCalor> focosCalor = new ArrayList<>();
    private final List<LlamaCarbon> llamasCarbon = new ArrayList<>();
    private final List<BocanadaHumo> humos = new ArrayList<>();

    private double tiempo = 0.0;
    private double paralajeX = 0.0;
    private double paralajeY = 0.0;

    // Ciclo automático del fuelle avivando el carbón
    private double temporizadorFuelle = 2.4;
    private double intensidadFuelle = 0.0;
    private double objetivoFuelle = 0.0;

    // Capas pre-renderizadas para NORMAL y PLUS_ULTRA
    private final BufferedImage capaCamaraLadrillo;
    private final BufferedImage capaLechoCarbones;
    private final BufferedImage capaMarcoForja;

    private Motor3D.CalidadGrafica calidad = Motor3D.CalidadGrafica.NORMAL;

    public FondoEpicoMenu(int ancho, int alto) {
        this.ancho = ancho;
        this.alto = alto;
        this.fondoPatata = new GradientPaint(0, 0, PATATA_FONDO_SUP, 0, alto, PATATA_FONDO_INF);

        for (int i = 0; i < CANTIDAD_CHISPAS_PATATA; i++) {
            chispasPatata.add(crearChispaPatata(true));
        }

        inicializarFocosCalor();
        inicializarLlamasCarbon();

        this.capaCamaraLadrillo = generarCapaCamaraLadrillo();
        this.capaLechoCarbones = generarCapaLechoCarbones();
        this.capaMarcoForja = generarCapaMarcoForja();

        for (int i = 0; i < 140; i++) {
            particulas.add(crearParticula(true, false));
        }

        for (int i = 0; i < 16; i++) {
            BocanadaHumo h = new BocanadaHumo();
            h.x = ancho * 0.24 + random.nextDouble() * (ancho * 0.52);
            h.y = random.nextDouble() * alto;
            h.vx = (random.nextDouble() - 0.5) * 14.0;
            h.vy = 20.0 + random.nextDouble() * 25.0;
            h.radio = 85.0 + random.nextDouble() * 115.0;
            h.alpha = (float) (0.045 + random.nextDouble() * 0.06);
            h.fase = random.nextDouble() * Math.PI * 2.0;
            humos.add(h);
        }
    }

    private ChispaPatata crearChispaPatata(boolean aleatoriaEnY) {
        ChispaPatata c = new ChispaPatata();
        c.x = random.nextDouble() * ancho;
        c.y = aleatoriaEnY ? random.nextDouble() * alto : alto + 10;
        c.vy = 0.6 + random.nextDouble() * 1.4;
        c.vx = (random.nextDouble() - 0.5) * 0.5;
        c.tamano = 2 + random.nextDouble() * 3.5;
        int alpha = (int) (80 + random.nextDouble() * 140);
        c.color = new Color(255, 180, 70, alpha);
        return c;
    }

    public void setCalidad(Motor3D.CalidadGrafica calidad) {
        if (calidad != null) {
            this.calidad = calidad;
        }
    }

    public int getCantidadParticulas() {
        switch (calidad) {
            case PATATA:
                return chispasPatata.size();
            case PLUS_ULTRA:
                return particulas.size();
            case NORMAL:
            default:
                return 98;
        }
    }

    private void inicializarFocosCalor() {
        focosCalor.clear();
        double centroX = ancho * 0.5;
        for (int i = 0; i < 54; i++) {
            double norm = (random.nextDouble() - 0.5) * 2.0;
            double x = centroX + norm * (ancho * 0.44);
            double alturaMonticulo = Math.cos(norm * Math.PI * 0.46) * 90.0;
            double baseY = alto - 44.0 - alturaMonticulo + (random.nextDouble() - 0.35) * 58.0;

            FocoCalor f = new FocoCalor();
            f.x = x;
            f.y = Math.min(alto - 12.0, baseY);
            f.radioBase = 22.0 + (1.0 - Math.abs(norm)) * 40.0 + random.nextDouble() * 22.0;
            f.frecuencia = 1.6 + random.nextDouble() * 3.4;
            f.fase = random.nextDouble() * Math.PI * 2.0;
            f.intensidad = Math.max(0.28, 1.0 - Math.abs(norm) * 0.62);
            focosCalor.add(f);
        }
    }

    private void inicializarLlamasCarbon() {
        llamasCarbon.clear();
        double centroX = ancho * 0.5;
        for (int i = 0; i < 22; i++) {
            double norm = (random.nextDouble() - 0.5) * 1.45;
            double x = centroX + norm * (ancho * 0.30);
            double alturaMonticulo = Math.cos(Math.min(1.0, Math.abs(norm)) * Math.PI * 0.46) * 86.0;
            double y = alto - 52.0 - alturaMonticulo + (random.nextDouble() - 0.5) * 22.0;

            LlamaCarbon l = new LlamaCarbon();
            l.x = x;
            l.y = y;
            l.ancho = 14.0 + random.nextDouble() * 18.0;
            l.altoBase = 24.0 + (1.0 - Math.abs(norm)) * 34.0 + random.nextDouble() * 18.0;
            l.fase = random.nextDouble() * Math.PI * 2.0;
            l.velocidad = 5.5 + random.nextDouble() * 4.5;
            l.esAzul = (Math.abs(norm) < 0.48 && random.nextDouble() < 0.48);
            llamasCarbon.add(l);
        }
    }

    public void actualizar(double dt, Point ratonPos) {
        // Modo PATATA: animación original ligera (misma velocidad que el antiguo Timer de 30 ms)
        if (calidad == Motor3D.CalidadGrafica.PATATA) {
            double factorTick = dt * (1000.0 / 30.0);
            for (int i = 0; i < chispasPatata.size(); i++) {
                ChispaPatata c = chispasPatata.get(i);
                c.x += c.vx * factorTick;
                c.y -= c.vy * factorTick;
                if (c.y < -10) {
                    chispasPatata.set(i, crearChispaPatata(false));
                }
            }
            return;
        }

        tiempo += dt;

        // Paralaje suavizado según posición del ratón
        double objetivoX = 0.0;
        double objetivoY = 0.0;
        if (ratonPos != null && ratonPos.x >= 0 && ratonPos.y >= 0) {
            objetivoX = ((ratonPos.x / (double) ancho) - 0.5) * 2.0;
            objetivoY = ((ratonPos.y / (double) alto) - 0.5) * 2.0;
        }
        double suavizado = Math.min(1.0, dt * 4.5);
        paralajeX += (objetivoX - paralajeX) * suavizado;
        paralajeY += (objetivoY - paralajeY) * suavizado;

        // Ciclo del fuelle de la forja
        temporizadorFuelle -= dt;
        if (temporizadorFuelle <= 0.0) {
            if (objetivoFuelle < 0.5) {
                objetivoFuelle = 0.78 + random.nextDouble() * 0.22;
                temporizadorFuelle = 1.45 + random.nextDouble() * 0.75;
                impulsarRafagaChispas();
            } else {
                objetivoFuelle = 0.0;
                temporizadorFuelle = 3.6 + random.nextDouble() * 3.2;
            }
        }
        double velFuelle = (objetivoFuelle > intensidadFuelle) ? 2.5 : 0.85;
        intensidadFuelle += (objetivoFuelle - intensidadFuelle) * Math.min(1.0, dt * velFuelle);

        // Movimiento del humo hacia el tiro superior
        for (BocanadaHumo h : humos) {
            h.y -= h.vy * dt;
            h.x += (h.vx + Math.sin(tiempo * 0.9 + h.fase) * 12.0) * dt;
            if (h.y + h.radio < -40) {
                h.y = alto - 90 + random.nextDouble() * 50;
                h.x = ancho * 0.22 + random.nextDouble() * (ancho * 0.56);
            }
        }

        // Física de chispas, pavesas y ceniza
        int limite = getCantidadParticulas();
        for (int i = 0; i < limite; i++) {
            ChispaForja c = particulas.get(i);
            c.prevX = c.x;
            c.prevY = c.y;

            double factorCalor = 1.0 + intensidadFuelle * 0.55;
            double turbulencia = Math.sin(tiempo * 2.4 + c.fase + c.y * 0.015) * (c.tipo == 0 ? 44.0 : 22.0);
            double tiroChimenea = ((ancho * 0.5) - c.x) * 0.14 * dt;

            c.vx += tiroChimenea;
            c.x += (c.vx + turbulencia * c.profundidad) * dt;
            c.y -= c.vy * factorCalor * dt;

            if (c.y < -35 || c.x < -70 || c.x > ancho + 70) {
                particulas.set(i, crearParticula(false, intensidadFuelle > 0.45));
            }
        }
    }

    private void impulsarRafagaChispas() {
        int limite = getCantidadParticulas();
        int recicladas = 0;
        for (int i = 0; i < limite && recicladas < 26; i++) {
            ChispaForja c = particulas.get(i);
            if (c.y < alto * 0.36) {
                particulas.set(i, crearParticula(false, true));
                recicladas++;
            }
        }
    }

    public void dibujar(Graphics2D g2, boolean pantallaSecundaria) {
        if (calidad == Motor3D.CalidadGrafica.PATATA) {
            dibujarModoPatata(g2);
            return;
        }

        Paint paintOrig = g2.getPaint();
        Composite compOrig = g2.getComposite();
        Stroke strokeOrig = g2.getStroke();

        boolean modoPlusUltra = (calidad == Motor3D.CalidadGrafica.PLUS_ULTRA);

        // 1. Fondo base cálido muy oscuro
        g2.setColor(new Color(14, 7, 6));
        g2.fillRect(0, 0, ancho, alto);

        // 2. Pared trasera de ladrillo refractario en tonos terracota y óxido
        int offCamX = (int) (-margenParalaje - paralajeX * 8.0);
        int offCamY = (int) (-margenParalaje * 0.5 - paralajeY * 4.0);
        g2.drawImage(capaCamaraLadrillo, offCamX, offCamY, null);

        // 3. Resplandor volumétrico multicapa del horno
        dibujarResplandorHorno(g2);

        // 4. Humo ascendente con tinte cobrizo en la base
        dibujarHumo(g2);

        // 5. Ondas de aire caliente ascendente
        dibujarOndasCalor(g2, modoPlusUltra);

        // 6. Chispas de fondo
        dibujarParticulas(g2, false);

        // 7. Lecho de carbones con ceniza, grietas vivas, llamas de carbón y espada al rojo vivo
        int offBrasasX = (int) (-margenParalaje - paralajeX * 16.0);
        int offBrasasY = (int) (-paralajeY * 7.0);
        dibujarPulsoBrasasInferior(g2, offBrasasX + margenParalaje, offBrasasY);
        g2.drawImage(capaLechoCarbones, offBrasasX, offBrasasY, null);
        dibujarGrietasIncandescentes(g2, offBrasasX + margenParalaje, offBrasasY);
        dibujarLlamasCarbon(g2, offBrasasX + margenParalaje, offBrasasY);
        dibujarEspadaEnForja(g2, offBrasasX + margenParalaje, offBrasasY);

        // 8. Chispas y pavesas en primer plano
        dibujarParticulas(g2, true);

        // 9. Marco frontal de piedra y hierro forjado
        int offMarcoX = (int) (-margenParalaje - paralajeX * 26.0);
        int offMarcoY = (int) (-margenParalaje * 0.4 - paralajeY * 10.0);
        g2.drawImage(capaMarcoForja, offMarcoX, offMarcoY, null);
        dibujarReflejosArcoFrontal(g2, offMarcoX + margenParalaje, offMarcoY);

        // 10. Viñeta cinematográfica para mantener el contraste con botones y texto
        dibujarVineta(g2, pantallaSecundaria);

        g2.setPaint(paintOrig);
        g2.setComposite(compOrig);
        g2.setStroke(strokeOrig);
    }

    private void dibujarModoPatata(Graphics2D g2) {
        Paint paintOrig = g2.getPaint();
        Stroke strokeOrig = g2.getStroke();

        g2.setPaint(fondoPatata);
        g2.fillRect(0, 0, ancho, alto);

        g2.setColor(PATATA_BORDE);
        g2.setStroke(PATATA_STROKE);
        g2.drawRect(24, 24, ancho - 48, alto - 48);
        g2.drawRect(30, 30, ancho - 60, alto - 60);

        for (ChispaPatata c : chispasPatata) {
            g2.setColor(c.color);
            int tam = (int) c.tamano;
            g2.fillOval((int) c.x, (int) c.y, tam, tam);
        }

        g2.setPaint(paintOrig);
        g2.setStroke(strokeOrig);
    }

    private void dibujarResplandorHorno(Graphics2D g2) {
        double pulso = 0.5 + 0.5 * Math.sin(tiempo * 2.6) * Math.cos(tiempo * 1.7);
        double calor = Math.min(1.0, 0.48 + pulso * 0.24 + intensidadFuelle * 0.45);

        float cx = (float) (ancho * 0.5 - paralajeX * 12.0);
        float cy = (float) (alto - 90.0 - paralajeY * 6.0);
        float radioExterior = (float) (580.0 + calor * 100.0);

        RadialGradientPaint luzAmbiente = new RadialGradientPaint(
                new Point2D.Float(cx, cy),
                radioExterior,
                new float[]{0.0f, 0.26f, 0.58f, 0.85f, 1.0f},
                new Color[]{
                        new Color(255, clamp((int) (205 + calor * 48)), clamp((int) (80 + calor * 95)), clamp((int) (190 + calor * 50))),
                        new Color(250, 112, 26, clamp((int) (145 + calor * 40))),
                        new Color(185, 42, 16, clamp((int) (85 + calor * 28))),
                        new Color(75, 16, 14, 35),
                        new Color(15, 6, 6, 0)
                }
        );
        g2.setPaint(luzAmbiente);
        g2.fillRect(0, 0, ancho, alto);
    }

    private void dibujarPulsoBrasasInferior(Graphics2D g2, int offX, int offY) {
        double calor = 0.5 + 0.5 * Math.sin(tiempo * 3.4) + intensidadFuelle * 0.6;
        float cx = ancho * 0.5f + offX;
        float cy = alto - 52f + offY;
        float radio = (float) (375.0 + calor * 48.0);

        RadialGradientPaint nucleo = new RadialGradientPaint(
                new Point2D.Float(cx, cy),
                radio,
                new float[]{0.0f, 0.42f, 0.82f, 1.0f},
                new Color[]{
                        new Color(255, 250, 195, clamp((int) (220 + intensidadFuelle * 35))),
                        new Color(255, 140, 32, 225),
                        new Color(190, 36, 12, 185),
                        new Color(40, 10, 8, 0)
                }
        );
        g2.setPaint(nucleo);
        g2.fillRect(0, alto - 275, ancho, 275);
    }

    private void dibujarGrietasIncandescentes(Graphics2D g2, int offX, int offY) {
        for (FocoCalor f : focosCalor) {
            double onda = 0.5 + 0.5 * Math.sin(tiempo * f.frecuencia + f.fase);
            double nivel = Math.min(1.0, (onda * 0.65 + intensidadFuelle * 0.65) * f.intensidad);
            if (nivel < 0.12) continue;

            float rx = (float) (f.x + offX);
            float ry = (float) (f.y + offY);
            float radio = (float) Math.max(8.0, f.radioBase * (0.82 + nivel * 0.42));

            Color centro = (nivel > 0.68)
                    ? new Color(255, 246, 180, clamp((int) (nivel * 195)))
                    : new Color(255, 136, 30, clamp((int) (nivel * 170)));
            Color medio = new Color(235, 62, 16, clamp((int) (nivel * 105)));

            RadialGradientPaint gp = new RadialGradientPaint(
                    new Point2D.Float(rx, ry),
                    radio,
                    new float[]{0.0f, 0.52f, 1.0f},
                    new Color[]{centro, medio, new Color(120, 20, 8, 0)}
            );
            g2.setPaint(gp);
            g2.fillOval((int) (rx - radio), (int) (ry - radio * 0.68), (int) (radio * 2), (int) (radio * 1.36));
        }
    }

    private void dibujarLlamasCarbon(Graphics2D g2, int offX, int offY) {
        for (LlamaCarbon l : llamasCarbon) {
            double oscilacion = Math.sin(tiempo * l.velocidad + l.fase);
            double escala = (0.75 + 0.25 * oscilacion) * (0.85 + intensidadFuelle * 0.55);
            double altura = l.altoBase * escala;
            double inclinacion = Math.sin(tiempo * 3.8 + l.fase) * 8.0;

            double bx = l.x + offX;
            double by = l.y + offY;

            GeneralPath lengua = new GeneralPath();
            lengua.moveTo(bx - l.ancho * 0.5, by);
            lengua.curveTo(
                    bx - l.ancho * 0.55, by - altura * 0.45,
                    bx - l.ancho * 0.15 + inclinacion * 0.5, by - altura * 0.80,
                    bx + inclinacion, by - altura
            );
            lengua.curveTo(
                    bx + l.ancho * 0.15 + inclinacion * 0.5, by - altura * 0.78,
                    bx + l.ancho * 0.55, by - altura * 0.42,
                    bx + l.ancho * 0.5, by
            );
            lengua.closePath();

            if (l.esAzul) {
                int alphaAzul = clamp((int) (95 + intensidadFuelle * 75));
                GradientPaint gpAzul = new GradientPaint(
                        (float) bx, (float) by, new Color(65, 155, 255, alphaAzul),
                        (float) bx, (float) (by - altura), new Color(140, 215, 255, 0)
                );
                g2.setPaint(gpAzul);
            } else {
                int alphaCalida = clamp((int) (130 + intensidadFuelle * 65));
                GradientPaint gpCalida = new GradientPaint(
                        (float) bx, (float) by, new Color(255, 165, 42, alphaCalida),
                        (float) bx, (float) (by - altura), new Color(255, 70, 15, 0)
                );
                g2.setPaint(gpCalida);
            }
            g2.fill(lengua);
        }
    }

    private void dibujarEspadaEnForja(Graphics2D g2, int offX, int offY) {
        AffineTransform txOrig = g2.getTransform();

        double pivotX = ancho * 0.67 + offX;
        double pivotY = alto - 122.0 + offY;
        g2.translate(pivotX, pivotY);
        g2.rotate(Math.toRadians(154));

        int largoHoja = 248;
        int anchoHoja = 23;

        float radioCalorEspada = (float) (125.0 + intensidadFuelle * 34.0);
        RadialGradientPaint haloAcero = new RadialGradientPaint(
                new Point2D.Float(largoHoja * 0.68f, 0f),
                radioCalorEspada,
                new float[]{0.0f, 0.52f, 1.0f},
                new Color[]{
                        new Color(255, 185, 65, clamp((int) (95 + intensidadFuelle * 50))),
                        new Color(225, 68, 18, 45),
                        new Color(80, 15, 5, 0)
                }
        );
        g2.setPaint(haloAcero);
        g2.fillOval((int) (largoHoja * 0.68 - radioCalorEspada), (int) (-radioCalorEspada),
                (int) (radioCalorEspada * 2), (int) (radioCalorEspada * 2));

        GeneralPath hoja = new GeneralPath();
        hoja.moveTo(0, -anchoHoja / 2.0);
        hoja.lineTo(largoHoja - 35, -anchoHoja * 0.38);
        hoja.lineTo(largoHoja, 0);
        hoja.lineTo(largoHoja - 35, anchoHoja * 0.38);
        hoja.lineTo(0, anchoHoja / 2.0);
        hoja.closePath();

        Color puntaCaliente = (intensidadFuelle > 0.35)
                ? new Color(255, 252, 210)
                : new Color(255, 224, 130);

        LinearGradientPaint tempMetal = new LinearGradientPaint(
                0f, 0f, largoHoja, 0f,
                new float[]{0.0f, 0.26f, 0.55f, 0.82f, 1.0f},
                new Color[]{
                        new Color(52, 46, 50),
                        new Color(145, 28, 20),
                        new Color(240, 92, 24),
                        new Color(255, 185, 55),
                        puntaCaliente
                }
        );
        g2.setPaint(tempMetal);
        g2.fill(hoja);

        // Bisel del filo superior y canal central
        g2.setStroke(new BasicStroke(1.4f));
        g2.setColor(new Color(255, 215, 135, 135));
        g2.drawLine(6, -anchoHoja / 2 + 2, largoHoja - 35, (int) (-anchoHoja * 0.36));

        g2.setStroke(new BasicStroke(2.4f));
        g2.setColor(new Color(255, 242, 185, 130));
        g2.drawLine(14, 0, largoHoja - 44, 0);

        // Guarda, empuñadura de cuero anillada y pomo
        g2.setColor(new Color(32, 25, 24));
        g2.fillRoundRect(-10, -29, 12, 58, 4, 4);

        g2.setColor(new Color(44, 24, 20));
        g2.fillRect(-60, -6, 50, 12);
        g2.setColor(new Color(22, 12, 10));
        for (int gx = -54; gx <= -16; gx += 7) {
            g2.drawLine(gx, -6, gx, 6);
        }

        g2.setColor(new Color(38, 30, 28));
        g2.fillOval(-73, -10, 17, 20);
        g2.setColor(new Color(215, 125, 52, 130));
        g2.drawArc(-72, -9, 15, 18, 200, 150);

        g2.setStroke(new BasicStroke(1.8f));
        g2.setColor(new Color(255, 145, 52, 185));
        g2.drawLine(2, -27, 2, 27);

        g2.setTransform(txOrig);
    }

    private void dibujarOndasCalor(Graphics2D g2, boolean modoPlusUltra) {
        int columnas = modoPlusUltra ? 9 : 5;
        double inicioX = ancho * 0.24;
        double pasoX = (ancho * 0.52) / (columnas - 1);

        for (int i = 0; i < columnas; i++) {
            double baseX = inicioX + i * pasoX - paralajeX * 14.0;
            GeneralPath onda = new GeneralPath();
            double yInicio = alto - 135.0;
            double yFin = 175.0;
            int pasos = 14;

            onda.moveTo(baseX, yInicio);
            for (int p = 1; p <= pasos; p++) {
                double t = p / (double) pasos;
                double py = yInicio - t * (yInicio - yFin);
                double amp = (10.0 + t * 18.0) * (1.0 + intensidadFuelle * 0.35);
                double px = baseX + Math.sin(tiempo * 3.6 - t * 6.5 + i * 1.3) * amp;
                onda.lineTo(px, py);
            }

            int alpha = clamp((int) (15 + intensidadFuelle * 15));
            g2.setStroke(new BasicStroke(modoPlusUltra ? 14f : 10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(255, 170, 72, alpha));
            g2.draw(onda);
        }
    }

    private void dibujarHumo(Graphics2D g2) {
        for (BocanadaHumo h : humos) {
            float cx = (float) (h.x - paralajeX * 12.0);
            float cy = (float) h.y;
            float r = (float) Math.max(10.0, h.radio);

            double factorAltura = Math.max(0.0, Math.min(1.0, cy / (double) alto));
            int red = clamp((int) (42 + factorAltura * 105));
            int green = clamp((int) (30 + factorAltura * 42));
            int blue = clamp((int) (32 + factorAltura * 12));
            int alpha = clamp((int) (h.alpha * 255 * Math.sin(factorAltura * Math.PI)));
            if (alpha <= 2) continue;

            RadialGradientPaint gp = new RadialGradientPaint(
                    new Point2D.Float(cx, cy),
                    r,
                    new float[]{0.0f, 1.0f},
                    new Color[]{
                            new Color(red, green, blue, alpha),
                            new Color(red, green, blue, 0)
                    }
            );
            g2.setPaint(gp);
            g2.fillOval((int) (cx - r), (int) (cy - r * 0.7), (int) (r * 2), (int) (r * 1.4));
        }
    }

    private void dibujarParticulas(Graphics2D g2, boolean primerPlano) {
        int limite = getCantidadParticulas();
        for (int i = 0; i < limite; i++) {
            ChispaForja c = particulas.get(i);
            boolean esCercana = c.profundidad >= 0.72;
            if (esCercana != primerPlano) continue;

            double desvanecer = Math.min(1.0, Math.max(0.0, (c.y + 25.0) / 150.0));
            double parpadeo = 0.72 + 0.28 * Math.sin(tiempo * 11.0 + c.fase);
            int alpha = clamp((int) (c.alpha * desvanecer * parpadeo));
            if (alpha <= 3) continue;

            int px = (int) (c.x - paralajeX * 26.0 * c.profundidad);
            int py = (int) (c.y - paralajeY * 11.0 * c.profundidad);

            if (c.tipo == 2) {
                g2.setColor(new Color(128, 114, 108, alpha / 2));
                int sz = Math.max(2, (int) c.tamano);
                g2.fillOval(px, py, sz, sz);
                continue;
            }

            if (c.tipo == 0 || primerPlano) {
                int pPrevX = (int) (c.prevX - paralajeX * 26.0 * c.profundidad);
                int pPrevY = (int) (c.prevY - paralajeY * 11.0 * c.profundidad);
                g2.setStroke(new BasicStroke((float) Math.max(1.1, c.tamano * 0.45), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.setColor(new Color(255, 132, 32, clamp((int) (alpha * 0.68))));
                g2.drawLine(pPrevX, pPrevY, px, py);
            }

            int haloSz = (int) (c.tamano * 2.9);
            g2.setColor(new Color(255, 112, 24, alpha / 3));
            g2.fillOval(px - haloSz / 2, py - haloSz / 2, haloSz, haloSz);

            int sz = Math.max(2, (int) c.tamano);
            Color core = (c.tipo == 0)
                    ? new Color(255, 248, 195, alpha)
                    : new Color(255, 182, 58, alpha);
            g2.setColor(core);
            g2.fillOval(px - sz / 2, py - sz / 2, sz, sz);
        }
    }

    private void dibujarReflejosArcoFrontal(Graphics2D g2, int offX, int offY) {
        double pulso = 0.5 + 0.5 * Math.sin(tiempo * 3.1) + intensidadFuelle * 0.45;
        int alpha = clamp((int) (65 + pulso * 55));

        int w = ancho;
        GeneralPath brilloInterno = new GeneralPath();
        brilloInterno.moveTo(78 + offX, alto + offY);
        brilloInterno.lineTo(92 + offX, 235 + offY);
        brilloInterno.quadTo(w * 0.5 + offX, 42 + offY, w - 92 + offX, 235 + offY);
        brilloInterno.lineTo(w - 78 + offX, alto + offY);

        g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(new Color(255, 138, 42, alpha));
        g2.draw(brilloInterno);
    }

    private void dibujarVineta(Graphics2D g2, boolean pantallaSecundaria) {
        float radio = Math.max(ancho, alto) * 0.75f;
        int bordeAlpha = pantallaSecundaria ? 220 : 178;
        int centroAlpha = pantallaSecundaria ? 112 : 20;

        RadialGradientPaint vineta = new RadialGradientPaint(
                new Point2D.Float(ancho * 0.5f, alto * 0.44f),
                radio,
                new float[]{0.0f, 0.56f, 1.0f},
                new Color[]{
                        new Color(10, 5, 5, centroAlpha),
                        new Color(14, 7, 7, (centroAlpha + bordeAlpha) / 2),
                        new Color(6, 3, 3, bordeAlpha)
                }
        );
        g2.setPaint(vineta);
        g2.fillRect(0, 0, ancho, alto);
    }

    private ChispaForja crearParticula(boolean aleatoriaEnY, boolean rafagaFuelle) {
        ChispaForja c = new ChispaForja();
        c.profundidad = 0.35 + random.nextDouble() * 0.65;

        double rTipo = random.nextDouble();
        if (rafagaFuelle || rTipo < 0.46) {
            c.tipo = 0;
        } else if (rTipo < 0.85) {
            c.tipo = 1;
        } else {
            c.tipo = 2;
        }

        double dispersion = (random.nextDouble() - 0.5) * (ancho * 0.72);
        c.x = (ancho * 0.5) + dispersion;
        c.y = aleatoriaEnY
                ? random.nextDouble() * alto
                : alto - 45 - random.nextDouble() * 75;

        c.prevX = c.x;
        c.prevY = c.y;

        double multVel = rafagaFuelle ? 1.45 : 1.0;
        c.vx = (random.nextDouble() - 0.5) * (c.tipo == 0 ? 68.0 : 32.0) * c.profundidad;
        c.vy = ((c.tipo == 0 ? 95.0 : 42.0) + random.nextDouble() * 95.0) * c.profundidad * multVel;
        c.tamano = (c.tipo == 0 ? 1.8 + random.nextDouble() * 2.4 : 2.2 + random.nextDouble() * 3.8) * c.profundidad;
        c.alpha = 145 + random.nextDouble() * 110;
        c.fase = random.nextDouble() * Math.PI * 2.0;
        return c;
    }

    private BufferedImage generarCapaCamaraLadrillo() {
        int w = ancho + margenParalaje * 2;
        int h = alto + margenParalaje;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setColor(new Color(18, 10, 9));
        g.fillRect(0, 0, w, h);

        int altoFila = 32;
        int anchoLadrillo = 74;
        Random rnd = new Random(42L);

        for (int fila = 0; fila < h / altoFila + 2; fila++) {
            int y = fila * altoFila;
            double factorCalor = Math.max(0.0, (y / (double) h));
            int offsetFila = (fila % 2 == 0) ? 0 : anchoLadrillo / 2;

            for (int col = -1; col < w / anchoLadrillo + 2; col++) {
                int x = col * anchoLadrillo + offsetFila;
                int varTono = rnd.nextInt(18) - 9;
                boolean ladrilloRojizo = (rnd.nextDouble() < 0.35);

                int r = clamp((int) (32 + factorCalor * 68 + varTono + (ladrilloRojizo ? 14 : 0)));
                int gr = clamp((int) (16 + factorCalor * 24 + varTono / 2));
                int b = clamp((int) (14 + factorCalor * 9));

                g.setColor(new Color(r, gr, b));
                g.fillRoundRect(x + 2, y + 2, anchoLadrillo - 4, altoFila - 4, 4, 4);

                g.setColor(new Color(10, 5, 5, 65));
                g.fillOval(x + 10 + rnd.nextInt(36), y + 7 + rnd.nextInt(14), 8, 5);

                if (factorCalor > 0.28) {
                    int alphaBorde = clamp((int) ((factorCalor - 0.28) * 125));
                    g.setColor(new Color(245, 112, 34, alphaBorde));
                    g.drawLine(x + 4, y + altoFila - 3, x + anchoLadrillo - 5, y + altoFila - 3);
                }
            }
        }

        GradientPaint hollin = new GradientPaint(
                0, 0, new Color(8, 4, 4, 225),
                0, h * 0.65f, new Color(12, 6, 6, 30)
        );
        g.setPaint(hollin);
        g.fillRect(0, 0, w, h);

        g.dispose();
        return img;
    }

    private BufferedImage generarCapaLechoCarbones() {
        int w = ancho + margenParalaje * 2;
        BufferedImage img = new BufferedImage(w, alto, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        Random rnd = new Random(1337L);
        double centroX = w * 0.5;

        GeneralPath siluetaMonticulo = new GeneralPath();
        siluetaMonticulo.moveTo(0, alto);
        siluetaMonticulo.lineTo(0, alto - 52);
        for (int x = 0; x <= w; x += 24) {
            double norm = (x - centroX) / (w * 0.5);
            double curva = Math.cos(Math.min(1.0, Math.abs(norm)) * Math.PI * 0.48) * 115.0;
            double ruido = (rnd.nextDouble() - 0.5) * 14.0;
            siluetaMonticulo.lineTo(x, alto - 42 - curva + ruido);
        }
        siluetaMonticulo.lineTo(w, alto);
        siluetaMonticulo.closePath();

        RadialGradientPaint magmaBase = new RadialGradientPaint(
                new Point2D.Float((float) centroX, alto - 35f),
                w * 0.48f,
                new float[]{0.0f, 0.42f, 0.78f, 1.0f},
                new Color[]{
                        new Color(255, 245, 165),
                        new Color(255, 125, 25),
                        new Color(180, 32, 10),
                        new Color(45, 12, 10)
                }
        );
        g.setPaint(magmaBase);
        g.fill(siluetaMonticulo);

        int numCarbones = 360;
        for (int i = 0; i < numCarbones; i++) {
            double norm = (rnd.nextDouble() - 0.5) * 2.0;
            double cx = centroX + norm * (w * 0.51);
            double alturaMax = Math.cos(Math.min(1.0, Math.abs(norm)) * Math.PI * 0.48) * 110.0;
            double cy = alto - 12.0 - rnd.nextDouble() * (36.0 + alturaMax);

            double distanciaCentro = Math.hypot((cx - centroX) / (w * 0.45), (cy - (alto - 30.0)) / 115.0);
            double calorLocal = Math.max(0.0, 1.0 - distanciaCentro);

            int lados = 5 + rnd.nextInt(3);
            double radioX = 14.0 + rnd.nextDouble() * 20.0;
            double radioY = 9.0 + rnd.nextDouble() * 13.0;

            Polygon carbon = new Polygon();
            for (int v = 0; v < lados; v++) {
                double ang = (Math.PI * 2.0 * v) / lados + (rnd.nextDouble() - 0.5) * 0.45;
                double radVar = 0.75 + rnd.nextDouble() * 0.45;
                int px = (int) (cx + Math.cos(ang) * radioX * radVar);
                int py = (int) (cy + Math.sin(ang) * radioY * radVar);
                carbon.addPoint(px, py);
            }

            if (calorLocal > 0.18) {
                g.setStroke(new BasicStroke(2.4f));
                g.setColor(calorLocal > 0.65
                        ? new Color(255, 200, 65, 225)
                        : new Color(235, 68, 18, 185));
                g.drawPolygon(carbon);
            }

            int r = clamp((int) (22 + calorLocal * 44 + rnd.nextInt(10)));
            int gr = clamp((int) (14 + calorLocal * 13 + rnd.nextInt(6)));
            int b = clamp(15 + rnd.nextInt(6));
            g.setColor(new Color(r, gr, b, 244));
            g.fillPolygon(carbon);

            int alphaCeniza = clamp((int) (65 + (1.0 - calorLocal * 0.45) * 65));
            g.setColor(new Color(148, 138, 132, alphaCeniza));
            g.fillOval((int) (cx - radioX * 0.38), (int) (cy - radioY * 0.52),
                    (int) (radioX * 0.76), (int) (radioY * 0.44));
        }

        g.dispose();
        return img;
    }

    private BufferedImage generarCapaMarcoForja() {
        int w = ancho + margenParalaje * 2;
        int h = alto + margenParalaje;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        GeneralPath bocaHorno = new GeneralPath();
        bocaHorno.moveTo(0, 0);
        bocaHorno.lineTo(w, 0);
        bocaHorno.lineTo(w, h);
        bocaHorno.lineTo(w - 78, h);
        bocaHorno.lineTo(w - 92, 235);
        bocaHorno.quadTo(w * 0.5, 42, 92, 235);
        bocaHorno.lineTo(78, h);
        bocaHorno.lineTo(0, h);
        bocaHorno.closePath();

        g.setPaint(new GradientPaint(0, 0, new Color(14, 10, 11, 250), 0, h, new Color(24, 15, 14, 250)));
        g.fill(bocaHorno);

        int numDovelas = 15;
        for (int i = 0; i < numDovelas; i++) {
            double t1 = i / (double) numDovelas;
            double t2 = (i + 1) / (double) numDovelas;

            double x1 = (1 - t1) * (1 - t1) * 92 + 2 * (1 - t1) * t1 * (w * 0.5) + t1 * t1 * (w - 92);
            double y1 = (1 - t1) * (1 - t1) * 235 + 2 * (1 - t1) * t1 * 42 + t1 * t1 * 235;
            double x2 = (1 - t2) * (1 - t2) * 92 + 2 * (1 - t2) * t2 * (w * 0.5) + t2 * t2 * (w - 92);
            double y2 = (1 - t2) * (1 - t2) * 235 + 2 * (1 - t2) * t2 * 42 + t2 * t2 * 235;

            double dx = x2 - x1;
            double dy = y2 - y1;
            double len = Math.hypot(dx, dy);
            double nx = dy / len;
            double ny = -dx / len;
            double grosorPiedra = 38.0;

            Polygon dovela = new Polygon(
                    new int[]{(int) x1, (int) x2, (int) (x2 + nx * grosorPiedra), (int) (x1 + nx * grosorPiedra)},
                    new int[]{(int) y1, (int) y2, (int) (y2 + ny * grosorPiedra), (int) (y1 + ny * grosorPiedra)},
                    4
            );

            int tono = 24 + (i % 3) * 5;
            g.setColor(new Color(tono + 6, tono, tono));
            g.fillPolygon(dovela);

            g.setStroke(new BasicStroke(1.3f));
            g.setColor(new Color(12, 8, 8, 200));
            g.drawPolygon(dovela);
        }

        GeneralPath arcoInterior = new GeneralPath();
        arcoInterior.moveTo(78, h);
        arcoInterior.lineTo(92, 235);
        arcoInterior.quadTo(w * 0.5, 42, w - 92, 235);
        arcoInterior.lineTo(w - 78, h);

        g.setStroke(new BasicStroke(6f));
        g.setColor(new Color(38, 24, 21));
        g.draw(arcoInterior);

        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(235, 115, 38, 130));
        g.draw(arcoInterior);

        for (int i = 1; i <= 11; i++) {
            double t = i / 12.0;
            double inv = 1.0 - t;
            double rx = inv * inv * 82 + 2 * inv * t * (w * 0.5) + t * t * (w - 82);
            double ry = inv * inv * 235 + 2 * inv * t * 32 + t * t * 235;
            g.setColor(new Color(32, 24, 24));
            g.fillOval((int) rx - 5, (int) ry - 5, 10, 10);
            g.setColor(new Color(235, 110, 36, 120));
            g.drawArc((int) rx - 5, (int) ry - 5, 10, 10, 190, 160);
        }

        g.dispose();
        return img;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}