-- ============================================================
-- Export SQL de la base de données : ReservationDB
-- Généré le : 2026-11-27T11:25:57.101587
-- ============================================================

-- Pour MySQL / MariaDB, décommenter les deux lignes ci-dessous :
-- CREATE DATABASE IF NOT EXISTS ReservationDB CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
-- USE ReservationDB;

DROP TABLE IF EXISTS Reservation;
DROP TABLE IF EXISTS Salle;
DROP TABLE IF EXISTS Utilisateur;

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

-- Données de la table Utilisateur
INSERT INTO Utilisateur (id, nom, email, motDePasse, role) VALUES (1, 'Admin Principal', 'admin@ecole.ma', 'admin123', 'ADMIN');
INSERT INTO Utilisateur (id, nom, email, motDePasse, role) VALUES (2, 'Mouad Elkarari', 'mouad@ecole.ma', 'pass123', 'USER');
INSERT INTO Utilisateur (id, nom, email, motDePasse, role) VALUES (3, 'Sara Benali', 'sara@ecole.ma', 'pass123', 'USER');
INSERT INTO Utilisateur (id, nom, email, motDePasse, role) VALUES (4, 'Youssef Amrani', 'youssef@ecole.ma', 'pass123', 'USER');

-- Données de la table Salle
INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (1, 'Amphi A', 'Amphithéâtre', 200, 1);
INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (2, 'Salle B101', 'Cours', 45, 1);
INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (3, 'Labo Info 1', 'Salle TP', 30, 1);
INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (4, 'Salle Réunion R1', 'Réunion', 16, 1);
INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (5, 'Salle Conférence', 'Conférence', 80, 1);
INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (6, 'Salle Maintenance M2', 'Cours', 25, 0);
INSERT INTO Salle (id, nom, type, capacite, disponible) VALUES (7, 'SALLE 3', 'COURS', 30, 1);

-- Données de la table Reservation
INSERT INTO Reservation (id, idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) VALUES (1, 2, 1, '2026-12-01', '09:00', '11:00', 'Soutenance PFE Génie Logiciel', 'CONFIRMEE');
INSERT INTO Reservation (id, idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) VALUES (2, 3, 3, '2026-12-01', '14:00', '16:00', 'TP Programmation Java Réseau', 'CONFIRMEE');
INSERT INTO Reservation (id, idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) VALUES (3, 4, 4, '2026-12-02', '10:00', '12:00', 'Réunion Club Informatique', 'EN_ATTENTE');
INSERT INTO Reservation (id, idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) VALUES (4, 1, 1, '2026-12-05', '09:00', '11:00', 'TEST', 'CONFIRMEE');
