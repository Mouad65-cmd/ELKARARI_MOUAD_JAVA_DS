package test;

import client.ReservationClient;
import db.DatabaseConnection;
import db.DatabaseExporter;
import model.Reservation;
import model.Salle;
import model.Utilisateur;
import network.Response;
import server.ReservationServer;
import util.FileManager;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Suite de tests et validation couvrant les 5 exigences de la section 6 :
 * 1. Authentification et opérations CRUD
 * 2. Connexion simultanée d'au moins 3 clients
 * 3. Réservations concurrentes sur créneaux qui se chevauchent
 * 4. Génération de logs.txt, export CSV et sérialisation binaire
 * 5. Comportement du client en cas de perte de connexion avec le serveur
 */
public class ValidationSuite {
    private static final int TEST_PORT = 5055;

    public static void main(String[] args) {
        System.out.println("============================================================");
        System.out.println("  SUITE DE TESTS & VALIDATION - GESTION RESERVATIONS");
        System.out.println("============================================================");

        String originalUrl = DatabaseConnection.getDatabaseUrl();
        File testDb = new File("test_validation.db");
        if (testDb.exists()) {
            testDb.delete();
        }
        DatabaseConnection.setDatabaseUrl("jdbc:sqlite:" + testDb.getAbsolutePath());

        ReservationServer server = new ReservationServer(TEST_PORT);
        try {
            server.startInBackground();

            test1AuthAndCrud();
            test2ThreeSimultaneousClients(server);
            test3ConcurrentOverlappingReservations();
            test4FileGenerationAndExports();
            test5ServerDisconnectBehavior(server);

            System.out.println("\n[SUCCÈS GLOBAL] Tous les 5 tests de validation ont réussi !");
        } catch (Throwable t) {
            System.err.println("\n[ÉCHEC] " + t.getMessage());
            t.printStackTrace();
            System.exit(1);
        } finally {
            server.stop();
            DatabaseConnection.setDatabaseUrl(originalUrl);
            if (testDb.exists()) {
                testDb.delete();
            }
        }
    }

    private static void test1AuthAndCrud() throws Exception {
        System.out.println("\n--- Test 1 : Authentification et opérations CRUD ---");
        ReservationClient client = new ReservationClient("localhost", TEST_PORT);
        client.connect();

        // Échec mauvais mot de passe
        Response badLogin = client.login("mouad@ecole.ma", "mauvais");
        assertTrue(!badLogin.isSuccess(), "Un mauvais mot de passe doit échouer.");

        // Succès Admin
        Response adminLogin = client.login("admin@ecole.ma", "admin123");
        assertTrue(adminLogin.isSuccess(), "Authentification ADMIN doit réussir.");
        Utilisateur admin = (Utilisateur) adminLogin.getData();

        // CRUD Salle par Admin
        Salle newSalle = new Salle(0, "Salle Test T1", "TP", 28, true);
        Response addSalleResp = client.addSalle(newSalle);
        assertTrue(addSalleResp.isSuccess(), "Ajout de salle par ADMIN doit réussir.");
        Salle createdSalle = (Salle) addSalleResp.getData();

        createdSalle.setCapacite(35);
        assertTrue(client.updateSalle(createdSalle).isSuccess(), "Modification de salle doit réussir.");

        // CRUD Réservation
        Reservation r = new Reservation(0, admin.getId(), createdSalle.getId(),
                "2026-12-10", "08:30", "10:30", "Cours Java Avancé", "CONFIRMEE");
        Response createRes = client.addReservation(r);
        assertTrue(createRes.isSuccess(), "Création réservation doit réussir.");
        Reservation createdRes = (Reservation) createRes.getData();

        // Recherche
        Response searchResp = client.searchReservations("Java Avancé", "2026-12-10", "CONFIRMEE");
        assertTrue(searchResp.isSuccess(), "Recherche réservation doit réussir.");
        @SuppressWarnings("unchecked")
        List<Reservation> found = (List<Reservation>) searchResp.getData();
        assertTrue(found.size() == 1, "La recherche doit retourner exactement 1 réservation.");

        // Modification
        createdRes.setMotif("Cours Java Réseau & Threads");
        Response updateRes = client.updateReservation(createdRes);
        assertTrue(updateRes.isSuccess(), "Modification réservation doit réussir.");

        // Annulation
        assertTrue(client.cancelReservation(createdRes.getId()).isSuccess(), "Annulation réservation doit réussir.");

        // Suppression réservation & salle
        assertTrue(client.deleteReservation(createdRes.getId()).isSuccess(), "Suppression réservation doit réussir.");
        assertTrue(client.deleteSalle(createdSalle.getId()).isSuccess(), "Suppression salle doit réussir.");

        client.logout();
        System.out.println("[OK] Test 1 validé.");
    }

