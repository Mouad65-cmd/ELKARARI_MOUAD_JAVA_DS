package db;

import model.Reservation;
import model.Salle;
import model.Utilisateur;

import java.sql.*;
import java.util.*;

/**
 * Gère la connexion JDBC à la base de données ReservationDB (SQLite par défaut)
 * et implémente toutes les opérations CRUD ainsi que la vérification transactionnelle
 * et au niveau SGBD des conflits de réservation.
 */
public class DatabaseConnection {
    private static String jdbcUrl = "jdbc:sqlite:ReservationDB.db";
    private static final Object RESERVATION_LOCK = new Object();

    static {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            System.err.println("Driver SQLite JDBC introuvable : " + e.getMessage());
        }
    }

    private DatabaseConnection() {
    }

    public static synchronized void setDatabaseUrl(String url) {
        if (url != null && !url.isBlank()) {
            jdbcUrl = url;
        }
    }

    public static synchronized String getDatabaseUrl() {
        return jdbcUrl;
    }

    /**
     * Ouvre une connexion JDBC configurée avec les clés étrangères activées.
     */
    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON;");
            st.execute("PRAGMA busy_timeout = 5000;");
        }
        return conn;
    }

    /**
     * Crée les tables (avec clés primaires, étrangères et triggers anti-chevauchement)
     * et insère les données initiales si la base est vide.
     */
    public static synchronized void initializeDatabase() throws SQLException {
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS Utilisateur (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        nom TEXT NOT NULL,
                        email TEXT NOT NULL UNIQUE,
                        motDePasse TEXT NOT NULL,
                        role TEXT NOT NULL CHECK (role IN ('ADMIN', 'USER'))
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS Salle (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        nom TEXT NOT NULL UNIQUE,
                        type TEXT NOT NULL,
                        capacite INTEGER NOT NULL CHECK (capacite > 0),
                        disponible INTEGER NOT NULL DEFAULT 1 CHECK (disponible IN (0, 1))
                    );
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS Reservation (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        idUtilisateur INTEGER NOT NULL,
                        idSalle INTEGER NOT NULL,
                        date TEXT NOT NULL,
                        heureDebut TEXT NOT NULL,
                        heureFin TEXT NOT NULL,
                        motif TEXT NOT NULL,
                        statut TEXT NOT NULL DEFAULT 'CONFIRMEE'
                            CHECK (statut IN ('CONFIRMEE', 'EN_ATTENTE', 'ANNULEE')),
                        FOREIGN KEY (idUtilisateur) REFERENCES Utilisateur(id) ON DELETE CASCADE,
                        FOREIGN KEY (idSalle) REFERENCES Salle(id) ON DELETE CASCADE,
                        CHECK (heureDebut < heureFin)
                    );
                    """);

            // Déclencheurs SGBD garantissant l'absence de chevauchement au niveau de la base de données
            st.execute("""
                    CREATE TRIGGER IF NOT EXISTS trg_prevent_overlap_insert
                    BEFORE INSERT ON Reservation
                    WHEN NEW.statut <> 'ANNULEE'
                    BEGIN
                        SELECT CASE
                            WHEN EXISTS (
                                SELECT 1 FROM Reservation r
                                WHERE r.idSalle = NEW.idSalle
                                  AND r.date = NEW.date
                                  AND r.statut <> 'ANNULEE'
                                  AND r.heureDebut < NEW.heureFin
                                  AND r.heureFin > NEW.heureDebut
                            )
                            THEN RAISE(ABORT, 'CONFLIT_RESERVATION')
                        END;
                    END;
                    """);

            st.execute("""
                    CREATE TRIGGER IF NOT EXISTS trg_prevent_overlap_update
                    BEFORE UPDATE ON Reservation
                    WHEN NEW.statut <> 'ANNULEE'
                    BEGIN
                        SELECT CASE
                            WHEN EXISTS (
                                SELECT 1 FROM Reservation r
                                WHERE r.idSalle = NEW.idSalle
                                  AND r.date = NEW.date
                                  AND r.statut <> 'ANNULEE'
                                  AND r.id <> NEW.id
                                  AND r.heureDebut < NEW.heureFin
                                  AND r.heureFin > NEW.heureDebut
                            )
                            THEN RAISE(ABORT, 'CONFLIT_RESERVATION')
                        END;
                    END;
                    """);

            seedInitialData(conn);
        }
    }

    private static void seedInitialData(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM Utilisateur")) {
            if (rs.next() && rs.getInt(1) == 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO Utilisateur(nom, email, motDePasse, role) VALUES (?, ?, ?, ?)")) {
                    insertUser(ps, "Admin Principal", "admin@ecole.ma", "admin123", "ADMIN");
                    insertUser(ps, "Mouad Elkarari", "mouad@ecole.ma", "pass123", "USER");
                    insertUser(ps, "Sara Benali", "sara@ecole.ma", "pass123", "USER");
                    insertUser(ps, "Youssef Amrani", "youssef@ecole.ma", "pass123", "USER");
                }
            }
        }

        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM Salle")) {
            if (rs.next() && rs.getInt(1) == 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO Salle(nom, type, capacite, disponible) VALUES (?, ?, ?, ?)")) {
                    insertSalle(ps, "Amphi A", "Amphithéâtre", 200, 1);
                    insertSalle(ps, "Salle B101", "Cours", 45, 1);
                    insertSalle(ps, "Labo Info 1", "Salle TP", 30, 1);
                    insertSalle(ps, "Salle Réunion R1", "Réunion", 16, 1);
                    insertSalle(ps, "Salle Conférence", "Conférence", 80, 1);
                    insertSalle(ps, "Salle Maintenance M2", "Cours", 25, 0);
                }
            }
        }

        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM Reservation")) {
            if (rs.next() && rs.getInt(1) == 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO Reservation(idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                    insertReservationSeed(ps, 2, 1, "2026-12-01", "09:00", "11:00", "Soutenance PFE Génie Logiciel", "CONFIRMEE");
                    insertReservationSeed(ps, 3, 3, "2026-12-01", "14:00", "16:00", "TP Programmation Java Réseau", "CONFIRMEE");
                    insertReservationSeed(ps, 4, 4, "2026-12-02", "10:00", "12:00", "Réunion Club Informatique", "EN_ATTENTE");
                }
            }
        }
    }

    private static void insertUser(PreparedStatement ps, String nom, String email, String pass, String role) throws SQLException {
        ps.setString(1, nom);
        ps.setString(2, email);
        ps.setString(3, pass);
        ps.setString(4, role);
        ps.executeUpdate();
    }

    private static void insertSalle(PreparedStatement ps, String nom, String type, int capacite, int disponible) throws SQLException {
        ps.setString(1, nom);
        ps.setString(2, type);
        ps.setInt(3, capacite);
        ps.setInt(4, disponible);
        ps.executeUpdate();
    }

    private static void insertReservationSeed(PreparedStatement ps, int idUser, int idSalle, String date,
                                              String hDebut, String hFin, String motif, String statut) throws SQLException {
        ps.setInt(1, idUser);
        ps.setInt(2, idSalle);
        ps.setString(3, date);
        ps.setString(4, hDebut);
        ps.setString(5, hFin);
        ps.setString(6, motif);
        ps.setString(7, statut);
        ps.executeUpdate();
    }

    // ==================== AUTHENTIFICATION ====================

    public static Utilisateur authenticate(String email, String motDePasse) throws SQLException {
        String sql = "SELECT id, nom, email, motDePasse, role FROM Utilisateur WHERE LOWER(email) = LOWER(?) AND motDePasse = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email == null ? "" : email.trim());
            ps.setString(2, motDePasse == null ? "" : motDePasse);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new Utilisateur(
                            rs.getInt("id"),
                            rs.getString("nom"),
                            rs.getString("email"),
                            rs.getString("motDePasse"),
                            rs.getString("role")
                    );
                }
            }
        }
        return null;
    }

    // ==================== CRUD SALLES ====================

    public static List<Salle> getAllSalles() throws SQLException {
        List<Salle> salles = new ArrayList<>();
        String sql = "SELECT id, nom, type, capacite, disponible FROM Salle ORDER BY id";
        try (Connection conn = getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                salles.add(new Salle(
                        rs.getInt("id"),
                        rs.getString("nom"),
                        rs.getString("type"),
                        rs.getInt("capacite"),
                        rs.getInt("disponible") == 1
                ));
            }
        }
        return salles;
    }

    public static Salle addSalle(Salle salle) throws SQLException {
        String sql = "INSERT INTO Salle(nom, type, capacite, disponible) VALUES (?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, salle.getNom().trim());
            ps.setString(2, salle.getType().trim());
            ps.setInt(3, salle.getCapacite());
            ps.setInt(4, salle.isDisponible() ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    salle.setId(keys.getInt(1));
                }
            }
            return salle;
        }
    }

    public static boolean updateSalle(Salle salle) throws SQLException {
        String sql = "UPDATE Salle SET nom = ?, type = ?, capacite = ?, disponible = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, salle.getNom().trim());
            ps.setString(2, salle.getType().trim());
            ps.setInt(3, salle.getCapacite());
            ps.setInt(4, salle.isDisponible() ? 1 : 0);
            ps.setInt(5, salle.getId());
            return ps.executeUpdate() > 0;
        }
    }

    public static boolean deleteSalle(int idSalle) throws SQLException {
        String sql = "DELETE FROM Salle WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idSalle);
            return ps.executeUpdate() > 0;
        }
    }

    // ==================== CRUD RESERVATIONS (AVEC SYNCHRONISATION) ====================

    public static List<Reservation> getAllReservations() throws SQLException {
        return searchReservations(null, null, null);
    }

    public static List<Reservation> searchReservations(String keyword, String dateFilter, String statutFilter)
            throws SQLException {
        List<Reservation> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT r.id, r.idUtilisateur, r.idSalle, r.date, r.heureDebut, r.heureFin, r.motif, r.statut,
                       u.nom AS nomUtilisateur, s.nom AS nomSalle
                FROM Reservation r
                JOIN Utilisateur u ON r.idUtilisateur = u.id
                JOIN Salle s ON r.idSalle = s.id
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();

        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(r.motif) LIKE ? OR LOWER(s.nom) LIKE ? OR LOWER(u.nom) LIKE ?)");
            String like = "%" + keyword.trim().toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (dateFilter != null && !dateFilter.isBlank()) {
            sql.append(" AND r.date = ?");
            params.add(dateFilter.trim());
        }
        if (statutFilter != null && !statutFilter.isBlank() && !"TOUS".equalsIgnoreCase(statutFilter)) {
            sql.append(" AND r.statut = ?");
            params.add(statutFilter.trim().toUpperCase());
        }
        sql.append(" ORDER BY r.date DESC, r.heureDebut ASC, r.id DESC");

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapReservation(rs));
                }
            }
        }
        return list;
    }

    /**
     * Crée une réservation de façon atomique et synchronisée.
     * Vérifie la disponibilité de la salle et l'absence de chevauchement horaire
     * au niveau de la transaction et des déclencheurs SQLite.
     */
    public static Reservation createReservation(Reservation r) throws SQLException, ConflictException {
        validateReservationTime(r);
        String statut = (r.getStatut() == null || r.getStatut().isBlank()) ? "CONFIRMEE" : r.getStatut().toUpperCase();
        r.setStatut(statut);

        synchronized (RESERVATION_LOCK) {
            try (Connection conn = getConnection()) {
                try (Statement st = conn.createStatement()) {
                    st.execute("BEGIN IMMEDIATE;");
                }
                try {
                    checkSalleDisponible(conn, r.getIdSalle());
                    if (!"ANNULEE".equals(statut)) {
                        checkOverlap(conn, r.getIdSalle(), r.getDate(), r.getHeureDebut(), r.getHeureFin(), -1);
                    }

                    String sql = """
                            INSERT INTO Reservation(idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """;
                    try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setInt(1, r.getIdUtilisateur());
                        ps.setInt(2, r.getIdSalle());
                        ps.setString(3, r.getDate().trim());
                        ps.setString(4, r.getHeureDebut().trim());
                        ps.setString(5, r.getHeureFin().trim());
                        ps.setString(6, r.getMotif().trim());
                        ps.setString(7, statut);
                        ps.executeUpdate();
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            if (keys.next()) {
                                r.setId(keys.getInt(1));
                            }
                        }
                    }

                    try (Statement st = conn.createStatement()) {
                        st.execute("COMMIT;");
                    }
                    return getReservationById(r.getId());
                } catch (SQLException ex) {
                    rollbackQuietly(conn);
                    if (ex.getMessage() != null && ex.getMessage().contains("CONFLIT_RESERVATION")) {
                        throw new ConflictException("Salle indisponible : créneau déjà réservé (vérification base de données).");
                    }
                    throw ex;
                } catch (ConflictException ex) {
                    rollbackQuietly(conn);
                    throw ex;
                }
            }
        }
    }

    /**
     * Met à jour une réservation existante avec vérification anti-chevauchement.
     */
    public static Reservation updateReservation(Reservation r) throws SQLException, ConflictException {
        validateReservationTime(r);
        String statut = (r.getStatut() == null || r.getStatut().isBlank()) ? "CONFIRMEE" : r.getStatut().toUpperCase();
        r.setStatut(statut);

        synchronized (RESERVATION_LOCK) {
            try (Connection conn = getConnection()) {
                try (Statement st = conn.createStatement()) {
                    st.execute("BEGIN IMMEDIATE;");
                }
                try {
                    checkSalleDisponible(conn, r.getIdSalle());
                    if (!"ANNULEE".equals(statut)) {
                        checkOverlap(conn, r.getIdSalle(), r.getDate(), r.getHeureDebut(), r.getHeureFin(), r.getId());
                    }

                    String sql = """
                            UPDATE Reservation
                            SET idSalle = ?, date = ?, heureDebut = ?, heureFin = ?, motif = ?, statut = ?
                            WHERE id = ?
                            """;
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setInt(1, r.getIdSalle());
                        ps.setString(2, r.getDate().trim());
                        ps.setString(3, r.getHeureDebut().trim());
                        ps.setString(4, r.getHeureFin().trim());
                        ps.setString(5, r.getMotif().trim());
                        ps.setString(6, statut);
                        ps.setInt(7, r.getId());
                        int updated = ps.executeUpdate();
                        if (updated == 0) {
                            throw new ConflictException("Réservation introuvable (ID=" + r.getId() + ").");
                        }
                    }

                    try (Statement st = conn.createStatement()) {
                        st.execute("COMMIT;");
                    }
                    return getReservationById(r.getId());
                } catch (SQLException ex) {
                    rollbackQuietly(conn);
                    if (ex.getMessage() != null && ex.getMessage().contains("CONFLIT_RESERVATION")) {
                        throw new ConflictException("Salle indisponible : créneau déjà réservé (vérification base de données).");
                    }
                    throw ex;
                } catch (ConflictException ex) {
                    rollbackQuietly(conn);
                    throw ex;
                }
            }
        }
    }

    public static boolean cancelReservation(int idReservation) throws SQLException {
        String sql = "UPDATE Reservation SET statut = 'ANNULEE' WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idReservation);
            return ps.executeUpdate() > 0;
        }
    }

    public static boolean deleteReservation(int idReservation) throws SQLException {
        String sql = "DELETE FROM Reservation WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idReservation);
            return ps.executeUpdate() > 0;
        }
    }

    public static Reservation getReservationById(int id) throws SQLException {
        String sql = """
                SELECT r.id, r.idUtilisateur, r.idSalle, r.date, r.heureDebut, r.heureFin, r.motif, r.statut,
                       u.nom AS nomUtilisateur, s.nom AS nomSalle
                FROM Reservation r
                JOIN Utilisateur u ON r.idUtilisateur = u.id
                JOIN Salle s ON r.idSalle = s.id
                WHERE r.id = ?
                """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapReservation(rs);
                }
            }
        }
        return null;
    }

    // ==================== STATISTIQUES TABLEAU DE BORD ====================

    public static Map<String, Object> getDashboardStats() throws SQLException {
        Map<String, Object> stats = new LinkedHashMap<>();
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*), SUM(CASE WHEN disponible = 1 THEN 1 ELSE 0 END) FROM Salle")) {
                if (rs.next()) {
                    stats.put("totalSalles", rs.getInt(1));
                    stats.put("sallesDisponibles", rs.getInt(2));
                }
            }
            try (ResultSet rs = st.executeQuery("""
                    SELECT COUNT(*),
                           SUM(CASE WHEN statut = 'CONFIRMEE' THEN 1 ELSE 0 END),
                           SUM(CASE WHEN statut = 'EN_ATTENTE' THEN 1 ELSE 0 END),
                           SUM(CASE WHEN statut = 'ANNULEE' THEN 1 ELSE 0 END)
                    FROM Reservation
                    """)) {
                if (rs.next()) {
                    stats.put("totalReservations", rs.getInt(1));
                    stats.put("reservationsConfirmees", rs.getInt(2));
                    stats.put("reservationsEnAttente", rs.getInt(3));
                    stats.put("reservationsAnnulees", rs.getInt(4));
                }
            }

            List<String[]> parSalle = new ArrayList<>();
            try (ResultSet rs = st.executeQuery("""
                    SELECT s.nom, s.type, s.capacite, s.disponible,
                           COUNT(CASE WHEN r.statut <> 'ANNULEE' THEN r.id END) AS nbActive
                    FROM Salle s
                    LEFT JOIN Reservation r ON s.id = r.idSalle
                    GROUP BY s.id, s.nom, s.type, s.capacite, s.disponible
                    ORDER BY nbActive DESC, s.nom ASC
                    """)) {
                while (rs.next()) {
                    parSalle.add(new String[]{
                            rs.getString("nom"),
                            rs.getString("type"),
                            String.valueOf(rs.getInt("capacite")),
                            rs.getInt("disponible") == 1 ? "Disponible" : "Indisponible",
                            String.valueOf(rs.getInt("nbActive"))
                    });
                }
            }
            stats.put("reservationsParSalle", parSalle);
        }
        return stats;
    }

    // ==================== UTILITAIRES INTERNES ====================

    private static void validateReservationTime(Reservation r) throws ConflictException {
        if (r == null) {
            throw new ConflictException("Données de réservation manquantes.");
        }
        if (r.getDate() == null || !r.getDate().trim().matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new ConflictException("Format de date invalide (attendu : YYYY-MM-DD).");
        }
        if (r.getHeureDebut() == null || !r.getHeureDebut().trim().matches("\\d{2}:\\d{2}")
                || r.getHeureFin() == null || !r.getHeureFin().trim().matches("\\d{2}:\\d{2}")) {
            throw new ConflictException("Format d'heure invalide (attendu : HH:mm).");
        }
        if (r.getHeureDebut().trim().compareTo(r.getHeureFin().trim()) >= 0) {
            throw new ConflictException("L'heure de début doit être strictement antérieure à l'heure de fin.");
        }
        if (r.getMotif() == null || r.getMotif().isBlank()) {
            throw new ConflictException("Le motif de réservation est obligatoire.");
        }
    }

    private static void checkSalleDisponible(Connection conn, int idSalle) throws SQLException, ConflictException {
        String sql = "SELECT nom, disponible FROM Salle WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idSalle);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ConflictException("La salle demandée n'existe pas.");
                }
                if (rs.getInt("disponible") != 1) {
                    throw new ConflictException("La salle \"" + rs.getString("nom") + "\" est actuellement indisponible.");
                }
            }
        }
    }

    private static void checkOverlap(Connection conn, int idSalle, String date, String heureDebut,
                                     String heureFin, int excludeReservationId) throws SQLException, ConflictException {
        String sql = """
                SELECT id, heureDebut, heureFin
                FROM Reservation
                WHERE idSalle = ?
                  AND date = ?
                  AND statut <> 'ANNULEE'
                  AND id <> ?
                  AND heureDebut < ?
                  AND heureFin > ?
                LIMIT 1
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idSalle);
            ps.setString(2, date.trim());
            ps.setInt(3, excludeReservationId);
            ps.setString(4, heureFin.trim());
            ps.setString(5, heureDebut.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new ConflictException(String.format(
                            "Salle indisponible : créneau en conflit avec la réservation #%d (%s - %s).",
                            rs.getInt("id"), rs.getString("heureDebut"), rs.getString("heureFin")));
                }
            }
        }
    }

    private static void rollbackQuietly(Connection conn) {
        try (Statement st = conn.createStatement()) {
            st.execute("ROLLBACK;");
        } catch (SQLException ignored) {
        }
    }

    private static Reservation mapReservation(ResultSet rs) throws SQLException {
        Reservation r = new Reservation(
                rs.getInt("id"),
                rs.getInt("idUtilisateur"),
                rs.getInt("idSalle"),
                rs.getString("date"),
                rs.getString("heureDebut"),
                rs.getString("heureFin"),
                rs.getString("motif"),
                rs.getString("statut")
        );
        r.setNomUtilisateur(rs.getString("nomUtilisateur"));
        r.setNomSalle(rs.getString("nomSalle"));
        return r;
    }

    /**
     * Exception métier levée lorsqu'une salle est indisponible ou qu'un créneau se chevauche.
     */
    public static class ConflictException extends Exception {
        public ConflictException(String message) {
            super(message);
        }
    }
}
