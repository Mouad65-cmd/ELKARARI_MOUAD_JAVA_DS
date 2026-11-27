package server;

import db.DatabaseConnection;
import util.FileManager;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.sql.SQLException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Serveur TCP multi-thread écoutant sur le port 5000 (par défaut).
 * Chaque client connecté est pris en charge par un thread indépendant (ClientHandler).
 */
public class ReservationServer {
    public static final int DEFAULT_PORT = 5000;

    private final int port;
    private ServerSocket serverSocket;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger clientCounter = new AtomicInteger(0);
    private final Set<ClientHandler> activeHandlers = Collections.synchronizedSet(new HashSet<>());
    private Consumer<String> loggerCallback;

    public ReservationServer() {
        this(DEFAULT_PORT);
    }

    public ReservationServer(int port) {
        this.port = port;
    }

    public void setLoggerCallback(Consumer<String> loggerCallback) {
        this.loggerCallback = loggerCallback;
    }

    public boolean isRunning() {
        return running.get();
    }

    public int getPort() {
        return port;
    }

    public int getActiveClientCount() {
        return activeHandlers.size();
    }

    public void logServer(String message) {
        String formatted = "[SERVEUR:" + port + "] " + message;
        System.out.println(formatted);
        if (loggerCallback != null) {
            loggerCallback.accept(formatted);
        }
    }

    void onClientDisconnected(ClientHandler handler) {
        activeHandlers.remove(handler);
        logServer("Clients actifs restants : " + activeHandlers.size());
    }

    /**
     * Démarre le serveur et accepte les connexions entrantes en boucle (bloquant).
     */
    public void start() throws IOException, SQLException {
        DatabaseConnection.initializeDatabase();
        serverSocket = new ServerSocket(port);
        running.set(true);
        logServer("Démarré sur le port " + port + ". En attente de connexions...");
        FileManager.log("SERVEUR", "START_SERVER", "SUCCES (port " + port + ")");

        while (running.get()) {
            try {
                Socket clientSocket = serverSocket.accept();
                int num = clientCounter.incrementAndGet();
                ClientHandler handler = new ClientHandler(clientSocket, this, num);
                activeHandlers.add(handler);
                Thread thread = new Thread(handler, "ClientHandler-" + num);
                thread.setDaemon(true);
                thread.start();
                logServer("Thread " + thread.getName() + " lancé. Clients actifs : " + activeHandlers.size());
            } catch (SocketException se) {
                if (!running.get()) {
                    break;
                }
                logServer("Erreur accept() : " + se.getMessage());
            }
        }
    }

    /**
     * Démarre le serveur en arrière-plan dans un thread dédié et attend que le ServerSocket soit prêt.
     */
    public void startInBackground() throws IOException, SQLException {
        DatabaseConnection.initializeDatabase();
        serverSocket = new ServerSocket(port);
        running.set(true);
        logServer("Démarré (mode arrière-plan) sur le port " + port);
        FileManager.log("SERVEUR", "START_SERVER", "SUCCES (port " + port + ")");

        Thread acceptThread = new Thread(() -> {
            while (running.get()) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    int num = clientCounter.incrementAndGet();
                    ClientHandler handler = new ClientHandler(clientSocket, this, num);
                    activeHandlers.add(handler);
                    Thread thread = new Thread(handler, "ClientHandler-" + num);
                    thread.setDaemon(true);
                    thread.start();
                } catch (SocketException se) {
                    if (!running.get()) {
                        break;
                    }
                } catch (IOException e) {
                    if (running.get()) {
                        logServer("Erreur réseau : " + e.getMessage());
                    }
                }
            }
        }, "ReservationServer-Accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    /**
     * Arrête proprement le serveur et ferme toutes les connexions clientes.
     */
    public void stop() {
        running.set(false);
        synchronized (activeHandlers) {
            for (ClientHandler handler : activeHandlers) {
                handler.closeQuietly();
            }
            activeHandlers.clear();
        }
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
        logServer("Serveur arrêté.");
        FileManager.log("SERVEUR", "STOP_SERVER", "ARRETE");
    }

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        ReservationServer server = new ReservationServer(port);
        try {
            server.start();
        } catch (Exception e) {
            System.err.println("Impossible de démarrer le serveur : " + e.getMessage());
            e.printStackTrace();
        }
    }
}