    private static void test2ThreeSimultaneousClients(ReservationServer server) throws Exception {
        System.out.println("\n--- Test 2 : Connexion simultanée d'au moins 3 clients ---");
        ReservationClient c1 = new ReservationClient("localhost", TEST_PORT);
        ReservationClient c2 = new ReservationClient("localhost", TEST_PORT);
        ReservationClient c3 = new ReservationClient("localhost", TEST_PORT);

        c1.connect();
        c2.connect();
        c3.connect();

        assertTrue(c1.login("mouad@ecole.ma", "pass123").isSuccess(), "Client 1 connecté");
        assertTrue(c2.login("sara@ecole.ma", "pass123").isSuccess(), "Client 2 connecté");
        assertTrue(c3.login("youssef@ecole.ma", "pass123").isSuccess(), "Client 3 connecté");

        Thread.sleep(100);
        int active = server.getActiveClientCount();
        System.out.println("Clients actifs simultanément sur le serveur : " + active);
        assertTrue(active >= 3, "Le serveur doit gérer au moins 3 clients simultanément.");

        // Chacun consulte les salles en parallèle
        assertTrue(c1.getSalles().isSuccess(), "Client 1 consulte les salles");
        assertTrue(c2.getSalles().isSuccess(), "Client 2 consulte les salles");
        assertTrue(c3.getSalles().isSuccess(), "Client 3 consulte les salles");

        c1.logout();
        c2.logout();
        c3.logout();
        System.out.println("[OK] Test 2 validé.");
    }

