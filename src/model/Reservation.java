package model;

import java.io.Serializable;

/**
 * Représente une réservation de salle.
 */
public class Reservation implements Serializable {
    private static final long serialVersionUID = 1L;

    private int id;
    private int idUtilisateur;
    private int idSalle;
    private String date;       // Format YYYY-MM-DD
    private String heureDebut; // Format HH:mm
    private String heureFin;   // Format HH:mm
    private String motif;
    private String statut;     // CONFIRMEE, EN_ATTENTE, ANNULEE

    // Champs d'affichage enrichis (optionnels, issus des jointures SQL)
    private String nomUtilisateur;
    private String nomSalle;

    public Reservation() {
    }

    public Reservation(int id, int idUtilisateur, int idSalle, String date,
                       String heureDebut, String heureFin, String motif, String statut) {
        this.id = id;
        this.idUtilisateur = idUtilisateur;
        this.idSalle = idSalle;
        this.date = date;
        this.heureDebut = heureDebut;
        this.heureFin = heureFin;
        this.motif = motif;
        this.statut = statut;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getIdUtilisateur() {
        return idUtilisateur;
    }

    public void setIdUtilisateur(int idUtilisateur) {
        this.idUtilisateur = idUtilisateur;
    }

    public int getIdSalle() {
        return idSalle;
    }

    public void setIdSalle(int idSalle) {
        this.idSalle = idSalle;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getHeureDebut() {
        return heureDebut;
    }

    public void setHeureDebut(String heureDebut) {
        this.heureDebut = heureDebut;
    }

    public String getHeureFin() {
        return heureFin;
    }

    public void setHeureFin(String heureFin) {
        this.heureFin = heureFin;
    }

    public String getMotif() {
        return motif;
    }

    public void setMotif(String motif) {
        this.motif = motif;
    }

    public String getStatut() {
        return statut;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }

    public String getNomUtilisateur() {
        return nomUtilisateur;
    }

    public void setNomUtilisateur(String nomUtilisateur) {
        this.nomUtilisateur = nomUtilisateur;
    }

    public String getNomSalle() {
        return nomSalle;
    }

    public void setNomSalle(String nomSalle) {
        this.nomSalle = nomSalle;
    }

    @Override
    public String toString() {
        return "Reservation #" + id + " [Salle=" + idSalle + ", Date=" + date
                + ", " + heureDebut + "-" + heureFin + ", Statut=" + statut + "]";
    }
}
