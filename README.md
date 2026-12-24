# guardian-server

Control plane for Guardian: user and service administration, the flow builder APIs, publication, and configuration delivery to SDKs.

Java 17, Spring Boot 4.2, PostgreSQL 14 or later, Redis 7.

## Run locally

Start PostgreSQL and Redis:

```bash
docker compose up -d
```

Create a master key. It encrypts SDK secrets, so keep it: losing it means reissuing every credential.

```bash
openssl rand -base64 32
```

Start the server with that key and a first administrator:

```bash
GUARDIAN_MASTER_KEY=<key> \
GUARDIAN_COOKIE_SECURE=false \
GUARDIAN_BOOTSTRAP_ADMIN_EMAIL=admin@example.com \
GUARDIAN_BOOTSTRAP_ADMIN_PASSWORD=<at least 12 characters> \
./gradlew bootRun
```

The bootstrap administrator is only created while no users exist.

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
| Checkstyle | Naming, size, complexity, magic numbers | `config/checkstyle/checkstyle.xml` |
| PMD | Code smells and likely bugs | `config/pmd/ruleset.xml` |
| ArchUnit | Package contents, dependencies and test names | `ArchitectureTest`, `TestNamingTest` |
| `javac` | Compiler warnings | `-Xlint:all -Werror` |

Fix findings rather than suppressing them. A suppression needs a comment with its reason.

## Logging

Classes log through SLF4J with Lombok's `@Slf4j`.

| Level | Used for |
|---|---|
| `INFO` | State changes and one line per request |
| `WARN` | Rejected requests |
| `ERROR` | Unavailable dependencies and unexpected failures |
| `DEBUG` | Reads and internal decisions |

Every line of a request carries its ID, which is returned as `X-Request-ID`. A caller can send its own ID in the same header.

Log IDs only. Never log passwords, tokens, secrets, signatures, emails, query strings or request bodies.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `GUARDIAN_DB_URL`, `GUARDIAN_DB_USERNAME`, `GUARDIAN_DB_PASSWORD` | local compose values | PostgreSQL |
| `GUARDIAN_REDIS_HOST`, `GUARDIAN_REDIS_PORT`, `GUARDIAN_REDIS_PASSWORD` | `localhost`, `6379`, empty | Redis; use the `noeviction` policy |
| `GUARDIAN_MASTER_KEY` | required | Base64 of 32 bytes |
| `GUARDIAN_MASTER_KEY_ID` | `k1` | ID of the key used for new secrets |
| `GUARDIAN_CONSOLE_URL` | `https://localhost:3000` | Base URL of password links |
| `GUARDIAN_COOKIE_SECURE` | `true` | Set to `false` only for local HTTP |
| `GUARDIAN_FORWARD_HEADERS_STRATEGY` | `none` | Set to `native` behind a trusted proxy, so rate limits see the client address |

To rotate the master key, add the new one as `GUARDIAN_SECRETS_KEYS_K2`, set `GUARDIAN_MASTER_KEY_ID=k2`, and keep the old key while credentials encrypted with it exist.

## API

The OpenAPI document is at `/v3/api-docs` and Swagger UI at `/swagger-ui.html`, both after signing in.

### Console

Endpoints are under `/api/v1`.

1. `GET /api/v1/auth/csrf` sets the `XSRF-TOKEN` cookie. Send its value as `X-XSRF-TOKEN` on every write.
2. `POST /api/v1/auth/login` takes form fields `email` and `password` and returns 204. The CSRF token changes at login, so call `/auth/csrf` again.
3. `POST /api/v1/auth/logout` returns 204. Spring Security handles it, so it does not appear in the OpenAPI document.

Errors are `application/problem+json` with a stable `code`. Lists take `limit` and `cursor` and return `nextCursor`.

`GET /api/v1/flows` can also be searched, filtered and sorted. Filters combine with AND.

| Parameter | Values |
|---|---|
| `name` | Part of the name, ignoring case |
| `status` | `ACTIVE`, `INACTIVE` |
| `published` | `true` for flows with a published version, `false` for the others |
| `newestVersionStatus` | `DRAFT`, `FINALIZED` |
| `serviceId` | Flows with a stage of this service in the newest or the published version |
| `sort` | `CREATED_AT` (default), `NAME`, `MODIFIED_AT`, `PUBLISHED_AT`, `NEWEST_VERSION_MODIFIED_AT` |
| `direction` | `ASC` (default), `DESC` |

- Unpublished flows come last when sorting by `PUBLISHED_AT`, in both directions.
- `MODIFIED_AT` changes when the flow is renamed, described, switched on or off, or published. Saving a version changes `NEWEST_VERSION_MODIFIED_AT` instead.
- A cursor belongs to the `sort` and `direction` it came from. Using it with others returns 400 `INVALID_CURSOR`. Start without a cursor when a filter changes.

`GET /api/v1/editor-sessions` is the exception to paging: it returns all open sessions of the caller at once, most recently changed first.

In the OpenAPI document every response field is required, and a field that can be null is nullable. Mark such fields with `@Nullable` in the record; nothing else is needed. Types used in both directions, such as `FlowGraph`, have a separate request schema with the suffix `Input`, where fields can be left out.

### SDK

`GET /sdk/v1/flow-versions?limit=&cursor=` returns every version that was ever published and has a stage in the calling service.

- Send the `ETag` back as `If-None-Match` on the first page to get 304 when nothing changed.
- On 409 `SNAPSHOT_CHANGED`, discard the pages and restart without a cursor.

Every request is signed:

| Header | Value |
|---|---|
| `X-Service-Name` | Service name |
| `X-Credential-ID` | Credential ID |
| `X-Instance-Identifier` | Diagnostic instance name |
| `X-Timestamp` | Epoch milliseconds, within 5 minutes of server time |
| `X-Nonce` | 16–128 characters of `A-Z a-z 0-9 _ -`, never reused |
| `X-Signature` | Unpadded Base64URL of the HMAC-SHA256 |

The HMAC key is the Base64URL-decoded secret. The signed text is these values joined by `\n`:

```text
GUARDIAN-HMAC-SHA256-V1
<method>
<raw path>
<raw query parameters, sorted and joined by &>
<lowercase hex SHA-256 of the body>
<service name>
<credential ID>
<timestamp>
<nonce>
<instance identifier>
```

[`hmac-vectors.json`](src/test/resources/hmac-vectors.json) contains test vectors for SDK implementations.
