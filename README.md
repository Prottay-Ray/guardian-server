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

**guardian-server is where your team keeps the rules of Guardian: it stores them, decides who may change them, and gives them to the services that enforce them.**

Guardian checks each request to your backend services against what really happened before it, for example that a booking was made, and that the amount paid is its price. It also [carries context](https://github.com/Prottay-Ray/guardian/blob/main/docs/concepts/context.md): a value that one request stores, such as a price, reaches later ones, also in another service.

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

## Use it

Everything for the people who use Guardian is in the repository [guardian](https://github.com/Prottay-Ray/guardian). It also starts the server, the console and an example with one command.

| I want to | Read |
|---|---|
| Try Guardian on my computer | [Quickstart](https://github.com/Prottay-Ray/guardian/blob/main/docs/start/quickstart.md) |
| Run it for my team | [Guardian in production](https://github.com/Prottay-Ray/guardian/blob/main/docs/operate/production.md) |
| Look up a setting | [Settings of the server](https://github.com/Prottay-Ray/guardian/blob/main/docs/reference/server-settings.md) |
| Call the API, or write an SDK | [API](https://github.com/Prottay-Ray/guardian/blob/main/docs/reference/api.md) and [API for SDKs](https://github.com/Prottay-Ray/guardian/blob/main/docs/reference/sdk-api.md) |
| Let a coding agent help | [Set up your agent](https://github.com/Prottay-Ray/guardian/blob/main/docs/agents/set-up.md) |

**Not released yet.** The first release will be 1.0.0.

## Work on it

You need Java 17 and Docker. The tests start their own PostgreSQL and Redis:

```bash
git clone https://github.com/Prottay-Ray/guardian-server.git
cd guardian-server
./gradlew build
```

- [CONTRIBUTING.md](CONTRIBUTING.md) explains the structure, the checks and the conventions, and [how to start the server from its sources](CONTRIBUTING.md#run-it-on-your-computer).
- [The data model](docs/data-model.md) describes the tables and what the database guarantees.
- [SECURITY.md](SECURITY.md) says how to report a vulnerability, and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) how we treat each other.

Guardian is under the [Apache License 2.0](LICENSE).
