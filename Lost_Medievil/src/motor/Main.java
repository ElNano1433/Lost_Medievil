package motor;

import javax.swing.*;
import java.awt.*;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame ventana = new JFrame("Lost Medievil");
            ventana.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            ventana.setResizable(false);

            CardLayout cardLayout = new CardLayout();
            JPanel contenedor = new JPanel(cardLayout);

            Motor3D motor = new Motor3D();

            MenuInicio menu = new MenuInicio((idPersonaje, calidadGrafica) -> {
                cardLayout.show(contenedor, "JUEGO");
                motor.iniciarPartida(idPersonaje, calidadGrafica);
                motor.requestFocusInWindow();
            });

            motor.setAlVolverAlMenu(() -> {
                cardLayout.show(contenedor, "MENU");
                menu.activarAnimacion(true);
                menu.requestFocusInWindow();
            });

            contenedor.add(menu, "MENU");
            contenedor.add(motor, "JUEGO");

            ventana.add(contenedor);
            ventana.pack();
            ventana.setLocationRelativeTo(null);
            ventana.setVisible(true);
        });
    }
}