# Working on guardian-server

These rules keep the code easy to read and to change. The build enforces most of them. [README.md](README.md) says what the server is. Everything for the people who use it is in [the documentation in guardian](https://github.com/Prottay-Ray/guardian/tree/main/docs).

## Structure

Every package under `io.github.prottayray.guardian.server` holds one kind of class.

| Package | Contains |
|---|---|
| `controller` | REST endpoints, and nothing else |
| `service` | Business logic |
| `repository` | PostgreSQL and Redis access |
| `entity` | JPA entities |
| `requestdto`, `responsedto` | Request and response bodies |
| `model` | Internal data types |
| `mapper` | Conversion between entities, models and DTOs |
| `validator` | Flow validation rules and CEL checks |
| `trial` | Tries out a flow: plays requests against it as the SDK would |
| `mcp` | The server for coding agents: protocol, tools and their registry |
| `filter`, `security` | Servlet filters; Spring Security handlers, interceptors and access annotations |
| `config`, `properties` | Spring configuration; typed configuration values |
| `exception` | Exceptions and their translation to error responses |
| `enums`, `constant`, `util` | Enums, constants, stateless helpers |

Tests mirror these packages. API tests are in `integration` and structure tests in `architecture`.

## Build and checks

Docker must be running; the tests start their own PostgreSQL and Redis.

```bash
./gradlew build          # everything below, plus the tests
./gradlew spotlessApply  # fix formatting
```

The build fails when any of these reports a problem:

| Check | Enforces | Rules |
|---|---|---|
| Spotless | Formatting and unused imports | palantir-java-format |
| Checkstyle | Naming, size, complexity, magic numbers, the form of comments | `config/checkstyle/checkstyle.xml` |
| PMD | Code smells and likely bugs | `config/pmd/ruleset.xml` |
| ArchUnit | Package contents, dependencies and test names | `ArchitectureTest`, `TestNamingTest` |
| `javac` | Compiler warnings | `-Xlint:all,-processing -Werror` |
| NullAway | What can be null | `checkNullness` in `build.gradle.kts` |

Fix findings rather than suppressing them. A suppression needs a comment with its reason.

To see what the tests cover, run this and open `build/reports/jacoco/test/html/index.html`:

```bash
./gradlew test jacocoTestReport
```

No number has to be reached, because that leads to tests for the number. Use the report to find what has no test and should have one.

To build into another folder, for example while a server started with `bootRun` uses `build/`, write this to a file such as `/tmp/guardian.init.gradle`:

```groovy
allprojects { layout.buildDirectory = file("/tmp/guardian-build") }
```

Then pass the file to Gradle:

```bash
./gradlew --init-script /tmp/guardian.init.gradle build
```

## Run it on your computer

This starts the server alone, from its sources. You need Java 17 and Docker, and the ports 8080, 5432, 6379, 1025 and 8025 have to be free.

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

## Null

Every package is `@NullMarked`, so nothing is null unless it says `@Nullable`. NullAway checks this in the build, for the production code. It needs Java 25, which Gradle downloads when the computer does not have it. Guardian itself is compiled with Java 17.

- When something can really be null, the type says so and the code handles it. Write a test that fails without that.
- When something cannot be null and the checker does not see why, first try to write the code so that it does. `requireNonNull` is for what other code or a library guarantees, and a comment names it. There are no suppressions.
- The checker believes what comes from outside: requests, files and the database. So `RequestNullnessTest` and `EntityNullnessTest` check that each of these fields is `@Nullable`, validated or has a default.
- Two queries of one transaction can see different states. When the second has to find what the first one found, the transaction is `REPEATABLE_READ`. Then `Lookup.require` says that an entry of a map exists.

## Comments

Write a comment only where it says what the code cannot: a reason, a danger, a rule from outside, or a formula. A comment that repeats a name, a type or the next line goes, and so does one about how the code was before; often a better name makes it unnecessary. One line is `// …`, several lines are `/* … */`, and there is no Javadoc.

## What runs on GitHub

| When | What |
|---|---|
| Pull request, and push to `main` | All checks above, the links between documents, the scripts, the workflows, the image, code scanning, and known vulnerabilities in the libraries and the image. When a migration changed, also the previous release on the new schema |
| Every Monday | Known vulnerabilities in `main` and in the newest released image, and code scanning |
| Tag such as `v1.2.3` or `v1.2.3-rc.1` | All checks without any cache, and then the release |

- **A new job** in [ci.yml](.github/workflows/ci.yml) also goes into the `needs` of `All CI checks`, because the rules for `main` ask only for that one.
- **The tests run in three parts** at the same time. `testParts` in `build.gradle.kts` lists all but the last part, which has every test that is in no list. So a new test always runs. When one of the three jobs takes much longer, move some tests. `./gradlew test -PtestPart=1/3` runs one part. For a fourth part, add a list there and a number in `ci.yml`.
- **The coverage** of all parts is a table in the summary of the run, and the whole report is the artifact `coverage`.
- **The links** are checked by `python3 .github/check_links.py`.

## Releases

**Pushing a tag `v*` publishes**, so only the owner does it, as [Releasing Guardian](https://github.com/Prottay-Ray/guardian/blob/main/docs/releasing.md) says. A version that exists is never replaced. So when a job of [release.yml](.github/workflows/release.yml) after `Publish image` fails, repeat only the failed jobs, and not the whole run.

When you change `.github/scripts/release-image.sh`, run its test. It needs Docker, and uses a registry on your computer:

```bash
.github/scripts/test-release-image.sh
```

guardian-console has the same two files. `.github/release_notes.py` comes from guardian, so change it there.

## Dependencies

The versions of all libraries are locked, so every build uses the same ones and [OSV-Scanner](https://google.github.io/osv-scanner/) can check them for known vulnerabilities. After changing a dependency, update the lock files:

```bash
./gradlew dependencies --write-locks
```

When a library brings along a version with a vulnerability, raise it with a constraint in `build.gradle.kts`. When there is no fix, add an exception with a reason and an end date to `osv-scanner.toml`.

The scan of the image fails for a vulnerability that is high or critical and has a fix. Then update the base image. When there is no newer one, look up what an attacker needs. If the image cannot offer that, add an exception to `.grype.yaml` with the reason, for that version of the package only.

Dependabot suggests updates once a week. It does not update `buildscript-gradle.lockfile`, so run the command above on its branch when it raises a Gradle plugin. Actions and base images are pinned to a commit or digest.

## Access

`AccessService` decides who may do what in projects and flows, and `@AdminOnly` marks what only administrators may do. `AuthorizationTest` fails when an endpoint has no access rule.

`SsoAccountService` alone decides which account somebody gets with single sign-on, and `SignInPolicyService` who can use a password. Everything that checks, sets or sends one asks it.

## Coding agents

An agent acts with a token, for a person and with less than their rights. `Caller` says so, and three things enforce it:

- The API only accepts sessions, so a token does nothing outside `/mcp`.
- `AccessLevelService` limits the level to Editor, and the flows to those that the token covers. Whatever names a flow that the person can open also asks `Caller.coversFlow` or `Caller.coversProject`.
- `AuditService` refuses every action that `AuditAction.isOpenToAgents` does not name, which undoes the change.

What does none of these, because it is not in the audit log or belongs to one person, calls `caller.requirePerson()`. `AgentLimitsTest` fails when you add an endpoint or a service method that can change something, and do not decide whether agents may use it.

A tool is a request record, a method of a service whose name starts with `Agent`, a file in `src/main/resources/mcp` with its schema, and an entry in `AgentTools`. Few tools that match a task work better than one for each endpoint. A tool never returns a secret or an email address, and its errors say what the agent can do next.

Everybody can send the requests of the sign-in with the browser. So nothing is stored before a request is valid, and Guardian only calls hosts that the deployment lists. `AgentSignInTest` and `AgentRenewalTest` have a test for each kind of misuse. After an update of Spring Security, also try the sign-in with a real agent.

## Rules for flows

Each rule in `validator` is a `FlowRule`. It counts when a version is finalized, and **not** for versions that are finalized already. Otherwise a stricter rule in a new release would stop people from going back to a version that worked, at the moment when they need it. Only a rule against harm that can happen now answers `true` to `countsForFinalizedVersions`. It must not need the expressions, because publishing never waits for a busy server.

Messages use the words of the console, such as "At most" and not `repeatMax`, and "server-side storage" and not `SERVER` or the technology behind it. The `field` of a problem has the name for agents. `Wording` checks this in the tests.

`trial` tries out a flow with the rules of the SDK, and has to give the same answers. People paste real requests there. So nothing in it stores or logs anything, and records with values of a request have a `toString` without them.

## Expensive work

Compiling and evaluating the expressions of a whole flow can keep a processor busy for a second. `ExpressionWorkService` lets only a few calls do it at once, so that SDKs never wait for people who use the console.

- Whatever checks or tries the expressions of a whole flow does it inside of `run`, and calls `run` outside of a transaction. Both are checked when it runs.
- An endpoint that always does it has `@ChecksExpressions`. Then a person with too many calls is refused before the body is read. For a tool of coding agents, set `checksExpressions` in `AgentTools`.
- Publishing a finalized version never needs it, and neither does a change that makes something safer, such as switching a flow off.

## When a version starts

`RolloutService` decides whether a setting waits, and what new runs use until then. `WaitingVersionService` starts it when `VersionReadinessService` finds that all instances have it.

- No request of an SDK waits for this or takes a lock for it.
- An empty Redis looks like a service without instances. So no version starts by itself before the server has listened for 90 seconds without a gap.
- In doubt a version waits, because a person can always start it. A flow never becomes stricter by waiting or cancelling.
- Queries for what runs now have to look at `started_at`. [The data model](docs/data-model.md#a-version-that-waits) says what the columns mean before and after the start.

`InstanceProblem.find` alone decides what does not work in the instances, for the page of a flow and for the list of flows. The list needs as many queries for a hundred flows as for one, and asks Redis outside of a transaction. Keep it so.

## Outages and load

Guardian must never be the reason why an application fails. So SDKs get their flows also while Redis is down.

- What a `GET` of an SDK needs from Redis goes through `RedisOutageService.ask`. While Redis is down, that returns nothing and does not wait. Only a request that cannot change anything may go on without the check of its nonce.
- An outage of Redis must not make an instance unready.
- `OutageFilter` turns an outage into 503 wherever it happens. Nothing else catches one, except what has to go on without the data store.
- A statement of a request has to answer within 5 seconds, or its connection is closed and the change undone. Work in the background that can take longer sets a longer limit for its transaction, as `AuditEventRepository.removeBefore` does.
- An SDK gives up after 5 seconds and asks again. So `OverloadFilter` refuses its requests that waited too long, and never those of the console. A load test has to give up and ask again in the same way, or it does not show the problem.

No test has a Redis that changes its address. After an update of Lettuce, try that with containers: remove Redis, start it with another `--ip`, and look at `/actuator/health`.

## Audit log

Every change that lasts records an `AuditAction` through `AuditService`, in the transaction of the change. What no person decided names the `SystemPart` that did. `AuditLogTest` fails when an endpoint is missing in its lists, or an action is never recorded.

- `AuditMapper` says which fields of an entity are kept. Never add a secret, a password, a token or an email address.
- The names of the actions are part of the API and never change. An action that deletes something ends with `_DELETED` and records the name, which all older entries about it then show.
- `AuditLineService` writes each entry also into the log. Others search in these lines, so the logger `guardian.audit` writes nothing else, and the fields of `AuditLine` never change their names. [The page about the audit log](https://github.com/Prottay-Ray/guardian/blob/main/docs/operate/audit-log.md#audit-entries-in-the-log) describes them.

## Logging and metrics

Classes log through SLF4J with Lombok's `@Slf4j`.

| Level | Used for |
|---|---|
| `INFO` | State changes and one line per request |
| `WARN` | Rejected requests |
| `ERROR` | Unavailable dependencies and unexpected failures |
| `DEBUG` | Reads and internal decisions |

- Apart from the lines of the audit log, log IDs only, and the address of a client only when a request of an SDK is refused. Never log passwords, tokens, secrets, signatures, emails, query strings or request bodies.
- An expected failure is one line without a stack trace, however many requests it hits. `DataFailures` describes those of PostgreSQL and Redis without the values of the request.
- The names of metrics are used in the alerts of others, so they do not change. A label only takes values from a fixed list, never something that a caller sends.

## Updates

During an update, the previous release and the new one run at the same time, and an operator can go back to the previous one. Both have to work on the new schema and with the same Redis.

- **Add first, remove in a later release.** A release adds a table, a column or a value, and still works without it. Only a later release removes what the one before it no longer uses. To rename something, add the new one, write both, and remove the old one in the next release.
- A new column can be null or has a default, because the previous release does not fill it. A new constraint is `NOT VALID` and accepts what the previous release writes.
- `MigrationRulesTest` refuses statements that take something away. If one is safe nevertheless, write the reason in the line before it, as `-- Safe for the previous release: …`.
- `scripts/test-previous-release.sh` runs the tests of the previous release on the new schema. A release candidate does not count as a release.
- The previous release reads what the new one stored, and an enum that it does not know makes it fail. So a release first learns to read a new value, and the next one writes it. Only the actions of the audit log are free, because a release leaves out those that it does not know.
- When the form of a value in Redis changes, give the key a new name.
- A migration that was pushed never changes. Add a new one, and test it with existing data in `DataMigrationTest`.

## OpenAPI

The console generates its types from the OpenAPI document at `/v3/api-docs`, so the document has to be right. A server only has it with `GUARDIAN_API_DOCS_ENABLED=true`, and in the tests.

- Every endpoint has an `@Operation` with an ID and a summary. The ID is part of the API: it says what the endpoint does, is unique, and does not change.
- Every field of a response is required, and a field that can be null is nullable. Mark such fields with `@Nullable` in the record; nothing else is needed. A field of a request that can be left out is `@Nullable` too.
- Types used in both directions, such as `FlowGraph`, have a separate request schema with the suffix `Input`, where fields can be left out.
- `@ApiErrors` names the errors that are particular to an endpoint. Those that follow from its parameters and access rules are added by `ErrorResponseConfig`. When an error has additional fields, describe them in `ProblemSchemas`.

Every API test compares the errors it receives with the document, and fails when one is missing.

## Tests

- Test behaviour, including failures, concurrency and access rights. A fixed bug and a new constraint get a test that fails without the change.
- Tests use a real PostgreSQL and Redis, both with TLS. Guardian is a user of Redis who has only the rights in `src/test/resources/redis/users.acl`. A new command or prefix of keys needs a right there and in [the documentation](https://github.com/Prottay-Ray/guardian/blob/main/docs/operate/databases.md#rights-in-redis). `redis` in `IntegrationTest` is for the tests themselves and can do everything.
- `SsoTest` signs in at a real Keycloak in a container. The secrets in `keycloak/guardian-realm.json` are for tests only.
- Spring pauses the server of a test class that is not needed at the moment. At the end, such a server can write `Could not look for versions to start: … has been STOPPED`, which is harmless.
- The name of a test states a condition and an outcome: `whenAudienceIsTaken_thenSettingIsRejected`.
- `hmac-vectors.json`, `path-examples.json`, `expression-examples.json`, `delivery-examples.json` and `flow-check-examples.json` are shared with the SDK, which tests against the same files. A new rule for expressions gets an example: in `refused` when the SDK has the same rule, and otherwise in `refusedOnlyByServer`.
- `flow-examples.json` comes from guardian-java-sdk. Do not edit it here: change it there, copy it, and then make `FlowExamplesTest` pass. `flow-file-example.json` is the example in `docs/reference/flow-file.md` of guardian.

## Changes

- Commits do one thing each. The message says what changed for the reader and why, in plain English.
- A change that a user can notice is finished when `docs/` in [guardian](https://github.com/Prottay-Ray/guardian) and the Unreleased section of [CHANGELOG.md](CHANGELOG.md) say it too.
- `.github/check_reference.py` of guardian compares settings, defaults, error codes and metrics with the code. Run it before you push a change to one of them, with guardian and the other repositories next to this one:

  ```bash
  GUARDIAN_SERVER_SOURCE=../guardian-server GUARDIAN_CONSOLE_SOURCE=../guardian-console GUARDIAN_JAVA_SDK_SOURCE=../guardian-java-sdk \
    python3 ../guardian/.github/check_reference.py
  ```

- A document of this repository changes in the same commit as the code it describes. `docs/` has only what people need to change the code: [the data model](docs/data-model.md) says what the tables mean and what the database guarantees. The banners come from `.github/make_banners.py` of guardian, so do not edit them here.
