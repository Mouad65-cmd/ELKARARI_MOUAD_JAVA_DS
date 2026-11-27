package ui;

import client.ReservationClient;
import model.Utilisateur;
import network.Response;
import server.ReservationServer;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.net.Socket;

/**
 * Fenêtre d'authentification (email, mot de passe) avec connexion asynchrone via SwingWorker.
 */
public class LoginFrame extends JFrame {
    private static ReservationServer sharedLocalServer;

    private final JTextField hostField = new JTextField("localhost", 14);
    private final JTextField portField = new JTextField("5000", 6);
    private final JTextField emailField = new JTextField("admin@ecole.ma", 22);
    private final JPasswordField passwordField = new JPasswordField("admin123", 22);
    private final JCheckBox autoStartServerCheck = new JCheckBox("Démarrer le serveur local si inactif (port 5000)", true);
    private final JButton loginButton = UiTheme.createStyledButton("Se connecter", UiTheme.PRIMARY);
    private final JLabel statusLabel = new JLabel(" ");

    public LoginFrame() {
        setTitle("Gestion des Réservations - Authentification");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(480, 420);
        setLocationRelativeTo(null);
        setResizable(false);
        initComponents();
    }

    private void initComponents() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(UiTheme.BG);
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        // En-tête
        JPanel header = new JPanel(new GridLayout(2, 1, 2, 2));
        header.setBackground(UiTheme.PRIMARY);
        header.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        JLabel title = new JLabel("Système de Réservation de Salles");
        title.setFont(UiTheme.TITLE_FONT);
        title.setForeground(Color.WHITE);
        JLabel subtitle = new JLabel("Connexion Client-Serveur TCP (Port 5000)");
        subtitle.setFont(UiTheme.BODY_FONT);
        subtitle.setForeground(new Color(219, 234, 254));
        header.add(title);
        header.add(subtitle);
        root.add(header, BorderLayout.NORTH);

        // Formulaire
        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(UiTheme.CARD_BG);
        form.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240)),
                BorderFactory.createEmptyBorder(16, 18, 16, 18)
        ));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0; gbc.gridy = 0;
        form.add(new JLabel("Serveur / Port :"), gbc);
        JPanel hostPortPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        hostPortPanel.setOpaque(false);
        hostPortPanel.add(hostField);
        hostPortPanel.add(new JLabel(":"));
        hostPortPanel.add(portField);
        gbc.gridx = 1;
        form.add(hostPortPanel, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        form.add(new JLabel("Email :"), gbc);
        gbc.gridx = 1;
        form.add(emailField, gbc);

        gbc.gridx = 0; gbc.gridy = 2;
        form.add(new JLabel("Mot de passe :"), gbc);
        gbc.gridx = 1;
        form.add(passwordField, gbc);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 2;
        autoStartServerCheck.setOpaque(false);
        form.add(autoStartServerCheck, gbc);

        // Raccourcis comptes démo
        JPanel quickPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        quickPanel.setOpaque(false);
        JButton adminQuick = new JButton("Admin");
        JButton user1Quick = new JButton("Mouad");
        JButton user2Quick = new JButton("Sara");
        adminQuick.addActionListener(e -> {
            emailField.setText("admin@ecole.ma");
            passwordField.setText("admin123");
        });
        user1Quick.addActionListener(e -> {
            emailField.setText("mouad@ecole.ma");
            passwordField.setText("pass123");
        });
        user2Quick.addActionListener(e -> {
            emailField.setText("sara@ecole.ma");
            passwordField.setText("pass123");
        });
        quickPanel.add(new JLabel("Comptes démo :"));
        quickPanel.add(adminQuick);
        quickPanel.add(user1Quick);
        quickPanel.add(user2Quick);
        gbc.gridy = 4;
        form.add(quickPanel, gbc);

        root.add(form, BorderLayout.CENTER);

        // Pied de page
        JPanel footer = new JPanel(new BorderLayout(8, 8));
        footer.setOpaque(false);
        statusLabel.setForeground(UiTheme.TEXT_MUTED);
        statusLabel.setFont(UiTheme.BODY_FONT);
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(loginButton, BorderLayout.EAST);
        root.add(footer, BorderLayout.SOUTH);

        loginButton.addActionListener(e -> performLogin());
        getRootPane().setDefaultButton(loginButton);
        setContentPane(root);
    }

    private void performLogin() {
        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Port invalide.", "Erreur", JOptionPane.ERROR_MESSAGE);
            return;
        }
        String email = emailField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (email.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Veuillez saisir l'email et le mot de passe.", "Champs requis", JOptionPane.WARNING_MESSAGE);
            return;
        }

        loginButton.setEnabled(false);
        statusLabel.setForeground(UiTheme.PRIMARY);
        statusLabel.setText("Connexion au serveur en cours...");

        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            private ReservationClient client;

            @Override
            protected Response doInBackground() throws Exception {
                if (autoStartServerCheck.isSelected() && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host))) {
                    ensureLocalServerRunning(port);
                }
                client = new ReservationClient(host, port);
                client.connect();
                return client.login(email, password);
            }

            @Override
            protected void done() {
                loginButton.setEnabled(true);
                try {
                    Response resp = get();
                    if (resp.isSuccess() && resp.getData() instanceof Utilisateur user) {
                        statusLabel.setForeground(UiTheme.SUCCESS);
                        statusLabel.setText("Connecté : " + user.getNom());
                        MainFrame mainFrame = new MainFrame(client, user);
                        mainFrame.setVisible(true);
                        dispose();
                    } else {
                        if (client != null) {
                            client.closeQuietly();
                        }
                        statusLabel.setForeground(UiTheme.DANGER);
                        statusLabel.setText(resp.getMessage());
                        JOptionPane.showMessageDialog(LoginFrame.this, resp.getMessage(),
                                "Échec d'authentification", JOptionPane.ERROR_MESSAGE);
                    }
                } catch (Exception ex) {
                    if (client != null) {
                        client.closeQuietly();
                    }
                    String msg = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
                    statusLabel.setForeground(UiTheme.DANGER);
                    statusLabel.setText("Connexion impossible.");
                    JOptionPane.showMessageDialog(LoginFrame.this,
                            "Impossible de joindre le serveur (" + host + ":" + port + ").\n" + msg,
                            "Erreur réseau", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        worker.execute();
    }

    private static synchronized void ensureLocalServerRunning(int port) throws Exception {
        if (isPortOpen("127.0.0.1", port)) {
            return;
        }
        if (sharedLocalServer == null || !sharedLocalServer.isRunning()) {
            sharedLocalServer = new ReservationServer(port);
            sharedLocalServer.startInBackground();
        }
    }

    private static boolean isPortOpen(String host, int port) {
        try (Socket s = new Socket(host, port)) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
