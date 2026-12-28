<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/banner-dark.svg">
    <img src="docs/images/banner-light.svg" alt="Guardian server. One place for all your flows. Decides who may change them, and delivers them to your services. A new version waits, and starts when the booking, payment and ticket services all have it.">
  </picture>
</h1>

<p align="center">
  <a href="https://github.com/Prottay-Ray/guardian-server/actions/workflows/ci.yml"><img src="https://github.com/Prottay-Ray/guardian-server/actions/workflows/ci.yml/badge.svg?branch=main" alt="State of CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache_2.0-2457d6" alt="License: Apache 2.0"></a>
  <img src="https://img.shields.io/badge/PostgreSQL-14%2B-0b7a66" alt="Needs PostgreSQL 14 or later">
  <img src="https://img.shields.io/badge/Redis-7-0b7a66" alt="Needs Redis 7">
</p>

<p align="center">
  <a href="#run-it">Run it</a> ·
  <a href="docs/concepts.md">Concepts</a> ·
  <a href="docs/deployment.md">Deployment</a> ·
  <a href="docs/configuration.md">Configuration</a> ·
  <a href="docs/api.md">API</a> ·
  <a href="docs/coding-agents.md">Coding agents</a>
</p>

**guardian-server is where your team keeps the rules of Guardian: it stores them, decides who may change them, and gives them to the services that enforce them.**

Guardian checks each request to your backend services against what really happened before it, for example that a booking was made, and that the amount paid is its price.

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

<table>
  <tr>
    <td width="33%" valign="top"><b>Finds mistakes early</b><br>It checks a flow before you publish it, and you can try it out with requests of your own.</td>
    <td width="33%" valign="top"><b>Safe to introduce</b><br>A flow can first only report what it would block. Each environment has its own setting, and you can go back to an earlier version.</td>
    <td width="33%" valign="top"><b>Access for teams</b><br>People get access to single projects or flows, with single sign-on if you like. An audit log says who did what, when, and from where.</td>
  </tr>
  <tr>
    <td valign="top"><b>Shows what really works</b><br>It knows which instances of your services are connected, which version they use, and what does not work there.</td>
    <td valign="top"><b>Not in the way when it fails</b><br>Your running services go on with the flows they have when the server is down.</td>
    <td valign="top"><b>Works with coding agents</b><br>They explain and prepare flows, with fewer rights than their person, and never change what runs in production.</td>
  </tr>
</table>

## Run it

### With your AI agent

This prepares Guardian for your team in production. Give it to Claude Code, Codex, Cursor or another agent that can run commands on your computer:

```text
Prepare Guardian for my team in production, but install nothing:
https://github.com/Prottay-Ray/guardian

1. Clone the repository into a temporary folder and read docs/production.md completely. Then
   read what it links to for my case: the Helm chart in deploy/helm/guardian, or the documents
   about deployment and configuration of guardian-server and guardian-console.
2. Ask me in one message what you have to know: Kubernetes or containers, the registry for the
   images, the public address, PostgreSQL and Redis with their versions and who issued their
   certificates, the proxies in front, how people sign in, email, and which networks may
   connect. Wait for my answer. Never ask for a secret, and never guess: list what is open.
3. Write the settings into a new folder guardian-production where you were started. Where a
   secret belongs, write only its name. Add a README.md that says why each setting is as it is.
4. Check the settings: with helm lint and helm template for Kubernetes, and otherwise with
   docker compose config. Do not connect to a cluster, a registry or a database, and do not
   change anything that already exists.
5. Finish with what is open, and with the commands that I run myself, in order, from building
   the images to the first sign-in, and how I see that each one worked. Do not run them. Then
   say what I do in the console, and that a flow starts in MONITOR and not in ENFORCE.
```

To try Guardian on your own computer first, use [the prompt of guardian](https://github.com/Prottay-Ray/guardian#with-your-ai-agent).

### By hand

This starts the server alone, from its sources, for people who work on it. [Guardian in production](https://github.com/Prottay-Ray/guardian/blob/main/docs/production.md) has the steps for a team. You need Java 17 and Docker, and the ports 8080, 5432, 6379, 1025 and 8025 have to be free.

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
- [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) says how we treat each other.
- [SECURITY.md](SECURITY.md) says how to report a vulnerability.
- Guardian is under the [Apache License 2.0](LICENSE).
