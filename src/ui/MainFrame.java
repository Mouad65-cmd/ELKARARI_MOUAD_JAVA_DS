package ui;

import client.ReservationClient;
import db.DatabaseExporter;
import model.Utilisateur;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;

/**
 * Fenêtre principale regroupant le Tableau de bord, la Gestion des réservations
 * et l'Interface Administrateur des salles.
 */
public class MainFrame extends JFrame {
    private final ReservationClient client;
    private final Utilisateur currentUser;

    private final DashboardPanel dashboardPanel;
    private final ReservationPanel reservationPanel;
    private final AdminSallePanel adminSallePanel;
    private final JLabel connectionBadge = new JLabel("● Connecté");
    private boolean handlingDisconnect = false;

    public MainFrame(ReservationClient client, Utilisateur currentUser) {
        this.client = client;
        this.currentUser = currentUser;

        setTitle("Gestion des Réservations de Salles - " + currentUser.getNom() + " [" + currentUser.getRole() + "]");
        setSize(1060, 720);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        this.dashboardPanel = new DashboardPanel(client, this);
        this.reservationPanel = new ReservationPanel(client, currentUser, this);
        this.adminSallePanel = new AdminSallePanel(client, currentUser, this);

        initUi();
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                disconnectQuietly();
            }
        });

        refreshAllTabs();
    }

    private void initUi() {
        JPanel root = new JPanel(new BorderLayout());

        // Barre supérieure
        JPanel topBar = new JPanel(new BorderLayout(10, 10));
        topBar.setBackground(UiTheme.PRIMARY);
        topBar.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JLabel userInfo = new JLabel("Connecté : " + currentUser.getNom() + " (" + currentUser.getEmail() + ") - Rôle : " + currentUser.getRole());
        userInfo.setForeground(Color.WHITE);
        userInfo.setFont(UiTheme.SUBTITLE_FONT);

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightControls.setOpaque(false);

        connectionBadge.setForeground(new Color(134, 239, 172));
        connectionBadge.setFont(UiTheme.BODY_FONT);

        JButton newClientBtn = UiTheme.createStyledButton("+ Ouvrir autre client", UiTheme.PRIMARY_LIGHT);
        newClientBtn.addActionListener(e -> SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true)));

        JButton exportSqlBtn = UiTheme.createStyledButton("Exporter SQL DB", new Color(15, 118, 110));
        exportSqlBtn.addActionListener(e -> exportSqlDatabase());

        JButton logoutBtn = UiTheme.createStyledButton("Déconnexion", UiTheme.DANGER);
        logoutBtn.addActionListener(e -> logoutAndReturn());

        rightControls.add(connectionBadge);
        rightControls.add(newClientBtn);
        rightControls.add(exportSqlBtn);
        rightControls.add(logoutBtn);

        topBar.add(userInfo, BorderLayout.WEST);
        topBar.add(rightControls, BorderLayout.EAST);
        root.add(topBar, BorderLayout.NORTH);

        // Onglets principaux
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiTheme.SUBTITLE_FONT);
        tabs.addTab("Tableau de bord", dashboardPanel);
        tabs.addTab("Gestion des réservations", reservationPanel);
        tabs.addTab("Administration des salles", adminSallePanel);
        tabs.addChangeListener(e -> {
            int idx = tabs.getSelectedIndex();
            if (idx == 0) {
                dashboardPanel.loadStatsAsync();
            } else if (idx == 1) {
                reservationPanel.refreshDataAsync();
            } else if (idx == 2) {
                adminSallePanel.refreshSallesAsync();
            }
        });

        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
    }

    public void refreshDashboard() {
        dashboardPanel.loadStatsAsync();
    }

    public void refreshAllTabs() {
        dashboardPanel.loadStatsAsync();
        reservationPanel.refreshDataAsync();
        adminSallePanel.refreshSallesAsync();
    }

    private void exportSqlDatabase() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("database/ReservationDB.sql"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File target = chooser.getSelectedFile();
            SwingWorker<Void, Void> worker = new SwingWorker<>() {
                @Override
                protected Void doInBackground() throws Exception {
                    DatabaseExporter.exportToSql(target);
                    return null;
                }

                @Override
                protected void done() {
                    try {
                        get();
                        JOptionPane.showMessageDialog(MainFrame.this,
                                "Base de données exportée en SQL :\n" + target.getAbsolutePath(),
                                "Export SQL", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(MainFrame.this,
                                "Erreur export SQL : " + ex.getMessage(),
                                "Erreur", JOptionPane.ERROR_MESSAGE);
                    }
                }
            };
            worker.execute();
        }
    }

    private void logoutAndReturn() {
        disconnectQuietly();
        dispose();
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }

    private void disconnectQuietly() {
        new Thread(() -> {
            try {
                if (client.isConnected()) {
                    client.logout();
                }
            } catch (Exception ignored) {
                client.closeQuietly();
            }
        }).start();
    }

    /**
     * Gère proprement la perte de connexion avec le serveur depuis l'interface graphique.
     */
    public synchronized void handleNetworkException(Exception ex) {
        if (handlingDisconnect) {
            return;
        }
        handlingDisconnect = true;
        connectionBadge.setText("● Déconnecté");
        connectionBadge.setForeground(new Color(252, 165, 165));

        String details = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
        int choice = JOptionPane.showOptionDialog(
                this,
                "Perte de connexion avec le serveur !\nDétail : " + details
                        + "\n\nVoulez-vous tenter une reconnexion ?",
                "Connexion perdue",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.ERROR_MESSAGE,
                null,
                new Object[]{"Reconnecter", "Retour à l'authentification"},
                "Reconnecter"
        );

        if (choice == JOptionPane.YES_OPTION) {
            SwingWorker<Boolean, Void> reconnectWorker = new SwingWorker<>() {
                @Override
                protected Boolean doInBackground() throws Exception {
                    client.connect();
                    return client.login(currentUser.getEmail(), currentUser.getMotDePasse()).isSuccess();
                }

                @Override
                protected void done() {
                    handlingDisconnect = false;
                    try {
                        if (get()) {
                            connectionBadge.setText("● Connecté");
                            connectionBadge.setForeground(new Color(134, 239, 172));
                            refreshAllTabs();
                        } else {
                            logoutAndReturn();
                        }
                    } catch (Exception e) {
                        JOptionPane.showMessageDialog(MainFrame.this,
                                "Reconnexion impossible : " + e.getMessage(),
                                "Serveur inaccessible", JOptionPane.ERROR_MESSAGE);
                        logoutAndReturn();
                    }
                }
            };
            reconnectWorker.execute();
        } else {
            handlingDisconnect = false;
            logoutAndReturn();
        }
    }
}
