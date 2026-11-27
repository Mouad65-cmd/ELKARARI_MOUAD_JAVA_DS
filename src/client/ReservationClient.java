package client;

import model.Reservation;
import model.Salle;
import model.Utilisateur;
import network.Request;
import network.RequestType;
import network.Response;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Client TCP communiquant avec ReservationServer via ObjectInputStream/ObjectOutputStream.
 */
public class ReservationClient {
    private final String host;
    private final int port;
    private Socket socket;
    private ObjectOutputStream oos;
    private ObjectInputStream ois;
    private Utilisateur currentUser;

    public ReservationClient() {
        this("localhost", 5000);
    }

    public ReservationClient(String host, int port) {
        this.host = (host == null || host.isBlank()) ? "localhost" : host.trim();
        this.port = port;
    }

    public synchronized void connect() throws IOException {
        closeQuietly();
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 4000);
        oos = new ObjectOutputStream(socket.getOutputStream());
        oos.flush();
        ois = new ObjectInputStream(socket.getInputStream());
    }

    public synchronized boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public Utilisateur getCurrentUser() {
        return currentUser;
    }

    public void setCurrentUser(Utilisateur currentUser) {
        this.currentUser = currentUser;
    }

    /**
     * Envoie une requête sérialisée au serveur et attend sa réponse.
     */
    public synchronized Response sendRequest(Request request) throws IOException, ClassNotFoundException {
        if (!isConnected()) {
            throw new IOException("Connexion perdue : le client n'est pas connecté au serveur (" + host + ":" + port + ").");
        }
        try {
            oos.writeObject(request);
            oos.flush();
            oos.reset();
            Object resp = ois.readObject();
            if (resp instanceof Response r) {
                return r;
            }
            throw new IOException("Réponse inattendue reçue du serveur.");
        } catch (IOException e) {
            closeQuietly();
            throw new IOException("Perte de connexion avec le serveur : " + e.getMessage(), e);
        }
    }

    // ==================== MÉTHODES MÉTIER ====================

    public Response login(String email, String motDePasse) throws IOException, ClassNotFoundException {
        Request req = new Request(RequestType.LOGIN)
                .withParam("email", email)
                .withParam("motDePasse", motDePasse);
        Response resp = sendRequest(req);
        if (resp.isSuccess() && resp.getData() instanceof Utilisateur u) {
            this.currentUser = u;
        }
        return resp;
    }

    public Response logout() throws IOException, ClassNotFoundException {
        try {
            return sendRequest(new Request(RequestType.LOGOUT));
        } finally {
            this.currentUser = null;
            closeQuietly();
        }
    }

    public Response getSalles() throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.GET_SALLES));
    }

    public Response addSalle(Salle salle) throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.ADD_SALLE, salle));
    }

    public Response updateSalle(Salle salle) throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.UPDATE_SALLE, salle));
    }

    public Response deleteSalle(int idSalle) throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.DELETE_SALLE).withParam("id", String.valueOf(idSalle)));
    }

    public Response getReservations() throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.GET_RESERVATIONS));
    }

    public Response searchReservations(String keyword, String date, String statut)
            throws IOException, ClassNotFoundException {
        Request req = new Request(RequestType.SEARCH_RESERVATIONS)
                .withParam("keyword", keyword == null ? "" : keyword)
                .withParam("date", date == null ? "" : date)
                .withParam("statut", statut == null ? "" : statut);
        return sendRequest(req);
    }

    public Response addReservation(Reservation reservation) throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.ADD_RESERVATION, reservation));
    }

    public Response updateReservation(Reservation reservation) throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.UPDATE_RESERVATION, reservation));
    }

    public Response cancelReservation(int idReservation) throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.CANCEL_RESERVATION).withParam("id", String.valueOf(idReservation)));
    }

    public Response deleteReservation(int idReservation) throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.DELETE_RESERVATION).withParam("id", String.valueOf(idReservation)));
    }

    public Response getStats() throws IOException, ClassNotFoundException {
        return sendRequest(new Request(RequestType.GET_STATS));
    }

    public synchronized void closeQuietly() {
        try {
            if (ois != null) {
                ois.close();
            }
        } catch (IOException ignored) {
        }
        try {
            if (oos != null) {
                oos.close();
            }
        } catch (IOException ignored) {
        }
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        ois = null;
        oos = null;
        socket = null;
    }
}
