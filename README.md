# guardian-server

Guardian makes sure that requests reach your backend services in the right order, for example that nobody confirms a booking before paying for it. guardian-server is where your team keeps these rules: it stores them, decides who may change them, and gives them to the services that enforce them.

[![CI](https://github.com/Prottay-Ray/guardian-server/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Prottay-Ray/guardian-server/actions/workflows/ci.yml)
[![License: Apache 2.0](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
![Java 17](https://img.shields.io/badge/Java-17-blue)

> **New to Guardian? Start with [guardian](https://github.com/Prottay-Ray/guardian).** It starts the server, the console and an example with one command. This repository is for people who run the server themselves or work on it.

```mermaid
flowchart LR
    Team["Your team"] -->|browser| Console["guardian-console"]
    Console --> Server["<b>guardian-server</b>"]
    Agents["Coding agents"] --> Server
    Server --> PostgreSQL[("PostgreSQL")]
    Server --> Redis[("Redis")]
    Users["Your users"] -->|requests| Service
    subgraph Service["Your service"]
        SDK["guardian-java-sdk"]
    end
    SDK -->|"asks for flows in the background"| Server
```

The rules for one process, such as a checkout, are a **flow**. The requests of your users never go through guardian-server. The SDK in your service checks them there, with the flows that it has loaded.

## What it does

- **Finds mistakes before they matter.** It checks a flow before it is published, and people can try it out with requests of their own.
- **Lets you start carefully.** A flow can first only report what it would block, and differ between staging and production. You can go back to an earlier version.
- **Decides who may do what.** People get access to single projects or flows, and only managers and administrators change what runs in production. Single sign-on is optional.
- **Shows whether a flow really protects something.** It knows which instances of your services are connected, which version they use, and what does not work there.
- **Remembers every change.** An audit log says who did what, when, and from where.
- **Is not in the way when it fails.** Running services go on with the flows they have when the server is down.
- **Works with coding agents.** They can explain and prepare flows, with fewer rights than their person, and never change production.

## Run locally

This starts the server alone, from its sources. You need Java 17 and Docker, and the ports 8080, 5432, 6379, 1025 and 8025 have to be free.

```bash
git clone https://github.com/Prottay-Ray/guardian-server.git
cd guardian-server
```

Start PostgreSQL, Redis and [Mailpit](https://mailpit.axllent.org), a mailbox for testing:

```bash
docker compose up -d
```

Create a master key, and a password for the first administrator. The key encrypts SDK secrets, so keep it: losing it means reissuing every credential.

```bash
export GUARDIAN_MASTER_KEY="$(openssl rand -base64 32)"
export GUARDIAN_BOOTSTRAP_ADMIN_PASSWORD="$(openssl rand -hex 12)"
echo "Master key: $GUARDIAN_MASTER_KEY"
echo "Password:   $GUARDIAN_BOOTSTRAP_ADMIN_PASSWORD"
```

Start the server with that key and a first administrator:

```bash
GUARDIAN_COOKIE_SECURE=false \
GUARDIAN_BOOTSTRAP_ADMIN_EMAIL=admin@example.com \
./gradlew bootRun
```

It keeps running in this terminal. In another one, this answers `{"status":"UP"}` when it is ready:

```bash
curl http://localhost:8080/actuator/health/readiness
```

The server has no pages of its own. To sign in as `admin@example.com` and build a flow, start [guardian-console](https://github.com/Prottay-Ray/guardian-console) next to it.

The bootstrap administrator is only created while no users exist. At the next start, set `GUARDIAN_MASTER_KEY` to the same key again.

To try the emails, also set these variables before you start the server. Mailpit delivers nothing and shows every email at <http://localhost:8025>.

```bash
export GUARDIAN_SMTP_ENABLED=true
export GUARDIAN_SMTP_HOST=localhost
export GUARDIAN_SMTP_PORT=1025
export GUARDIAN_SMTP_ENCRYPTION=NONE
export GUARDIAN_SMTP_FROM_ADDRESS=guardian@example.com
```

## Documentation

| I want to … | Read |
|---|---|
| Understand projects, environments, publishing and access | [Concepts](docs/concepts.md) |
| Run the server in a container, size it and update it | [Deployment](docs/deployment.md) |
| Look up a variable, or set up PostgreSQL, Redis, a proxy, single sign-on, the audit log, email or the master key | [Configuration](docs/configuration.md) |
| Collect metrics, and see which instances are connected | [Monitoring](docs/monitoring.md) |
| Let Claude Code or another agent work with flows | [Coding agents](docs/coding-agents.md) |
| Call the API, or write an SDK | [API](docs/api.md) |
| Know which tables there are | [Data model](docs/data-model.md) |
| Run all of Guardian in production | [Guardian in production](https://github.com/Prottay-Ray/guardian/blob/main/docs/production.md) |

## Versions

**Not released yet.** The first release will be 1.0.0. Until then there is no published image, so [build it yourself](docs/deployment.md#run-in-a-container).

The server is built with Java 17 and Spring Boot 4.2. It needs PostgreSQL 14 or later and Redis 7.

Server, console and SDK are released together under one version number, which follows [Semantic Versioning](https://semver.org). Use the same version of server and console. An SDK works with every server of the same major version that is at least as new. [CHANGELOG.md](CHANGELOG.md) lists what changed.

## Part of Guardian

| Repository | What it does |
|---|---|
| [guardian](https://github.com/Prottay-Ray/guardian) | Start here: documentation, deployment and examples |
| [guardian-server](https://github.com/Prottay-Ray/guardian-server) | Stores flows, people and credentials, and delivers flows to your services |
| [guardian-console](https://github.com/Prottay-Ray/guardian-console) | The web console where people build and publish flows |
| [guardian-java-sdk](https://github.com/Prottay-Ray/guardian-java-sdk) | Runs in your Spring Boot services and enforces the flows |

## Contributing and security

- [CONTRIBUTING.md](CONTRIBUTING.md) explains the structure, the checks and the conventions.
- [SECURITY.md](SECURITY.md) says how to report a vulnerability.
- Guardian is under the [Apache License 2.0](LICENSE).
