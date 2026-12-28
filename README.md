# mediasystem-cli

Testsystem für [MediaSystem](https://github.com/enessosa/MediaSystem) auf dem Heimserver, unabhängig vom Prod-System.

```bash
./install.sh            # installieren bzw. nach Änderungen am CLI aktualisieren
mediasys-test refresh   # neuesten Stand von main bauen und starten
```

| Befehl | Wirkung |
|---|---|
| `mediasys-test refresh` | aktuellen `main`-Stand von GitHub holen, bauen, starten, Health-Check |
| `mediasys-test status` | Container, deployter Commit, Port |
| `mediasys-test logs [service]` | Logs verfolgen |
| `mediasys-test stop` | Stoppen, Test-DB bleibt erhalten |
| `mediasys-test reset-db` | Test-DB löschen (mit Rückfrage) |

## Aufbau

- **CLI:** `install.sh` kopiert es nach `~/.local/share/mediasystem-cli/app`, dieser Projektordner wird danach nicht mehr gebraucht.
- **Code:** `refresh` holt immer `main` von GitHub in den eigenen Checkout `~/.local/share/mediasystem-cli/src`, lokale MediaSystem-Ordner werden nie benutzt. Gebaut wird mit der `docker-compose.yml` aus MediaSystem, darüber liegt `compose.test.yaml`.
- **`.env`:** wird direkt aus `/srv/mediasystem/.env` gelesen, nicht kopiert (echte API-Keys).
- **Datenbank:** eigener Postgres-Container mit eigenem Volume und eigenen Zugangsdaten, in einem eigenen Docker-Netz.
- **Port:** Prod-Port (`APP_PORT`, Standard 8580) + 1, also 8581.

Passt die Test-DB nicht mehr zu den Flyway-Migrationen, verweigert das Backend den Start. Dann `mediasys-test reset-db` und erneut `mediasys-test refresh`.

Pfade lassen sich über `MEDIASYS_PROD_ENV`, `MEDIASYS_REPO_URL` und `MEDIASYS_TEST_HOME` ändern.
