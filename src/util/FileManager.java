package util;

import model.Reservation;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Gestionnaire de fichiers :
 * 1. Journalisation dans logs.txt (date, utilisateur, opération, résultat)
 * 2. Exportation des réservations en CSV
 * 3. Sauvegarde et lecture binaire par sérialisation Java
 */
public class FileManager {
    private static final String DEFAULT_LOG_FILE = "logs.txt";
    private static final DateTimeFormatter LOG_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Object LOG_LOCK = new Object();

    private FileManager() {
    }

    /**
     * Enregistre une ligne de journalisation dans logs.txt de façon thread-safe.
     */
    public static void log(String utilisateur, String operation, String resultat) {
        logToFile(DEFAULT_LOG_FILE, utilisateur, operation, resultat);
    }

    public static void logToFile(String logPath, String utilisateur, String operation, String resultat) {
        String timestamp = LocalDateTime.now().format(LOG_DATE_FORMAT);
        String userLabel = (utilisateur == null || utilisateur.isBlank()) ? "ANONYME" : utilisateur;
        String line = String.format("[%s] | Utilisateur: %s | Opération: %s | Résultat: %s",
                timestamp, userLabel, operation, resultat);

        synchronized (LOG_LOCK) {
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(logPath, true), StandardCharsets.UTF_8))) {
                writer.write(line);
                writer.newLine();
            } catch (IOException e) {
                System.err.println("Erreur d'écriture dans " + logPath + ": " + e.getMessage());
            }
        }
    }

    /**
     * Lit tout le contenu du fichier logs.txt.
     */
    public static String readLogs() throws IOException {
        return readLogs(DEFAULT_LOG_FILE);
    }

    public static String readLogs(String logPath) throws IOException {
        File file = new File(logPath);
        if (!file.exists()) {
            return "Aucun log enregistré pour le moment.";
        }
        StringBuilder sb = new StringBuilder();
        synchronized (LOG_LOCK) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append(System.lineSeparator());
                }
            }
        }
        return sb.toString();
    }

    /**
     * Exporte la liste des réservations dans un fichier CSV.
     */
    public static void exportReservationsToCSV(List<Reservation> reservations, File targetFile) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(targetFile), StandardCharsets.UTF_8))) {
            // BOM UTF-8 pour compatibilité Excel
            writer.write('\uFEFF');
            writer.write("ID;ID_Utilisateur;Utilisateur;ID_Salle;Salle;Date;HeureDebut;HeureFin;Motif;Statut");
            writer.newLine();

            if (reservations != null) {
                for (Reservation r : reservations) {
                    String line = String.join(";",
                            String.valueOf(r.getId()),
                            String.valueOf(r.getIdUtilisateur()),
                            escapeCsv(r.getNomUtilisateur()),
                            String.valueOf(r.getIdSalle()),
                            escapeCsv(r.getNomSalle()),
                            escapeCsv(r.getDate()),
                            escapeCsv(r.getHeureDebut()),
                            escapeCsv(r.getHeureFin()),
                            escapeCsv(r.getMotif()),
                            escapeCsv(r.getStatut())
                    );
                    writer.write(line);
                    writer.newLine();
                }
            }
        }
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replace("\"", "\"\"");
        if (cleaned.contains(";") || cleaned.contains(",") || cleaned.contains("\"") || cleaned.contains("\n")) {
            return "\"" + cleaned + "\"";
        }
        return cleaned;
    }

    /**
     * Sauvegarde la liste des réservations dans un fichier binaire via ObjectOutputStream.
     */
    public static void saveReservationsBinary(List<Reservation> reservations, File targetFile) throws IOException {
        List<Reservation> copy = reservations == null ? new ArrayList<>() : new ArrayList<>(reservations);
        try (ObjectOutputStream oos = new ObjectOutputStream(
                new BufferedOutputStream(new FileOutputStream(targetFile)))) {
            oos.writeObject(copy);
            oos.flush();
        }
    }

    /**
     * Lit une liste de réservations depuis un fichier binaire sérialisé via ObjectInputStream.
     */
    @SuppressWarnings("unchecked")
    public static List<Reservation> loadReservationsBinary(File sourceFile)
            throws IOException, ClassNotFoundException {
        try (ObjectInputStream ois = new ObjectInputStream(
                new BufferedInputStream(new FileInputStream(sourceFile)))) {
            Object obj = ois.readObject();
            if (obj instanceof List<?>) {
                return (List<Reservation>) obj;
            }
            throw new IOException("Le fichier binaire ne contient pas une liste de réservations valide.");
        }
    }
}
