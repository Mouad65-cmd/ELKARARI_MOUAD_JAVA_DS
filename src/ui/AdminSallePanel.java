package ui;

import client.ReservationClient;
import model.Salle;
import model.Utilisateur;
import network.Response;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Interface administrateur permettant d'ajouter, modifier et supprimer des salles.
 */
public class AdminSallePanel extends JPanel {
    private final ReservationClient client;
    private final Utilisateur currentUser;
    private final MainFrame mainFrame;

    private final JTextField nomField = new JTextField(16);
    private final JTextField typeField = new JTextField(14);
    private final JTextField capaciteField = new JTextField("30", 6);
    private final JCheckBox disponibleCheck = new JCheckBox("Disponible", true);

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"ID", "Nom", "Type", "Capacité", "Disponible"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);

    private List<Salle> salles = new ArrayList<>();
    private Integer selectedSalleId = null;

    public AdminSallePanel(ReservationClient client, Utilisateur currentUser, MainFrame mainFrame) {
        this.client = client;
        this.currentUser = currentUser;
        this.mainFrame = mainFrame;

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        initUi();
    }

    private void initUi() {
        boolean isAdmin = currentUser.isAdmin();

        JPanel formPanel = new JPanel(new BorderLayout(8, 8));
        formPanel.setBackground(UiTheme.CARD_BG);
        formPanel.setBorder(BorderFactory.createTitledBorder("Administration des salles (ADMIN uniquement)"));

        JPanel grid = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        grid.setOpaque(false);
        grid.add(new JLabel("Nom :"));
        grid.add(nomField);
        grid.add(new JLabel("Type :"));
        grid.add(typeField);
        grid.add(new JLabel("Capacité :"));
        grid.add(capaciteField);
        disponibleCheck.setOpaque(false);
        grid.add(disponibleCheck);
        formPanel.add(grid, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        buttons.setOpaque(false);
        JButton addBtn = UiTheme.createStyledButton("Ajouter salle", UiTheme.SUCCESS);
        JButton updateBtn = UiTheme.createStyledButton("Modifier salle", UiTheme.PRIMARY);
        JButton deleteBtn = UiTheme.createStyledButton("Supprimer salle", UiTheme.DANGER);
        JButton refreshBtn = new JButton("Actualiser");

        addBtn.setEnabled(isAdmin);
        updateBtn.setEnabled(isAdmin);
        deleteBtn.setEnabled(isAdmin);

        addBtn.addActionListener(e -> addSalleAsync());
        updateBtn.addActionListener(e -> updateSalleAsync());
        deleteBtn.addActionListener(e -> deleteSalleAsync());
        refreshBtn.addActionListener(e -> refreshSallesAsync());

        buttons.add(addBtn);
        buttons.add(updateBtn);
        buttons.add(deleteBtn);
        buttons.add(refreshBtn);

        if (!isAdmin) {
            JLabel warn = new JLabel("  (Mode lecture seule : connectez-vous en ADMIN pour modifier les salles)");
            warn.setForeground(UiTheme.DANGER);
            buttons.add(warn);
        }

        formPanel.add(buttons, BorderLayout.SOUTH);
        add(formPanel, BorderLayout.NORTH);

        table.setRowHeight(25);
        table.setFont(UiTheme.BODY_FONT);
        table.getTableHeader().setFont(UiTheme.SUBTITLE_FONT);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = table.getSelectedRow();
                if (row >= 0 && row < salles.size()) {
                    Salle s = salles.get(row);
                    selectedSalleId = s.getId();
                    nomField.setText(s.getNom());
                    typeField.setText(s.getType());
                    capaciteField.setText(String.valueOf(s.getCapacite()));
                    disponibleCheck.setSelected(s.isDisponible());
                }
            }
        });

        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    public void refreshSallesAsync() {
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.getSalles();
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    Response resp = get();
                    if (resp.isSuccess()) {
                        salles = (List<Salle>) resp.getData();
                        tableModel.setRowCount(0);
                        for (Salle s : salles) {
                            tableModel.addRow(new Object[]{
                                    s.getId(),
                                    s.getNom(),
                                    s.getType(),
                                    s.getCapacite(),
                                    s.isDisponible() ? "Oui" : "Non"
                            });
                        }
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private Salle buildSalleFromForm(boolean requireId) {
        if (requireId && selectedSalleId == null) {
            JOptionPane.showMessageDialog(this, "Sélectionnez une salle dans le tableau.");
            return null;
        }
        String nom = nomField.getText().trim();
        String type = typeField.getText().trim();
        int capacite;
        try {
            capacite = Integer.parseInt(capaciteField.getText().trim());
            if (capacite <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Capacité invalide (> 0).");
            return null;
        }
        if (nom.isEmpty() || type.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Nom et type sont obligatoires.");
            return null;
        }
        Salle s = new Salle(requireId ? selectedSalleId : 0, nom, type, capacite, disponibleCheck.isSelected());
        return s;
    }

    private void addSalleAsync() {
        Salle s = buildSalleFromForm(false);
        if (s == null) return;
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.addSalle(s);
            }

            @Override
            protected void done() {
                try {
                    Response resp = get();
                    JOptionPane.showMessageDialog(AdminSallePanel.this, resp.getMessage());
                    if (resp.isSuccess()) {
                        selectedSalleId = null;
                        nomField.setText("");
                        typeField.setText("");
                        refreshSallesAsync();
                        mainFrame.refreshAllTabs();
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private void updateSalleAsync() {
        Salle s = buildSalleFromForm(true);
        if (s == null) return;
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.updateSalle(s);
            }

            @Override
            protected void done() {
                try {
                    Response resp = get();
                    JOptionPane.showMessageDialog(AdminSallePanel.this, resp.getMessage());
                    if (resp.isSuccess()) {
                        refreshSallesAsync();
                        mainFrame.refreshAllTabs();
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private void deleteSalleAsync() {
        if (selectedSalleId == null) {
            JOptionPane.showMessageDialog(this, "Sélectionnez une salle à supprimer.");
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                "Supprimer cette salle et ses réservations associées ?",
                "Confirmation", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        int id = selectedSalleId;
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.deleteSalle(id);
            }

            @Override
            protected void done() {
                try {
                    Response resp = get();
                    JOptionPane.showMessageDialog(AdminSallePanel.this, resp.getMessage());
                    if (resp.isSuccess()) {
                        selectedSalleId = null;
                        refreshSallesAsync();
                        mainFrame.refreshAllTabs();
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }
}