    private static void test3ConcurrentOverlappingReservations() throws Exception {
        System.out.println("\n--- Test 3 : Réservations concurrentes (chevauchement horaire) ---");
        int nbClients = 3;
        String[][] emails = {
                {"mouad@ecole.ma", "pass123", "10:00", "12:00"},
                {"sara@ecole.ma", "pass123", "10:30", "12:30"},
                {"youssef@ecole.ma", "pass123", "11:00", "13:00"}
        };

        CountDownLatch readyLatch = new CountDownLatch(nbClients);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Response> results = Collections.synchronizedList(new ArrayList<>());

        ExecutorService pool = Executors.newFixedThreadPool(nbClients);
        for (int i = 0; i < nbClients; i++) {
            final int idx = i;
            pool.submit(() -> {
                ReservationClient client = new ReservationClient("localhost", TEST_PORT);
                try {
                    client.connect();
                    Response login = client.login(emails[idx][0], emails[idx][1]);
                    Utilisateur u = (Utilisateur) login.getData();

                    readyLatch.countDown();
                    startLatch.await();

                    Reservation r = new Reservation(0, u.getId(), 1, "2026-12-20",
                            emails[idx][2], emails[idx][3],
                            "Réservation concurrente #" + (idx + 1), "CONFIRMEE");
                    Response resp = client.addReservation(r);
                    results.add(resp);
                    System.out.println("  -> " + emails[idx][0] + " (" + emails[idx][2] + "-" + emails[idx][3]
                            + ") => success=" + resp.isSuccess() + " | " + resp.getMessage());
                } catch (Exception e) {
                    results.add(Response.error(e.getMessage()));
                } finally {
                    client.closeQuietly();
                }
            });
        }

        readyLatch.await(5, TimeUnit.SECONDS);
        startLatch.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS), "Tous les threads doivent se terminer.");

        long successCount = results.stream().filter(Response::isSuccess).count();
        long failureCount = results.stream().filter(r -> !r.isSuccess()).count();

        assertTrue(successCount == 1, "Exactement UN client doit obtenir la réservation (obtenu: " + successCount + ").");
        assertTrue(failureCount == 2, "Les deux autres clients doivent être refusés (obtenu: " + failureCount + ").");

        // Vérification directe au niveau du SGBD (le trigger SQLite doit aussi bloquer un INSERT direct)
        boolean triggerBlocked = false;
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO Reservation(idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) "
                             + "VALUES (2, 1, '2026-12-20', '10:15', '11:15', 'Bypass direct SQL', 'CONFIRMEE')")) {
            ps.executeUpdate();
        } catch (SQLException ex) {
            triggerBlocked = ex.getMessage() != null && ex.getMessage().contains("CONFLIT_RESERVATION");
        }
        assertTrue(triggerBlocked, "Le déclencheur SGBD doit bloquer tout chevauchement au niveau base de données.");
        System.out.println("[OK] Test 3 validé (1 succès, 2 refus + garantie SGBD).");
    }

    private static void test4FileGenerationAndExports() throws Exception {
        System.out.println("\n--- Test 4 : Fichiers logs.txt, CSV, binaire (.ser) et export SQL ---");
        File logFile = new File("logs.txt");
        assertTrue(logFile.exists() && logFile.length() > 0, "logs.txt doit être généré et non vide.");

        List<Reservation> all = DatabaseConnection.getAllReservations();
        assertTrue(!all.isEmpty(), "La liste des réservations ne doit pas être vide.");

        File csvFile = new File("test_export.csv");
        File binFile = new File("test_backup.ser");
        File sqlFile = new File("test_export.sql");
        try {
            FileManager.exportReservationsToCSV(all, csvFile);
            assertTrue(csvFile.exists() && csvFile.length() > 0, "Le fichier CSV doit exister.");
            String csvContent = Files.readString(csvFile.toPath());
            assertTrue(csvContent.contains("ID;ID_Utilisateur;Utilisateur"), "L'en-tête CSV doit être présent.");

            FileManager.saveReservationsBinary(all, binFile);
            assertTrue(binFile.exists() && binFile.length() > 0, "Le fichier binaire .ser doit exister.");
            List<Reservation> readBack = FileManager.loadReservationsBinary(binFile);
            assertTrue(readBack.size() == all.size(), "Le nombre de réservations relues doit correspondre.");

            DatabaseExporter.exportToSql(sqlFile);
            assertTrue(sqlFile.exists() && sqlFile.length() > 0, "L'export SQL doit être généré.");
        } finally {
            csvFile.delete();
            binFile.delete();
            sqlFile.delete();
        }
        System.out.println("[OK] Test 4 validé.");
    }

    private static void test5ServerDisconnectBehavior(ReservationServer server) throws Exception {
        System.out.println("\n--- Test 5 : Comportement du client en cas de perte de connexion ---");
        ReservationClient client = new ReservationClient("localhost", TEST_PORT);
        client.connect();
        assertTrue(client.login("mouad@ecole.ma", "pass123").isSuccess(), "Client connecté avant arrêt serveur");

        // Arrêt brutal du serveur
        server.stop();
        Thread.sleep(150);

        boolean disconnectHandledCleanly = false;
        try {
            client.getReservations();
        } catch (IOException ex) {
            disconnectHandledCleanly = ex.getMessage() != null
                    && ex.getMessage().contains("Perte de connexion");
            System.out.println("  -> Exception capturée proprement côté client : " + ex.getMessage());
        }
        assertTrue(disconnectHandledCleanly, "Le client doit détecter proprement la perte de connexion avec IOException.");
        assertTrue(!client.isConnected(), "Le client doit se marquer déconnecté après la coupure.");

        // Redémarrage du serveur et reconnexion
        server.startInBackground();
        client.connect();
        assertTrue(client.login("mouad@ecole.ma", "pass123").isSuccess(), "Le client doit pouvoir se reconnecter.");
        client.logout();
        System.out.println("[OK] Test 5 validé.");
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Assertion échouée : " + message);
        }
    }
}
