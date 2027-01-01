# Changelog

This file lists what changes for the people who use guardian-server. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the version numbers follow [Semantic Versioning](https://semver.org). Server, console and SDK share one version number.

## [Unreleased]

The first release will be 1.0.0.

### Added

- Projects, flows and versions, with an editor that keeps unsaved work and reports conflicts
- Checks of a flow before it is published, with messages that say what to change
- An error for a path with a placeholder of another tool, such as `/orders/:id` or `/orders/*`, which no request ever fits, also in the pattern of `matches()`. The message has the pattern to write instead
- Advice in the guide for coding agents and in messages to match an ID in a path with `[^/]+`. With `[0-9]+`, a request such as `/bookings/+7` reaches the application without a check
- A warning when the pattern for a part of the path only fits digits, as with `[0-9]+` or `\d+`. The version can still be finalized and published
- Export of a finalized version as a file, with which an application tests its flow without a server
- Import of such a file, also one that was written by hand, as unsaved work on a new or an existing flow
- Names of stages that are unique in a version, so that logs, metrics and tests always say which stage they mean
- Trying out a flow, saved or not: requests that a person writes are played against it, and the answer says what Guardian would do and why. That includes the runs that a webhook finds by a value. A condition that compares a text with a number is marked, because the two are never equal
- Publishing to environments and audiences, with a history
- Three modes for a published flow: `ENFORCE` blocks requests, `MONITOR` only logs what it would block, and `CONTEXT_ONLY` checks nothing and only passes values on
- Protected environments, where only managers and administrators change something: Production, and every other one that an administrator chooses
- Flows of a project that share a request, such as one payment page for hotels and tours
- Stages that count exactly once, also the last one, without storing anything before it
- The parts of a path in expressions, to check that a request is about the same thing as its run
- Services with credentials for each environment, and signed delivery of the configuration to SDKs
- Allowed networks for the console and for each service in an environment
- Limits for wrong passwords with which nobody can lock somebody else out from one address
- A new version starts when all connected instances have it and can use it, so that a flow across services never mixes versions. Until then, the version from before runs. People see which instances are missing and why, and can start it anyway or cancel it
- A list of the connected instances of a service, and how many of them already have a change
- What does not work in them: a stage that fits no handler of the application, missing server-side storage, a version that they cannot use. And when each stage last got a request, with the service and the matcher that it has now
- The same in short in the list of flows, for all environments with one request
- Services that only administrators assign to projects, and that cannot disappear unnoticed while runs still need them
- Random IDs of versions, so that a restored database never mixes up old runs and new versions
- A limit for expensive work on flows, so that services get their configuration in time whatever people do in the console
- Configuration for SDKs also while Redis is down, without waiting for it
- A Redis that comes back at another address is found within seconds
- All flows that use a service, also those that somebody cannot open, with the Managers to ask
- A warning when a service only monitors a flow that should block, by its own configuration, also in the list of what uses the service
- Whether instances that cannot use a version go on with an older one, or refuse requests now, for each flow in the list
- A warning before publishing when another flow already checks a request of the version, with its project, its mode and whom to ask
- A master key that is easy to guess, also one that is readable text, stops the server at the start, with a message that says how to create one
- An earliest and a latest time of a stage that are exact when the stage before has server-side storage. With client-side storage there, 5 seconds are tolerated, and a warning says when an earliest time has no effect because of it
- Refused requests of SDKs cannot fill the log
- Answers in time also when all applications start at once, for example after an outage
- Small downloads for SDKs: compressed, and only with what the service needs. A service with 200 flows starts with 67 KB
- Metrics in the Prometheus format, on a port of their own
- An audit log of who did what, when and from where, also when Guardian acted itself
- Each entry of the audit log also as a line of JSON in the log of the server, so that a restore from a backup does not lose what happened since
- Updates without an interruption, and a way back to the previous release
- Several instances behind a load balancer, without sticky sessions
- A server for coding agents such as Claude Code, which can explain, write and publish flows, but never change what runs in Production and other protected environments. It is off unless an administrator turns it on, and everything an agent did is marked
- Sign-in of coding agents with the browser: a person sees which program asks, and decides on its projects and flows, its rights and its time. Tokens from the console remain for closed networks
- Tokens of coding agents for single flows. Such an agent finds nothing else in the project, and a person who can only open one flow can also use an agent for it
- The audit log for coding agents, when an administrator allows it for a token. An agent for some projects and flows only gets the entries about these
- Single sign-on with OpenID Connect, with administrators from a group of the provider, and emergency accounts for when it is down
- Accounts, access levels for projects and flows, and password links by email. The emails are readable in light and dark, on a phone, as plain text and in Outlook, and a name cannot put a link into them
- Another email address for an account, by an administrator. Open sessions, agent tokens and password links end, and the password stays
- Replacing the master key without new credentials for services, with a list of what still uses each key
- TLS, a user with few rights and Sentinel for Redis, and a verified certificate for PostgreSQL
- A container image that runs without root and with a read-only file system, with probes for liveness and readiness
