package server;

import db.DatabaseConnection;
import model.Reservation;
import model.Salle;
import model.Utilisateur;
import network.Request;
import network.RequestType;
import network.Response;
import util.FileManager;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * Gère la communication avec un client connecté dans un thread indépendant.
 */
public class ClientHandler implements Runnable {
    private static final Object BOOKING_SYNC_LOCK = new Object();

    private final Socket socket;
    private final ReservationServer server;
    private final int clientNumber;
    private Utilisateur currentUser;

    public ClientHandler(Socket socket, ReservationServer server, int clientNumber) {
        this.socket = socket;
        this.server = server;
        this.clientNumber = clientNumber;
    }

    @Override
    public void run() {
        String clientLabel = "Client#" + clientNumber + " (" + socket.getRemoteSocketAddress() + ")";
        server.logServer("Connexion acceptée : " + clientLabel);

        try (ObjectOutputStream oos = new ObjectOutputStream(socket.getOutputStream())) {
            oos.flush();
            try (ObjectInputStream ois = new ObjectInputStream(socket.getInputStream())) {
                while (!socket.isClosed() && server.isRunning()) {
                    Object obj = ois.readObject();
                    if (!(obj instanceof Request request)) {
                        oos.writeObject(Response.error("Requête invalide reçue par le serveur."));
                        oos.flush();
                        oos.reset();
                        continue;
                    }

                    Response response = handleRequest(request);
                    oos.writeObject(response);
                    oos.flush();
                    oos.reset();

                    if (request.getType() == RequestType.LOGOUT) {
                        break;
                    }
                }
            }
        } catch (EOFException | SocketException e) {
            server.logServer("Déconnexion du client : " + clientLabel);
        } catch (IOException | ClassNotFoundException e) {
            server.logServer("Erreur réseau sur " + clientLabel + " : " + e.getMessage());
        } finally {
            server.onClientDisconnected(this);
            try {
                if (!socket.isClosed()) {
                    socket.close();
                }
            } catch (IOException ignored) {
            }
        }
    }

