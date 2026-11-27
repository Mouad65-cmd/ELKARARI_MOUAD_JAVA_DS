import server.ReservationServer;
import test.ValidationSuite;
import ui.LoginFrame;
import ui.UiTheme;

import javax.swing.*;

/**
 * Point d'entrée principal de l'application (empaquetée dans le fichier JAR).
 * Modes supportés :
 *   - sans argument ou --client : lance l'interface graphique Swing (LoginFrame)
 *   - --server : démarre le serveur TCP ReservationServer sur le port 5000
 *   - --test : exécute la suite de tests automatisés (Section 6)
 */
public class AppLauncher {
    public static void main(String[] args) {
        if (args.length > 0) {
            if ("--server".equalsIgnoreCase(args[0])) {
                ReservationServer.main(new String[0]);
                return;
            }
            if ("--test".equalsIgnoreCase(args[0])) {
                ValidationSuite.main(new String[0]);
                return;
            }
        }

        UiTheme.applyLookAndFeel();
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}
