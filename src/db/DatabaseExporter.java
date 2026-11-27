package db;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDateTime;

/**
 * Exporte la base de données ReservationDB vers un script SQL complet
 * (structure des tables avec clés primaires/étrangères + données insérées).
 */
public class DatabaseExporter {

    private DatabaseExporter() {
    }

    public static void exportToSql(File outputFile) throws SQLException, IOException {
        File parent = outputFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        try (Connection conn = DatabaseConnection.getConnection();
             BufferedWriter w = new BufferedWriter(
                     new OutputStreamWriter(new FileOutputStream(outputFile), StandardCharsets.UTF_8))) {

            w.write("-- ============================================================\n");
            w.write("-- Export SQL de la base de données : ReservationDB\n");
            w.write("-- Généré le : " + LocalDateTime.now() + "\n");
            w.write("-- ============================================================\n\n");

            w.write("-- Pour MySQL / MariaDB, décommenter les deux lignes ci-dessous :\n");
            w.write("-- CREATE DATABASE IF NOT EXISTS ReservationDB CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;\n");
            w.write("-- USE ReservationDB;\n\n");

            w.write("DROP TABLE IF EXISTS Reservation;\n");
            w.write("DROP TABLE IF EXISTS Salle;\n");
            w.write("DROP TABLE IF EXISTS Utilisateur;\n\n");

            w.write("""
                    CREATE TABLE Utilisateur (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        nom VARCHAR(100) NOT NULL,
                        email VARCHAR(150) NOT NULL UNIQUE,
                        motDePasse VARCHAR(150) NOT NULL,
                        role VARCHAR(20) NOT NULL CHECK (role IN ('ADMIN', 'USER'))
                    );

                    CREATE TABLE Salle (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        nom VARCHAR(100) NOT NULL UNIQUE,
                        type VARCHAR(60) NOT NULL,
                        capacite INTEGER NOT NULL CHECK (capacite > 0),
                        disponible INTEGER NOT NULL DEFAULT 1 CHECK (disponible IN (0, 1))
                    );

                    CREATE TABLE Reservation (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        idUtilisateur INTEGER NOT NULL,
                        idSalle INTEGER NOT NULL,
                        date VARCHAR(10) NOT NULL,
                        heureDebut VARCHAR(5) NOT NULL,
                        heureFin VARCHAR(5) NOT NULL,
                        motif VARCHAR(255) NOT NULL,
                        statut VARCHAR(20) NOT NULL DEFAULT 'CONFIRMEE'
                            CHECK (statut IN ('CONFIRMEE', 'EN_ATTENTE', 'ANNULEE')),
                        FOREIGN KEY (idUtilisateur) REFERENCES Utilisateur(id) ON DELETE CASCADE,
                        FOREIGN KEY (idSalle) REFERENCES Salle(id) ON DELETE CASCADE,
                        CHECK (heureDebut < heureFin)
                    );

                    CREATE TRIGGER trg_prevent_overlap_insert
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

                    CREATE TRIGGER trg_prevent_overlap_update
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

            // Export des utilisateurs
            w.write("-- Données de la table Utilisateur\n");
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT id, nom, email, motDePasse, role FROM Utilisateur ORDER BY id")) {
                while (rs.next()) {
                    w.write(String.format(
                            "INSERT INTO Utilisateur (id, nom, email, motDePasse, role) VALUES (%d, '%s', '%s', '%s', '%s');%n",
                            rs.getInt("id"),
                            esc(rs.getString("nom")),
                            esc(rs.getString("email")),
                            esc(rs.getString("motDePasse")),
                            esc(rs.getString("role"))));
                }
            }
            w.write("\n");

            // Export des salles
            w.write("-- Données de la table Salle\n");
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT id, nom, type, capacite, disponible FROM Salle ORDER BY id")) {
                while (rs.next()) {
                    w.write(String.format(
                            "INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (%d, '%s', '%s', %d, %d);%n",
                            rs.getInt("id"),
                            esc(rs.getString("nom")),
                            esc(rs.getString("type")),
                            rs.getInt("capacite"),
                            rs.getInt("disponible")));
                }
            }
            w.write("\n");

            // Export des réservations
            w.write("-- Données de la table Reservation\n");
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT id, idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut FROM Reservation ORDER BY id")) {
                while (rs.next()) {
                    w.write(String.format(
                            "INSERT INTO Reservation (id, idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) "
                                    + "VALUES (%d, %d, %d, '%s', '%s', '%s', '%s', '%s');%n",
                            rs.getInt("id"),
                            rs.getInt("idUtilisateur"),
                            rs.getInt("idSalle"),
                            esc(rs.getString("date")),
                            esc(rs.getString("heureDebut")),
                            esc(rs.getString("heureFin")),
                            esc(rs.getString("motif")),
                            esc(rs.getString("statut"))));
                }
            }
        }
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("'", "''");
    }

    public static void main(String[] args) throws Exception {
        DatabaseConnection.initializeDatabase();
        File out = new File(args.length > 0 ? args[0] : "database/ReservationDB.sql");
        exportToSql(out);
        System.out.println("Base de données exportée vers : " + out.getAbsolutePath());
    }
}
