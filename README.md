# testing-cli

`testing` deploys test systems for your own GitHub repositories with Docker Compose. Each one runs next to its
production system on the same machine, with its own containers, data and port.

Written in Java with [picocli](https://picocli.info), structured after
[mc-image-helper](https://github.com/itzg/mc-image-helper).

## Getting started

Requirements: Linux, Docker with Compose, `git`, `rsync` and the [GitHub CLI](https://cli.github.com) (`gh`, logged in).
Java is not needed: the build runs in a container and ships its own small runtime.

```bash
./install.sh                          # build, test and install to ~/.local
testing refresh mediasystem           # build and start the default branch from GitHub
testing refresh mediasystem -b xyz    # deploy a specific branch
```

Make sure `~/.local/bin` is on your `PATH`.

## Commands

| Command | Effect |
|---|---|
| `testing refresh REPO [-b, --branch=BRANCH]` | fetch from GitHub, build, start and run a health check |
| `testing refresh REPO -f, --force-creation` | create a default config if there is none, without starting anything |
| `testing status` | list all test systems with branch, commit and port |
| `testing logs REPO [SERVICE]` | follow the logs |
| `testing stop REPO` | stop the test system and keep its data |
| `testing reset-db REPO` | stop the test system and delete all its data (asks first) |
| `testing optidash [on\|off]` | turn the connection to the optiDash dashboard on or off, or show its state |
| `testing update [-b, --branch=BRANCH]` | update this CLI from GitHub (default: `main`) |

Every command supports `-h, --help`. `testing -V` shows the installed commit.

After the first installation, `testing update` is enough. If the build or the tests fail, the installed version stays
in place.

## Adding a repository

A repository without a config only triggers a warning. `testing refresh REPO --force-creation` derives a config from the
Compose file or the Dockerfile and writes it to `~/.config/testing/REPO.yaml`. Review it, then run a normal `refresh`.

If a production system exists in `/srv/REPO`, its port is detected and the variable names in its `.env` are listed in
the config as a comment. **No** variable is passed on until you add it to `env_allow`.

```yaml
repo: owner/app
branch: main
compose: docker-compose.yml
web:
  service: frontend
  port: 80
prod_port: 8080            # the test system runs on 8081
prod_env: /srv/app/.env
env_services: [backend]
env_allow: [SEARCH_API_KEY]
env_override:
  SESSION_COOKIE_NAME: SESSION_TEST
health:
  path: /api/health
  status: [200]
```

| Field | Meaning |
|---|---|
| `repo`, `branch` | GitHub repository and default branch |
| `compose` or `services` | Compose file in the repository, or services defined right in the config |
| `web.service`, `web.port` | service and container port to publish |
| `prod_port`, `prod_port_var` | production port, optionally read from a variable in the production `.env`; the test system uses the next port |
| `prod_env`, `env_allow` | production `.env` and the variables to take from it |
| `env_override` | values that only apply to the test system |
| `env_services` | services that receive these variables |
| `health.path`, `health.status` | health check; without `status`, anything below HTTP 500 passes |

Configs in `repos/` are shipped with the CLI. A file with the same name in `~/.config/testing` takes precedence.

Cookies are shared between ports on the same host. If the app uses a session cookie, give the test system its own cookie
name through `env_override`. Otherwise, test and production log each other out.

## optiDash connection

optiDash, a dashboard for the home server, can show the test systems in their own view. The connection is off by
default:

```bash
testing optidash on     # includes test systems that are already running
testing optidash off    # hides the view in optiDash
```

While it is on, `refresh`, `stop` and `reset-db` keep `~/.local/share/testing/optidash/systems.json` up to date with
the name, branch, commit and port of every deployed test system. optiDash only reads this file and needs no access to
Docker. New repositories show up after their first `refresh`.

## Isolation from production

- Every test system is its own Compose project, `REPO-test`, with separate containers, volumes, networks and images.
- Only the web port is published.
- Only variables listed in `env_allow` are taken from the production `.env`. Their values are not written to a file.
- Setups that cannot be separated safely are refused: host networking, `privileged`, devices, external volumes or
  networks, and bind mounts outside the checkout.
- Code always comes fresh from GitHub into `~/.local/share/testing/src`. Local project folders are never used.

Allowed variables are real credentials. Leave out anything with side effects, such as production databases or mail
servers.