    private Response handleRequest(Request req) {
        String actor = currentUser != null ? currentUser.getEmail() : "Client#" + clientNumber;
        RequestType type = req.getType();
        if (type == null) {
            return Response.error("Type de requête manquant.");
        }

        try {
            switch (type) {
                case PING -> {
                    return Response.ok("PONG");
                }

                case LOGIN -> {
                    String email = req.getParam("email");
                    String password = req.getParam("motDePasse");
                    Utilisateur user = DatabaseConnection.authenticate(email, password);
                    if (user != null) {
                        this.currentUser = user;
                        FileManager.log(user.getEmail(), "LOGIN", "SUCCES (" + user.getRole() + ")");
                        return Response.ok("Authentification réussie.", user);
                    } else {
                        FileManager.log(email, "LOGIN", "ECHEC - Identifiants invalides");
                        return Response.error("Email ou mot de passe incorrect.");
                    }
                }

                case LOGOUT -> {
                    FileManager.log(actor, "LOGOUT", "SUCCES");
                    this.currentUser = null;
                    return Response.ok("Déconnexion effectuée.");
                }

                case GET_SALLES -> {
                    List<Salle> salles = DatabaseConnection.getAllSalles();
                    return Response.ok("Liste des salles récupérée.", salles);
                }

                case ADD_SALLE -> {
                    if (!isAdmin()) {
                        FileManager.log(actor, "ADD_SALLE", "REFUSE - Droits ADMIN requis");
                        return Response.error("Accès refusé : droits administrateur requis.");
                    }
                    Salle salle = (Salle) req.getPayload();
                    Salle created = DatabaseConnection.addSalle(salle);
                    FileManager.log(actor, "ADD_SALLE (" + created.getNom() + ")", "SUCCES (ID=" + created.getId() + ")");
                    return Response.ok("Salle ajoutée avec succès.", created);
                }

                case UPDATE_SALLE -> {
                    if (!isAdmin()) {
                        FileManager.log(actor, "UPDATE_SALLE", "REFUSE - Droits ADMIN requis");
                        return Response.error("Accès refusé : droits administrateur requis.");
                    }
                    Salle salle = (Salle) req.getPayload();
                    boolean ok = DatabaseConnection.updateSalle(salle);
                    FileManager.log(actor, "UPDATE_SALLE (ID=" + salle.getId() + ")", ok ? "SUCCES" : "ECHEC");
                    return ok ? Response.ok("Salle modifiée avec succès.", salle)
                              : Response.error("Salle introuvable.");
                }

                case DELETE_SALLE -> {
                    if (!isAdmin()) {
                        FileManager.log(actor, "DELETE_SALLE", "REFUSE - Droits ADMIN requis");
                        return Response.error("Accès refusé : droits administrateur requis.");
                    }
                    int idSalle = Integer.parseInt(req.getParam("id"));
                    boolean ok = DatabaseConnection.deleteSalle(idSalle);
                    FileManager.log(actor, "DELETE_SALLE (ID=" + idSalle + ")", ok ? "SUCCES" : "ECHEC");
                    return ok ? Response.ok("Salle supprimée avec succès.")
                              : Response.error("Salle introuvable.");
                }

                case GET_RESERVATIONS -> {
                    List<Reservation> list = DatabaseConnection.getAllReservations();
                    return Response.ok("Liste des réservations récupérée.", list);
                }

                case SEARCH_RESERVATIONS -> {
                    String keyword = req.getParam("keyword");
                    String date = req.getParam("date");
                    String statut = req.getParam("statut");
                    List<Reservation> list = DatabaseConnection.searchReservations(keyword, date, statut);
                    return Response.ok("Recherche terminée (" + list.size() + " résultat(s)).", list);
                }

                case ADD_RESERVATION -> {
                    if (currentUser == null) {
                        return Response.error("Veuillez vous authentifier d'abord.");
                    }
                    Reservation r = (Reservation) req.getPayload();
                    if (r.getIdUtilisateur() <= 0) {
                        r.setIdUtilisateur(currentUser.getId());
                    }
                    synchronized (BOOKING_SYNC_LOCK) {
                        try {
                            Reservation created = DatabaseConnection.createReservation(r);
                            FileManager.log(actor,
                                    String.format("ADD_RESERVATION (Salle=%d, %s %s-%s)",
                                            created.getIdSalle(), created.getDate(),
                                            created.getHeureDebut(), created.getHeureFin()),
                                    "SUCCES (ID=" + created.getId() + ")");
                            return Response.ok("Réservation enregistrée avec succès.", created);
                        } catch (DatabaseConnection.ConflictException ce) {
                            FileManager.log(actor,
                                    String.format("ADD_RESERVATION (Salle=%d, %s %s-%s)",
                                            r.getIdSalle(), r.getDate(), r.getHeureDebut(), r.getHeureFin()),
                                    "CONFLIT - " + ce.getMessage());
                            return Response.error(ce.getMessage());
                        }
                    }
                }

                case UPDATE_RESERVATION -> {
                    if (currentUser == null) {
                        return Response.error("Veuillez vous authentifier d'abord.");
                    }
                    Reservation r = (Reservation) req.getPayload();
                    synchronized (BOOKING_SYNC_LOCK) {
                        try {
                            Reservation updated = DatabaseConnection.updateReservation(r);
                            FileManager.log(actor,
                                    "UPDATE_RESERVATION (ID=" + r.getId() + ")",
                                    "SUCCES");
                            return Response.ok("Réservation modifiée avec succès.", updated);
                        } catch (DatabaseConnection.ConflictException ce) {
                            FileManager.log(actor,
                                    "UPDATE_RESERVATION (ID=" + r.getId() + ")",
                                    "CONFLIT - " + ce.getMessage());
                            return Response.error(ce.getMessage());
                        }
                    }
                }

                case CANCEL_RESERVATION -> {
                    if (currentUser == null) {
                        return Response.error("Veuillez vous authentifier d'abord.");
                    }
                    int idRes = Integer.parseInt(req.getParam("id"));
                    boolean ok = DatabaseConnection.cancelReservation(idRes);
                    FileManager.log(actor, "CANCEL_RESERVATION (ID=" + idRes + ")", ok ? "SUCCES" : "ECHEC");
                    return ok ? Response.ok("Réservation annulée.")
                              : Response.error("Réservation introuvable.");
                }

                case DELETE_RESERVATION -> {
                    if (currentUser == null) {
                        return Response.error("Veuillez vous authentifier d'abord.");
                    }
                    int idRes = Integer.parseInt(req.getParam("id"));
                    boolean ok = DatabaseConnection.deleteReservation(idRes);
                    FileManager.log(actor, "DELETE_RESERVATION (ID=" + idRes + ")", ok ? "SUCCES" : "ECHEC");
                    return ok ? Response.ok("Réservation supprimée.")
                              : Response.error("Réservation introuvable.");
                }

                case GET_STATS -> {
                    Map<String, Object> stats = DatabaseConnection.getDashboardStats();
                    return Response.ok("Statistiques récupérées.", stats);
                }

                default -> {
                    return Response.error("Opération non supportée : " + type);
                }
            }
        } catch (SQLException e) {
            FileManager.log(actor, type.name(), "ERREUR SQL - " + e.getMessage());
            return Response.error("Erreur base de données : " + e.getMessage());
        } catch (Exception e) {
            FileManager.log(actor, type.name(), "ERREUR - " + e.getMessage());
            return Response.error("Erreur serveur : " + e.getMessage());
        }
    }

    private boolean isAdmin() {
        return currentUser != null && currentUser.isAdmin();
    }

    public void closeQuietly() {
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }
}
