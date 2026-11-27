# Application de Gestion des Réservations de Salles (Java Avancé)

Application Client-Serveur Java intégrant **Swing (`SwingWorker`)**, **Threads & Synchronisation**, **Sockets TCP & Sérialisation**, **JDBC (SQLite `ReservationDB`)** et **Gestion des fichiers (logs, CSV, binaire)**.

## Livrables inclus
- **Code source complet** : dossier `src/`
- **Exécutable autonome (.jar)** : `ReservationApp.jar` (inclut `sqlite-jdbc` et `slf4j`)
- **Base de données & Export SQL** :
  - `ReservationDB.db` (base SQLite initialisée avec schéma, clés primaires/étrangères, triggers anti-chevauchement et données de démonstration)
  - `database/ReservationDB.sql` (export SQL complet : tables, contraintes, triggers et `INSERT`)
- **Journal d'exécution** : `logs.txt`

## Comptes de démonstration
| Rôle | Email | Mot de passe |
|---|---|---|
| `ADMIN` | `admin@ecole.ma` | `admin123` |
| `USER` | `mouad@ecole.ma` | `pass123` |
| `USER` | `sara@ecole.ma` | `pass123` |
| `USER` | `youssef@ecole.ma` | `pass123` |

## Exécution

### 1. Lancer l'interface graphique (Client Swing + serveur local auto-démarré)
```bash
java -jar ReservationApp.jar
```

### 2. Lancer uniquement le serveur TCP (port 5000)
```bash
java -jar ReservationApp.jar --server
```

### 3. Lancer uniquement un client Swing
```bash
java -jar ReservationApp.jar --client
```

### 4. Exécuter la suite de tests automatisés (Section 6)
```bash
java -jar ReservationApp.jar --test
```

### 5. Recompiler et régénérer `ReservationApp.jar`
```powershell
.\build.ps1
```
