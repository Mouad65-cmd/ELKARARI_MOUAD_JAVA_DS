package ui;

import client.ReservationClient;
import model.Reservation;
import model.Salle;
import model.Utilisateur;
import network.Response;
import util.FileManager;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Interface de gestion des réservations :
 * ajout, modification, annulation, suppression, recherche, affichage dans un JTable,
 * exportation CSV, sauvegarde/lecture binaire et visualisation de logs.txt.
 */
public class ReservationPanel extends JPanel {
    private final ReservationClient client;
    private final Utilisateur currentUser;
    private final MainFrame mainFrame;

    private final JComboBox<Salle> salleCombo = new JComboBox<>();
    private final JTextField dateField = new JTextField("2026-12-05", 10);
    private final JTextField heureDebutField = new JTextField("09:00", 6);
    private final JTextField heureFinField = new JTextField("11:00", 6);
    private final JTextField motifField = new JTextField(18);
    private final JComboBox<String> statutCombo = new JComboBox<>(new String[]{"CONFIRMEE", "EN_ATTENTE", "ANNULEE"});

    private final JTextField searchKeywordField = new JTextField(14);
    private final JTextField searchDateField = new JTextField(10);
    private final JComboBox<String> searchStatutCombo = new JComboBox<>(new String[]{"TOUS", "CONFIRMEE", "EN_ATTENTE", "ANNULEE"});

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"ID", "Utilisateur", "Salle", "Date", "Début", "Fin", "Motif", "Statut"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);

    private List<Reservation> currentReservations = new ArrayList<>();
    private List<Salle> currentSalles = new ArrayList<>();
    private Integer selectedReservationId = null;

    public ReservationPanel(ReservationClient client, Utilisateur currentUser, MainFrame mainFrame) {
        this.client = client;
        this.currentUser = currentUser;
        this.mainFrame = mainFrame;

        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        initUi();
    }

    private void initUi() {
        // Formulaire de saisie en haut
        JPanel formCard = new JPanel(new BorderLayout(8, 8));
        formCard.setBackground(UiTheme.CARD_BG);
        formCard.setBorder(BorderFactory.createTitledBorder("Nouvelle réservation / Modification"));

        JPanel fieldsGrid = new JPanel(new GridBagLayout());
        fieldsGrid.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0; gbc.gridy = 0;
        fieldsGrid.add(new JLabel("Salle :"), gbc);
        gbc.gridx = 1;
        fieldsGrid.add(salleCombo, gbc);

        gbc.gridx = 2;
        fieldsGrid.add(new JLabel("Date (YYYY-MM-DD) :"), gbc);
        gbc.gridx = 3;
        fieldsGrid.add(dateField, gbc);

        gbc.gridx = 4;
        fieldsGrid.add(new JLabel("Statut :"), gbc);
        gbc.gridx = 5;
        fieldsGrid.add(statutCombo, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        fieldsGrid.add(new JLabel("Heure début (HH:mm) :"), gbc);
        gbc.gridx = 1;
        fieldsGrid.add(heureDebutField, gbc);

        gbc.gridx = 2;
        fieldsGrid.add(new JLabel("Heure fin (HH:mm) :"), gbc);
        gbc.gridx = 3;
        fieldsGrid.add(heureFinField, gbc);

        gbc.gridx = 4;
        fieldsGrid.add(new JLabel("Motif :"), gbc);
        gbc.gridx = 5;
        fieldsGrid.add(motifField, gbc);

        formCard.add(fieldsGrid, BorderLayout.CENTER);

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        actionBar.setOpaque(false);
        JButton addBtn = UiTheme.createStyledButton("Ajouter", UiTheme.SUCCESS);
        JButton updateBtn = UiTheme.createStyledButton("Modifier", UiTheme.PRIMARY);
        JButton cancelBtn = UiTheme.createStyledButton("Annuler rés.", UiTheme.WARNING);
        JButton deleteBtn = UiTheme.createStyledButton("Supprimer", UiTheme.DANGER);
        JButton clearBtn = new JButton("Vider");

        addBtn.addActionListener(e -> addReservationAsync());
        updateBtn.addActionListener(e -> updateReservationAsync());
        cancelBtn.addActionListener(e -> cancelReservationAsync());
        deleteBtn.addActionListener(e -> deleteReservationAsync());
        clearBtn.addActionListener(e -> clearForm());

        actionBar.add(addBtn);
        actionBar.add(updateBtn);
        actionBar.add(cancelBtn);
        actionBar.add(deleteBtn);
        actionBar.add(clearBtn);
        formCard.add(actionBar, BorderLayout.SOUTH);

        add(formCard, BorderLayout.NORTH);

        // Centre : Barre de recherche + JTable
        JPanel centerPanel = new JPanel(new BorderLayout(8, 8));
        centerPanel.setOpaque(false);

        JPanel searchBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        searchBar.setBackground(UiTheme.CARD_BG);
        searchBar.setBorder(BorderFactory.createTitledBorder("Recherche et filtres"));
        searchBar.add(new JLabel("Mot-clé :"));
        searchBar.add(searchKeywordField);
        searchBar.add(new JLabel("Date :"));
        searchBar.add(searchDateField);
        searchBar.add(new JLabel("Statut :"));
        searchBar.add(searchStatutCombo);

        JButton searchBtn = UiTheme.createStyledButton("Rechercher", UiTheme.PRIMARY_LIGHT);
        JButton resetBtn = new JButton("Tout afficher");
        searchBtn.addActionListener(e -> searchReservationsAsync());
        resetBtn.addActionListener(e -> {
            searchKeywordField.setText("");
            searchDateField.setText("");
            searchStatutCombo.setSelectedIndex(0);
            refreshDataAsync();
        });
        searchBar.add(searchBtn);
        searchBar.add(resetBtn);
        centerPanel.add(searchBar, BorderLayout.NORTH);

        table.setRowHeight(25);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFont(UiTheme.BODY_FONT);
        table.getTableHeader().setFont(UiTheme.SUBTITLE_FONT);
        table.getColumnModel().getColumn(7).setCellRenderer(new StatusCellRenderer());

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                populateFormFromSelectedRow();
            }
        });

        centerPanel.add(new JScrollPane(table), BorderLayout.CENTER);
        add(centerPanel, BorderLayout.CENTER);

        // Bas : Gestion des fichiers (CSV, Binaire, Logs)
        JPanel fileBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        fileBar.setBackground(UiTheme.CARD_BG);
        fileBar.setBorder(BorderFactory.createTitledBorder("Gestion des fichiers"));

        JButton exportCsvBtn = UiTheme.createStyledButton("Exporter CSV", new Color(15, 118, 110));
        JButton saveBinBtn = UiTheme.createStyledButton("Sauvegarder Binaire (.ser)", new Color(79, 70, 229));
        JButton loadBinBtn = UiTheme.createStyledButton("Lire Binaire (.ser)", new Color(109, 40, 217));
        JButton viewLogsBtn = UiTheme.createStyledButton("Afficher logs.txt", new Color(71, 85, 105));

        exportCsvBtn.addActionListener(e -> exportCsv());
        saveBinBtn.addActionListener(e -> saveBinary());
        loadBinBtn.addActionListener(e -> loadBinary());
        viewLogsBtn.addActionListener(e -> showLogsDialog());

        fileBar.add(exportCsvBtn);
        fileBar.add(saveBinBtn);
        fileBar.add(loadBinBtn);
        fileBar.add(viewLogsBtn);
        add(fileBar, BorderLayout.SOUTH);
    }

    public void refreshDataAsync() {
        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            private List<Salle> salles;
            private List<Reservation> reservations;
            private Exception error;

            @Override
            @SuppressWarnings("unchecked")
            protected Void doInBackground() {
                try {
                    Response sResp = client.getSalles();
                    if (sResp.isSuccess()) {
                        salles = (List<Salle>) sResp.getData();
                    }
                    Response rResp = client.getReservations();
                    if (rResp.isSuccess()) {
                        reservations = (List<Reservation>) rResp.getData();
                    }
                } catch (Exception ex) {
                    error = ex;
                }
                return null;
            }

            @Override
            protected void done() {
                if (error != null) {
                    mainFrame.handleNetworkException(error);
                    return;
                }
                if (salles != null) {
                    currentSalles = salles;
                    Salle selected = (Salle) salleCombo.getSelectedItem();
                    salleCombo.removeAllItems();
                    for (Salle s : salles) {
                        salleCombo.addItem(s);
                    }
                    if (selected != null) {
                        selectSalleById(selected.getId());
                    }
                }
                if (reservations != null) {
                    updateTable(reservations);
                }
            }
        };
        worker.execute();
    }

    private void searchReservationsAsync() {
        String kw = searchKeywordField.getText().trim();
        String dt = searchDateField.getText().trim();
        String st = (String) searchStatutCombo.getSelectedItem();

        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.searchReservations(kw, dt, st);
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    Response resp = get();
                    if (resp.isSuccess()) {
                        updateTable((List<Reservation>) resp.getData());
                    } else {
                        JOptionPane.showMessageDialog(ReservationPanel.this, resp.getMessage(),
                                "Recherche", JOptionPane.ERROR_MESSAGE);
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private void addReservationAsync() {
        Reservation r = buildReservationFromForm(false);
        if (r == null) {
            return;
        }
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.addReservation(r);
            }

            @Override
            protected void done() {
                try {
                    Response resp = get();
                    if (resp.isSuccess()) {
                        JOptionPane.showMessageDialog(ReservationPanel.this, resp.getMessage(),
                                "Succès", JOptionPane.INFORMATION_MESSAGE);
                        clearForm();
                        refreshDataAsync();
                        mainFrame.refreshDashboard();
                    } else {
                        JOptionPane.showMessageDialog(ReservationPanel.this, resp.getMessage(),
                                "Salle indisponible / Conflit", JOptionPane.WARNING_MESSAGE);
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private void updateReservationAsync() {
        if (selectedReservationId == null) {
            JOptionPane.showMessageDialog(this, "Sélectionnez une réservation dans le tableau à modifier.",
                    "Information", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Reservation r = buildReservationFromForm(true);
        if (r == null) {
            return;
        }
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.updateReservation(r);
            }

            @Override
            protected void done() {
                try {
                    Response resp = get();
                    if (resp.isSuccess()) {
                        JOptionPane.showMessageDialog(ReservationPanel.this, resp.getMessage(),
                                "Succès", JOptionPane.INFORMATION_MESSAGE);
                        refreshDataAsync();
                        mainFrame.refreshDashboard();
                    } else {
                        JOptionPane.showMessageDialog(ReservationPanel.this, resp.getMessage(),
                                "Modification impossible", JOptionPane.WARNING_MESSAGE);
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private void cancelReservationAsync() {
        if (selectedReservationId == null) {
            JOptionPane.showMessageDialog(this, "Sélectionnez une réservation à annuler.",
                    "Information", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int id = selectedReservationId;
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.cancelReservation(id);
            }

            @Override
            protected void done() {
                try {
                    Response resp = get();
                    JOptionPane.showMessageDialog(ReservationPanel.this, resp.getMessage(),
                            resp.isSuccess() ? "Annulation" : "Erreur",
                            resp.isSuccess() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.ERROR_MESSAGE);
                    if (resp.isSuccess()) {
                        refreshDataAsync();
                        mainFrame.refreshDashboard();
                    }
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private void deleteReservationAsync() {
        if (selectedReservationId == null) {
            JOptionPane.showMessageDialog(this, "Sélectionnez une réservation à supprimer.",
                    "Information", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                "Supprimer définitivement la réservation #" + selectedReservationId + " ?",
                "Confirmation", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        int id = selectedReservationId;
        SwingWorker<Response, Void> worker = new SwingWorker<>() {
            @Override
            protected Response doInBackground() throws Exception {
                return client.deleteReservation(id);
            }

            @Override
            protected void done() {
                try {
                    Response resp = get();
                    if (resp.isSuccess()) {
                        clearForm();
                        refreshDataAsync();
                        mainFrame.refreshDashboard();
                    }
                    JOptionPane.showMessageDialog(ReservationPanel.this, resp.getMessage());
                } catch (Exception ex) {
                    mainFrame.handleNetworkException(ex);
                }
            }
        };
        worker.execute();
    }

    private void exportCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("reservations_export.csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File target = chooser.getSelectedFile();
            List<Reservation> snapshot = new ArrayList<>(currentReservations);
            SwingWorker<Void, Void> worker = new SwingWorker<>() {
                @Override
                protected Void doInBackground() throws Exception {
                    FileManager.exportReservationsToCSV(snapshot, target);
                    FileManager.log(currentUser.getEmail(), "EXPORT_CSV", "SUCCES (" + target.getName() + ")");
                    return null;
                }

                @Override
                protected void done() {
                    try {
                        get();
                        JOptionPane.showMessageDialog(ReservationPanel.this,
                                "Export CSV réussi :\n" + target.getAbsolutePath(),
                                "Export CSV", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(ReservationPanel.this,
                                "Erreur export CSV : " + ex.getMessage(),
                                "Erreur", JOptionPane.ERROR_MESSAGE);
                    }
                }
            };
            worker.execute();
        }
    }

    private void saveBinary() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("reservations_backup.ser"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File target = chooser.getSelectedFile();
            List<Reservation> snapshot = new ArrayList<>(currentReservations);
            SwingWorker<Void, Void> worker = new SwingWorker<>() {
                @Override
                protected Void doInBackground() throws Exception {
                    FileManager.saveReservationsBinary(snapshot, target);
                    FileManager.log(currentUser.getEmail(), "SAVE_BINARY", "SUCCES (" + target.getName() + ")");
                    return null;
                }

                @Override
                protected void done() {
                    try {
                        get();
                        JOptionPane.showMessageDialog(ReservationPanel.this,
                                "Sauvegarde binaire réussie :\n" + target.getAbsolutePath(),
                                "Sérialisation Binaire", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(ReservationPanel.this,
                                "Erreur sauvegarde binaire : " + ex.getMessage(),
                                "Erreur", JOptionPane.ERROR_MESSAGE);
                    }
                }
            };
            worker.execute();
        }
    }

    private void loadBinary() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("reservations_backup.ser"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File source = chooser.getSelectedFile();
            SwingWorker<List<Reservation>, Void> worker = new SwingWorker<>() {
                @Override
                protected List<Reservation> doInBackground() throws Exception {
                    List<Reservation> loaded = FileManager.loadReservationsBinary(source);
                    FileManager.log(currentUser.getEmail(), "LOAD_BINARY",
                            "SUCCES (" + loaded.size() + " réservations lues)");
                    return loaded;
                }

                @Override
                protected void done() {
                    try {
                        List<Reservation> loaded = get();
                        DefaultTableModel model = new DefaultTableModel(
                                new String[]{"ID", "Utilisateur", "Salle", "Date", "Début", "Fin", "Motif", "Statut"}, 0);
                        for (Reservation r : loaded) {
                            model.addRow(new Object[]{
                                    r.getId(),
                                    r.getNomUtilisateur(),
                                    r.getNomSalle(),
                                    r.getDate(),
                                    r.getHeureDebut(),
                                    r.getHeureFin(),
                                    r.getMotif(),
                                    r.getStatut()
                            });
                        }
                        JTable preview = new JTable(model);
                        preview.setRowHeight(24);
                        JScrollPane pane = new JScrollPane(preview);
                        pane.setPreferredSize(new Dimension(760, 320));
                        JOptionPane.showMessageDialog(ReservationPanel.this, pane,
                                "Réservations lues depuis " + source.getName() + " (" + loaded.size() + ")",
                                JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(ReservationPanel.this,
                                "Erreur lecture fichier binaire : " + ex.getMessage(),
                                "Erreur", JOptionPane.ERROR_MESSAGE);
                    }
                }
            };
            worker.execute();
        }
    }

    private void showLogsDialog() {
        SwingWorker<String, Void> worker = new SwingWorker<>() {
            @Override
            protected String doInBackground() throws Exception {
                return FileManager.readLogs();
            }

            @Override
            protected void done() {
                try {
                    String logs = get();
                    JTextArea area = new JTextArea(logs, 20, 75);
                    area.setEditable(false);
                    area.setFont(new Font("Consolas", Font.PLAIN, 12));
                    JOptionPane.showMessageDialog(ReservationPanel.this, new JScrollPane(area),
                            "Journal des opérations (logs.txt)", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(ReservationPanel.this,
                            "Erreur lecture logs.txt : " + ex.getMessage(),
                            "Erreur", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        worker.execute();
    }

    private Reservation buildReservationFromForm(boolean isUpdate) {
        Salle salle = (Salle) salleCombo.getSelectedItem();
        if (salle == null) {
            JOptionPane.showMessageDialog(this, "Veuillez sélectionner une salle.");
            return null;
        }
        String date = dateField.getText().trim();
        String debut = heureDebutField.getText().trim();
        String fin = heureFinField.getText().trim();
        String motif = motifField.getText().trim();
        String statut = (String) statutCombo.getSelectedItem();

        if (motif.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Le motif est obligatoire.");
            return null;
        }

        Reservation r = new Reservation();
        if (isUpdate && selectedReservationId != null) {
            r.setId(selectedReservationId);
        }
        r.setIdUtilisateur(currentUser.getId());
        r.setIdSalle(salle.getId());
        r.setDate(date);
        r.setHeureDebut(debut);
        r.setHeureFin(fin);
        r.setMotif(motif);
        r.setStatut(statut);
        return r;
    }

    private void updateTable(List<Reservation> reservations) {
        currentReservations = reservations != null ? reservations : new ArrayList<>();
        tableModel.setRowCount(0);
        for (Reservation r : currentReservations) {
            tableModel.addRow(new Object[]{
                    r.getId(),
                    r.getNomUtilisateur() != null ? r.getNomUtilisateur() : ("User #" + r.getIdUtilisateur()),
                    r.getNomSalle() != null ? r.getNomSalle() : ("Salle #" + r.getIdSalle()),
                    r.getDate(),
                    r.getHeureDebut(),
                    r.getHeureFin(),
                    r.getMotif(),
                    r.getStatut()
            });
        }
    }

    private void populateFormFromSelectedRow() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= currentReservations.size()) {
            return;
        }
        Reservation r = currentReservations.get(row);
        selectedReservationId = r.getId();
        selectSalleById(r.getIdSalle());
        dateField.setText(r.getDate());
        heureDebutField.setText(r.getHeureDebut());
        heureFinField.setText(r.getHeureFin());
        motifField.setText(r.getMotif());
        statutCombo.setSelectedItem(r.getStatut());
    }

    private void selectSalleById(int idSalle) {
        for (int i = 0; i < currentSalles.size(); i++) {
            if (currentSalles.get(i).getId() == idSalle) {
                salleCombo.setSelectedIndex(i);
                break;
            }
        }
    }

    private void clearForm() {
        selectedReservationId = null;
        table.clearSelection();
        motifField.setText("");
        statutCombo.setSelectedIndex(0);
    }

    private static class StatusCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected && value != null) {
                String status = value.toString();
                if ("CONFIRMEE".equals(status)) {
                    c.setForeground(UiTheme.SUCCESS);
                } else if ("EN_ATTENTE".equals(status)) {
                    c.setForeground(UiTheme.WARNING);
                } else if ("ANNULEE".equals(status)) {
                    c.setForeground(UiTheme.DANGER);
                }
            }
            return c;
        }
    }
}
