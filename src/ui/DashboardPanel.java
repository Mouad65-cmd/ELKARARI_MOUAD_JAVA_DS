package ui;

import client.ReservationClient;
import network.Response;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.Map;

/**
 * Tableau de bord affichant les statistiques des réservations et des salles.
 */
public class DashboardPanel extends JPanel {
    private final ReservationClient client;
    private final MainFrame mainFrame;

    private final JLabel lblTotalSalles = new JLabel("0");
    private final JLabel lblSallesDispo = new JLabel("0");
    private final JLabel lblTotalRes = new JLabel("0");
    private final JLabel lblConfirmees = new JLabel("0");
    private final JLabel lblEnAttente = new JLabel("0");
    private final JLabel lblAnnulees = new JLabel("0");

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"Salle", "Type", "Capacité", "Disponibilité", "Réservations actives"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    public DashboardPanel(ReservationClient client, MainFrame mainFrame) {
        this.client = client;
        this.mainFrame = mainFrame;
        setLayout(new BorderLayout(12, 12));
        setBackground(UiTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        initUi();
    }

    private void initUi() {
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);
        JLabel title = new JLabel("Tableau de bord - Statistiques des Salles & Réservations");
        title.setFont(UiTheme.TITLE_FONT);
        JButton refreshBtn = UiTheme.createStyledButton("Actualiser", UiTheme.PRIMARY);
        refreshBtn.addActionListener(e -> loadStatsAsync());
        topBar.add(title, BorderLayout.WEST);
        topBar.add(refreshBtn, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        JPanel cardsGrid = new JPanel(new GridLayout(2, 3, 12, 12));
        cardsGrid.setOpaque(false);
        cardsGrid.add(createCard("Total des salles", lblTotalSalles, UiTheme.PRIMARY));
        cardsGrid.add(createCard("Salles disponibles", lblSallesDispo, UiTheme.SUCCESS));
        cardsGrid.add(createCard("Total réservations", lblTotalRes, UiTheme.PRIMARY_LIGHT));
        cardsGrid.add(createCard("Confirmées", lblConfirmees, UiTheme.SUCCESS));
        cardsGrid.add(createCard("En attente", lblEnAttente, UiTheme.WARNING));
        cardsGrid.add(createCard("Annulées", lblAnnulees, UiTheme.DANGER));

        JTable statsTable = new JTable(tableModel);
        statsTable.setRowHeight(26);
        statsTable.setFont(UiTheme.BODY_FONT);
        statsTable.getTableHeader().setFont(UiTheme.SUBTITLE_FONT);

        JPanel centerPanel = new JPanel(new BorderLayout(12, 12));
        centerPanel.setOpaque(false);
        centerPanel.add(cardsGrid, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(statsTable);
        scroll.setBorder(BorderFactory.createTitledBorder("Répartition des réservations par salle"));
        centerPanel.add(scroll, BorderLayout.CENTER);

        add(centerPanel, BorderLayout.CENTER);
    }

    private JPanel createCard(String labelText, JLabel valueLabel, Color accent) {
        JPanel card = new JPanel(new BorderLayout(6, 6));
        card.setBackground(UiTheme.CARD_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 5, 0, 0, accent),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)
        ));
        JLabel title = new JLabel(labelText);
        title.setFont(UiTheme.BODY_FONT);
        title.setForeground(UiTheme.TEXT_MUTED);
        valueLabel.setFont(new Font("Segoe UI", Font.BOLD, 26));
        valueLabel.setForeground(accent);
        card.add(title, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    public void loadStatsAsync() {
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.getStats();
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    Response resp = get();
                    if (!resp.isSuccess()) {
                        JOptionPane.showMessageDialog(DashboardPanel.this, resp.getMessage(),
                                "Erreur", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    Map<String, Object> stats = (Map<String, Object>) resp.getData();
                    lblTotalSalles.setText(String.valueOf(stats.getOrDefault("totalSalles", 0)));
                    lblSallesDispo.setText(String.valueOf(stats.getOrDefault("sallesDisponibles", 0)));
                    lblTotalRes.setText(String.valueOf(stats.getOrDefault("totalReservations", 0)));
                    lblConfirmees.setText(String.valueOf(stats.getOrDefault("reservationsConfirmees", 0)));
                    lblEnAttente.setText(String.valueOf(stats.getOrDefault("reservationsEnAttente", 0)));
                    lblAnnulees.setText(String.valueOf(stats.getOrDefault("reservationsAnnulees", 0)));

                    tableModel.setRowCount(0);
                    List<String[]> rows = (List<String[]>) stats.get("reservationsParSalle");
                    if (rows != null) {
                        for (String[] row : rows) {
                            tableModel.addRow(row);
                        }
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }
}
