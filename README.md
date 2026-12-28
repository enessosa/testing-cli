# testing-cli

Testsysteme für die eigenen GitHub-Repos auf dem Heimserver, getrennt vom jeweiligen Prod-System.
Geschrieben in Java (picocli), Aufbau nach dem Vorbild von [mc-image-helper](https://github.com/itzg/mc-image-helper).

```bash
./install.sh                          # bauen, testen, installieren (braucht nur Docker, kein Java)
testing refresh mediasystem           # main von GitHub bauen und starten
testing refresh mediasystem -b xyz    # bestimmter Branch
```

| Befehl | Wirkung |
|---|---|
| `testing refresh REPO [-b, --branch=BRANCH]` | Code von GitHub holen, bauen, starten, Health-Check |
| `testing refresh REPO -f, --force-creation` | Default-Config anlegen, startet noch nichts |
| `testing status` | alle Testsysteme mit Branch, Commit und Port |
| `testing logs REPO [SERVICE]` | Logs verfolgen |
| `testing stop REPO` | stoppen, Test-Daten bleiben erhalten |
| `testing reset-db REPO` | alle Test-Daten löschen (mit Rückfrage) |
| `testing update [-b, --branch=BRANCH]` | dieses CLI von GitHub aktualisieren (Standard: `main`) |

Jeder Befehl kennt `-h, --help`. `testing -V` zeigt den installierten Commit.

`install.sh` ist nur für die erste Installation und lokale Änderungen nötig, danach reicht `testing update`.
Schlagen Build oder Tests fehl, bleibt die alte Version installiert.

## Neues Repo

Ohne Config gibt es nur eine Warnung. `testing refresh REPO --force-creation` leitet eine Config aus Compose-Datei
oder Dockerfile ab und legt sie unter `~/.config/testing/REPO.yaml` ab. Sie übernimmt **nichts** aus der Prod-`.env`,
listet aber die Namen der vorhandenen Variablen auf. Nach dem Prüfen startet ein normales `refresh` das System.

Mitgelieferte Configs liegen in `repos/`. Eine gleichnamige Datei in `~/.config/testing` hat Vorrang.

| Feld | Bedeutung |
|---|---|
| `repo`, `branch` | GitHub-Repo und Standard-Branch |
| `compose` oder `services` | Compose-Datei im Repo oder Services direkt in der Config |
| `web.service`, `web.port` | Service und Container-Port, der erreichbar sein soll |
| `prod_port`, `prod_port_var` | Prod-Port, optional aus einer Variable der Prod-`.env`. Das Testsystem läuft auf dem nächsten Port |
| `prod_env`, `env_allow` | Prod-`.env` und die Variablen, die daraus übernommen werden |
| `env_override` | eigene Werte fürs Testsystem |
| `env_services` | Services, die diese Variablen bekommen |
| `health.path`, `health.status` | Health-Check, ohne `status` zählt alles unter HTTP 500 |

## Trennung von Prod

- Eigenes Compose-Projekt `REPO-test` mit eigenen Containern, Volumes, Netzen und Images.
- Nur der Web-Port wird veröffentlicht.
- Aus der Prod-`.env` kommt nur, was in `env_allow` steht. Die Werte werden nicht auf die Platte kopiert.
- Abgelehnt werden: Host-Netzwerk, `privileged`, Geräte, externe Volumes und Netze, Ordner außerhalb des Checkouts.
- Der Code kommt immer frisch von GitHub nach `~/.local/share/testing/src`, lokale Projektordner werden nie benutzt.
