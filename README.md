# mediasystem-cli

Testsystem für [MediaSystem](https://github.com/enessosa/MediaSystem) auf dem Heimserver, unabhängig vom Prod-System.

```bash
./install.sh            # einmalig: Befehle nach ~/.local/bin verlinken
mediasys-test-refresh   # neuesten Stand von main bauen und starten
```

| Befehl | Wirkung |
|---|---|
| `mediasys-test-refresh [branch\|tag\|commit]` | Code holen, bauen, starten, Health-Check (Standard: `main`) |
| `mediasys-test-status` | Container, deployter Commit, Port |
| `mediasys-test-logs [service]` | Logs verfolgen |
| `mediasys-test-stop` | Stoppen, Test-DB bleibt erhalten |
| `mediasys-test-reset-db` | Test-DB löschen (mit Rückfrage) |

## Aufbau

- **Code:** eigener Checkout in `~/.local/share/mediasystem-cli/src`. Gebaut wird mit der `docker-compose.yml` aus MediaSystem, darüber liegt `compose.test.yaml`.
- **`.env`:** wird direkt aus `/srv/mediasystem/.env` gelesen, nicht kopiert (echte API-Keys).
- **Datenbank:** eigener Postgres-Container mit eigenem Volume und eigenen Zugangsdaten, in einem eigenen Docker-Netz.
- **Port:** Prod-Port (`APP_PORT`, Standard 8580) + 1, also 8581.

Nach dem Wechsel von einem Branch mit neuen Flyway-Migrationen zurück auf `main` kann das Backend den Start verweigern. Dann `mediasys-test-reset-db` und erneut `mediasys-test-refresh`.

Pfade lassen sich über `MEDIASYS_PROD_ENV`, `MEDIASYS_REPO_URL` und `MEDIASYS_TEST_HOME` ändern.
