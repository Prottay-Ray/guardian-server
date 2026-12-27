# guardian-server

Control plane for Guardian: projects and access, services and their credentials, the flow builder APIs, publishing to environments, and configuration delivery to SDKs.

Java 17, Spring Boot 4.2, PostgreSQL 14 or later, Redis 7.

## Run locally

Start PostgreSQL, Redis and [Mailpit](https://mailpit.axllent.org), a mailbox for testing:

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

To try the emails, also set these variables. Mailpit delivers nothing and shows every email at <http://localhost:8025>.

```bash
GUARDIAN_SMTP_ENABLED=true
GUARDIAN_SMTP_HOST=localhost
GUARDIAN_SMTP_PORT=1025
GUARDIAN_SMTP_ENCRYPTION=NONE
GUARDIAN_SMTP_FROM_ADDRESS=guardian@example.com
```

## Run in a container

The image contains only a Java runtime and the application, for amd64 and arm64. It is not published to a registry yet, so build it first:

```bash
docker build --tag guardian-server .
```

It needs a PostgreSQL and a Redis that it can reach:

```bash
docker run --detach --name guardian-server --publish 8080:8080 \
  --read-only --tmpfs /tmp --cap-drop ALL --security-opt no-new-privileges --stop-timeout 45 \
  --env GUARDIAN_DB_URL=jdbc:postgresql://<host>:5432/guardian \
  --env GUARDIAN_DB_USERNAME=<user> \
  --env GUARDIAN_DB_PASSWORD=<password> \
  --env GUARDIAN_REDIS_HOST=<host> \
  --env GUARDIAN_MASTER_KEY=<key> \
  --env GUARDIAN_CONSOLE_URL=<address of the console> \
  --env GUARDIAN_BOOTSTRAP_ADMIN_EMAIL=<email> \
  --env GUARDIAN_BOOTSTRAP_ADMIN_PASSWORD=<at least 12 characters> \
  guardian-server
```

- The process runs as user 10001. It writes only to `/tmp`, so the root file system can be read-only.
- The heap takes up to 75% of the memory limit of the container. 768 MB is a good start. `JAVA_TOOL_OPTIONS` adds options for the JVM.
- The database schema is created and updated at startup. Several instances can start at the same time.

| Probe | Path | Answers `UP` while |
|---|---|---|
| Liveness | `/actuator/health/liveness` | The process works. A failure means that it has to be restarted |
| Readiness | `/actuator/health/readiness` | The instance accepts requests, PostgreSQL answers, and Redis answered at least once since the start |

An instance stays ready [while Redis is down](#when-postgresql-or-redis-is-down). Otherwise a load balancer would take all instances away, and with them the flows of the SDKs. A new instance only becomes ready after it reached Redis, so an update with a wrong address or password does not replace those that work. `/actuator/health` also says whether Redis answers now.

The health check of the image uses the readiness probe. When the server is asked to stop, it accepts no new requests, finishes the current ones within 20 seconds, and sends the emails it has started within another 20. Give it 45 seconds before it is killed: `--stop-timeout 45` in Docker, or `terminationGracePeriodSeconds: 45` in Kubernetes.

### Several instances

Several instances can run behind one load balancer, with the same PostgreSQL, Redis and variables. Any of them can answer any request, so sticky sessions are not needed. Sessions, unsaved work and rate limits are in Redis, and the nightly removal of old audit entries can run on all of them at once.

One limit is per instance: how many people can have a whole flow checked or tried at the same moment.

### Sizing

Give a server at least 2 CPUs and 768 MB, and run two of them so that one can fail. Measured with one server next to its PostgreSQL and Redis on one computer. 20 services had 5 small flows each. So the numbers show the order of magnitude, and larger flows take longer.

While nothing changes, every instance of an application asks for the settings every 30 seconds, and reports every 5 minutes what works in it:

| Instances of applications | Requests a second | 1 CPU | 2 CPUs |
|---|---|---|---|
| 12,000 | 400 and 40 reports | 95% within 0.05 seconds | |
| 18,000 | 600 and 60 reports | 95% within 0.2 seconds, with little left | |
| 24,000 | 800 and 80 reports | Too much: 0.6 seconds, and up to 1.1 | 95% within 0.03 seconds |

The reports are less than a fifth of the work. PostgreSQL needs about as much as the server: one CPU at 600 requests a second.

The hardest moment is when all applications start at once, for example after an outage. Each loads the settings and 5 versions, and reports. An SDK waits 5 seconds for an answer and then tries again, for 10 seconds when it has saved flows, and otherwise for 30. After that, it starts with the saved flows, or not at all when it has none. So this is how long it takes until all have the current flows:

| Start at the same moment | 1 CPU | 2 CPUs | 4 CPUs |
|---|---|---|---|
| 1,000 instances | 18 to 26 seconds | 5 seconds | 3 seconds |
| 3,000 instances | Too much: a third to a half gets none in 30 seconds | 13 seconds | 7 seconds |
| 1,000 instances, and Guardian itself has just started | Too much: three quarters get none in 30 seconds | 19 seconds | 8 seconds |

A server that has just started is up to ten times slower, until Java has compiled what is used often. With one CPU, that takes minutes.

When more requests arrive than a server can answer, those of SDKs that already waited 2 seconds get 429 `SERVER_BUSY` at once, and the SDK tries again. Otherwise the server would work for applications that gave up waiting, and hardly any would get an answer. Requests of the console are never refused for this reason. `guardian_sdk_overload_total` counts the refusals: when it grows for longer than a restart takes, add CPUs or servers.

A published version is no such moment, because instances notice it at different times within 30 seconds, and use it after 60. One server with 2 CPUs loads it for about 200 instances a second.

What one instance loads, for a service with flows of five stages, one of them in another service:

| | 20 flows | 200 flows |
|---|---|---|
| First start: the settings and all versions | 7 KB in 2 requests, 23 ms | 67 KB in 3 requests, 49 ms |
| The same without compression | 62 KB | 615 KB |
| Nothing changed | No body, 8 ms | No body, 13 ms |
| After one publication: the settings and one version | 2 KB, 16 ms | 12 KB, 22 ms |

The sizes are those of the bodies. The times are medians of 25 loads, one after the other, with server, database and SDK on one computer, so the network comes on top. Compression takes about a quarter of the computing time of a start, which only matters when very many start at once. Without it, 3,000 instances with 200 flows would load 1.8 GB instead of 0.2.

The flows of other services hardly count. For a service with 20 flows, the query behind the settings takes about 2 ms, whether the environment has 100 or 1,000 flows with 10 versions each that runs still use.

### Updates

Start new instances first and stop the old ones when the new ones are ready. Both releases can run at the same time: a new release only adds to the database what the previous one can ignore. So you can also go back to the previous release, without restoring the database.

- Go through each minor version in turn. What a release no longer needs is removed one release later at the earliest, so skipping one can break the instances that still run.
- After going back, the audit log leaves out entries about actions that the older release does not know. They are there again after the next update.
- Somebody whose session the other release cannot read has to sign in again.
- Make a copy of the database before an update all the same.

## Versions

Server, console and SDK are released together under one version number, which follows [Semantic Versioning](https://semver.org). Use the same version of server and console. An SDK works with every server of the same major version that is at least as new. [CHANGELOG.md](CHANGELOG.md) lists what changed.

## Concepts

**Environments** belong to the whole organisation. Development and Production exist once and keep their names. Staging environments can be added, renamed and removed by an administrator.

An environment can be **protected**. Then only managers and administrators change what runs there, coding agents never do, and it is not split into audiences. Production always is protected and Development never. Administrators decide it for the others, for example for a second region that real users have.

**Services** have separate credentials for each environment, and can be limited to [allowed networks](#allowed-networks).

**Projects** contain flows and the services that these flows may use. The first project is "Main", and it can be renamed.

**Publishing** creates a setting: the version, the enforcement mode, and whether the flow is on. Every environment has its own settings, so the same version can run in `ENFORCE` in staging and in `MONITOR` in production.

**Audiences** separate teams that share an environment. Outside protected environments, a setting can be limited to a list of audience IDs. An SDK that sends one of them uses this setting. Every other SDK uses the setting for the whole environment.

[docs/data-model.md](docs/data-model.md) describes how all of this is stored.

### Access

An account is an administrator or a member. Members only see projects and flows they were added to. Access to a project covers all of its flows, and the higher level counts.

| Can do | Viewer | Editor | Manager | Administrator |
|---|---|---|---|---|
| See flows, versions and history | ✓ | ✓ | ✓ | ✓ |
| Create and edit flows, finalize, delete drafts | | ✓ | ✓ | ✓ |
| Publish, except to protected environments | | ✓ | ✓ | ✓ |
| Publish to protected environments such as Production, archive and move flows, manage people | | | ✓ | ✓ |
| Create, change and delete projects | | | ✓ | ✓ |
| Assign services to projects | | | | ✓ |
| Manage accounts, services, credentials and environments, read the audit log | | | | ✓ |

- `GET …/projects/{id}/members` and `…/flows/{id}/members` list the people who were added there. `…/access` lists everyone who can see the project or flow, with each reason: `ADMINISTRATOR`, `PROJECT` or `FLOW`. Both need the level Manager.
- A flow can block requests of its services, so only administrators decide which services a project may use. Members see the services of their projects, and for each of them the names of all projects that use it. `GET …/services/{id}/usage` also names all flows that check its requests, with their environments, audiences and mode. That is true for flows that the caller cannot open, and then it names up to three Managers to ask. `monitoredByService` says that a flow should block, but the service [only monitors it](#connected-instances). It says nothing about the stages and versions of these flows.
- A service cannot be deactivated or taken away from a project while a flow that uses it is on. For 31 days, the same goes for a version that was replaced, because runs still use it and somebody may have to go back to it. The answer `SERVICE_STILL_DELIVERED` names these versions, and an administrator who does not want to wait sends `evenIfDelivered`.
- Something the caller cannot see is answered with 404. Something they can see but not change is answered with 403 and the `requiredLevel`.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `GUARDIAN_DB_URL`, `GUARDIAN_DB_USERNAME`, `GUARDIAN_DB_PASSWORD` | local compose values | [PostgreSQL](#postgresql) |
| `GUARDIAN_REDIS_HOST`, `GUARDIAN_REDIS_PORT` | `localhost`, `6379` | [Redis](#redis), which has more variables; use the `noeviction` policy |
| `GUARDIAN_MASTER_KEY` | required | Base64 of 32 bytes. The [master key](#master-key) with the ID `k1` |
| `GUARDIAN_MASTER_KEY_ID` | `k1` | ID of the key used for new secrets |
| `GUARDIAN_LOST_MASTER_KEYS` | empty | IDs of keys that nobody has any more |
| `GUARDIAN_CONSOLE_URL` | `https://localhost:3000` | Base URL of password links and of links to flows |
| `GUARDIAN_COOKIE_SECURE` | `true` | Set to `false` only for local HTTP |
| `GUARDIAN_TRUSTED_PROXIES` | empty | Addresses and ranges of the proxies in front of Guardian, separated by commas. See [Behind a proxy](#behind-a-proxy) |
| `GUARDIAN_SDK_URL` | empty | Where services reach Guardian, for example `https://guardian.example.com`. The console shows it to people who connect a service |
| `GUARDIAN_METRICS_PORT` | off | The port for [metrics](#metrics), for example `9090` |
| `GUARDIAN_AUDIT_RETENTION` | `365d` | How long the [audit log](#audit-log) keeps its entries. More than 30 days |
| `GUARDIAN_AUDIT_LOG_LINES` | `true` | Writes each entry of the audit log [also into the log of the server](#audit-entries-in-the-log) |
| `GUARDIAN_SSO_ENABLED` | `false` | Turns on [single sign-on](#single-sign-on) |
| `GUARDIAN_CONSOLE_NETWORKS` | empty | Limits the console to these addresses and ranges. See [Allowed networks](#allowed-networks) |
| `GUARDIAN_API_DOCS_ENABLED` | `false` | Serves the [description of the API](#api) |
| `GUARDIAN_MCP_ENABLED` | `false` | Lets [coding agents](#coding-agents) connect |
| `GUARDIAN_MCP_URL` | `/mcp` below the console | Where coding agents reach Guardian, when that is another address |
| `GUARDIAN_MCP_CLIENT_HOSTS` | empty | Hosts that may describe programs for the [sign-in with the browser](#sign-in-of-coding-agents), for example `claude.ai` |

### When PostgreSQL or Redis is down

| | PostgreSQL is down | Redis is down |
|---|---|---|
| SDKs that ask for flows and versions | 503. Applications that run go on with the flows they have | Work as always, without the check for repeated requests |
| Reports of SDKs about [their instance](#connected-instances) | 503. No application waits for them | 503 at once. No application waits for them |
| Console and coding agents | 503 | 503, because sessions, limits and unsaved work are in Redis |
| [Connected instances](#connected-instances) | 503 | Nothing is known, and requests of this time are not counted |
| Readiness | `DOWN` | Stays `UP` |

- 503 comes within a few seconds, and Guardian works again by itself afterwards. Nothing has to be restarted.
- The first requests after Redis stops answering can wait up to 2 seconds. Then Guardian knows it, and asks Redis once per second whether it is back, while the requests of SDKs no longer wait for it. Redis also counts as down when it is full or refuses to write.
- The log has one line when Redis stops working and one when it is back. `guardian_sdk_without_redis_total` counts the requests of SDKs that were answered without it.
- Without the check for repeated requests, somebody who recorded a signed request can send it again while its `X-Timestamp` is valid. They only get the same settings that the service gets. A request that changes something is never accepted without the check.
- Redis can come back at another address, for example after a failover. Guardian looks up the name again after 5 seconds at most, and gives up a connection on which nothing arrived for 10 seconds.

A parameter in `GUARDIAN_DB_URL`, such as `?socketTimeout=10`, replaces the timeout that Guardian sets. It then also applies to migrations.

### PostgreSQL

Outside of a private network, let Guardian check the certificate of PostgreSQL. `verify-full` encrypts the connection, and refuses a server with another name or a certificate from somebody else:

```bash
GUARDIAN_DB_URL='jdbc:postgresql://db.example.com:5432/guardian?sslmode=verify-full&sslrootcert=/certificates/ca.pem'
```

- `sslrootcert` is a PEM file with the certificate authority. In a container, mount it, for example with `--volume ./certificates:/certificates:ro`. The user 10001 has to be able to read it.
- For a certificate from a public authority, use `sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory` instead of `sslrootcert`.
- `sslmode=require` only encrypts. Somebody in between could still pretend to be PostgreSQL.

### Redis

Redis keeps sessions, unsaved work, rate limits, and what is known about connected instances. It needs version 7. SDKs get their flows [also without it](#when-postgresql-or-redis-is-down).

| Variable | Default | Purpose |
|---|---|---|
| `GUARDIAN_REDIS_HOST`, `GUARDIAN_REDIS_PORT` | `localhost`, `6379` | Where Redis is. Not used with Sentinel |
| `GUARDIAN_REDIS_DATABASE` | `0` | The number of the database |
| `GUARDIAN_REDIS_USERNAME`, `GUARDIAN_REDIS_PASSWORD` | empty | A user with [few rights](#rights-in-redis), or only the password |
| `GUARDIAN_REDIS_SSL_ENABLED` | `false`, `true` with a certificate below | Uses TLS, and checks the certificate and the name of Redis |
| `GUARDIAN_REDIS_SSL_CERTIFICATE_AUTHORITY` | those that Java knows | A PEM file with your own certificate authority |
| `GUARDIAN_REDIS_SSL_CERTIFICATE`, `GUARDIAN_REDIS_SSL_PRIVATE_KEY` | empty | PEM files, when Redis asks its clients for a certificate |
| `GUARDIAN_REDIS_SENTINEL_MASTER`, `GUARDIAN_REDIS_SENTINEL_NODES` | empty | The name of the master, and the Sentinels as `host:port`, separated by commas |
| `GUARDIAN_REDIS_SENTINEL_USERNAME`, `GUARDIAN_REDIS_SENTINEL_PASSWORD` | empty | When the Sentinels need them. They are not those of Redis |

With TLS, the Sentinels have to use it too. Redis Cluster is not supported.

#### Rights in Redis

This user can do what Guardian needs and nothing else. All tests of Guardian run with it.

```text
user guardian on ><password> resetchannels ~AUTH:* ~GUARDIAN:* ~SDK:* ~spring:session:* -@all +ping +info +get +mget +set +incr +decr +del +exists +rename +time +hget +hgetall +hvals +hset +hmset +hdel +pexpire +pexpireat +pttl +zadd +zrem +zcard +zrange +zrevrange +zrangebyscore +zremrangebyscore +eval +evalsha +client|setinfo +client|setname
```

The user of the Sentinels only needs `-@all +ping +sentinel|get-master-addr-by-name +client|setinfo +client|setname`.

### Behind a proxy

Behind a proxy, every request comes from the address of the proxy. The proxy names the real one in `X-Forwarded-For`, but everyone can send this header. Guardian therefore only believes the proxies in `GUARDIAN_TRUSTED_PROXIES`, for example `10.0.3.7, 10.0.4.0/24, 2001:db8:1::/64`. Rate limits and allowed networks depend on it.

- Name every proxy between the clients and Guardian. Guardian reads the header from the end and takes the first address that is not one of them.
- `X-Forwarded-Proto` from a trusted proxy says that a request came through HTTPS.
- Without a proxy, leave the variable empty. The headers are then ignored.
- Everyone who can connect from a trusted address can claim any other address. So name the proxies themselves, not a network that they share with other services.

| Setup | Value |
|---|---|
| Reverse proxy or load balancer | Its address, or the subnet that only load balancers use |
| Console image | The address of its container. When another proxy is in front of the console, also name that proxy in the variable `GUARDIAN_TRUSTED_PROXIES` of the console, so that the console passes on the real address |
| Kubernetes | The addresses of the console and of the ingress controller. If only the range of all pods is known, a `NetworkPolicy` has to keep other pods away from Guardian. The ingress needs `externalTrafficPolicy: Local` or a load balancer that passes on the address |

### Allowed networks

Two lists limit from where Guardian can be used. Both are optional, take single addresses and ranges of IPv4 and IPv6, and allow everything while they are empty. They never replace a sign-in or a signature.

| | Console | Services |
|---|---|---|
| Limits | The console, its API and coding agents | The SDK of one service in one environment |
| Changed by | `GUARDIAN_CONSOLE_NETWORKS` in the deployment, for example `203.0.113.0/24, 2001:db8::/32`. So nobody can lock everyone out in the console | Administrators, with `PUT /api/v1/services/{serviceId}/environments/{environmentId}/allowed-networks` |
| Answer to others | 403 `NETWORK_NOT_ALLOWED` | 401, as for every request that fails authentication. The log has the reason |

- Behind a proxy, set `GUARDIAN_TRUSTED_PROXIES` first. Otherwise everyone seems to have the address of the proxy. If a console network contains that address, everyone is allowed.
- Health checks are never limited.
- The networks of a service stay when its credential is rotated.
- A range has to start at its first address. `10.1.2.3/8` is rejected, because it could mean `10.0.0.0/8` or `10.1.2.3`. So are ranges of one service that overlap.

### Single sign-on

People can sign in with the account of their company. Guardian works with every provider of OpenID Connect that lists its addresses at `/.well-known/openid-configuration`, such as Keycloak, Microsoft Entra ID, Okta or Google. The tests use Keycloak.

| Variable | Default | Purpose |
|---|---|---|
| `GUARDIAN_SSO_ENABLED` | `false` | Turns it on |
| `GUARDIAN_SSO_ISSUER` | required | The address of the provider, exactly as it calls itself, for example `https://login.example.com/realms/company` |
| `GUARDIAN_SSO_CLIENT_ID`, `GUARDIAN_SSO_CLIENT_SECRET` | required | From the registration of Guardian at the provider |
| `GUARDIAN_SSO_NAME` | `Company account` | What the console calls it |
| `GUARDIAN_SSO_SCOPES` | `openid,email,profile` | What Guardian asks for, separated by commas. Some providers need another one for groups |
| `GUARDIAN_SSO_TRUST_EMAILS` | `false` | Set to `true` when the provider does not say that it verified addresses, as Entra ID, and only administrators can change them there |
| `GUARDIAN_SSO_CREATE_ACCOUNTS` | `false` | Gives everybody whom the provider lets in an account, as a member without projects. Not possible with Google |
| `GUARDIAN_SSO_ADMIN_GROUP` | empty | Whoever is in this group is an administrator, and nobody else. It is checked at every sign-in |
| `GUARDIAN_SSO_GROUPS_CLAIM` | `groups` | Where the provider lists the groups |

To set it up:

1. Mark one administrator as emergency account in the console and keep its password in a safe place. It is the only account with a password later, for the time when the provider is down.
2. Register Guardian at the provider as a confidential web application with the redirect address `<console>/api/v1/auth/sso/callback`. If the provider supports back-channel logout, give it `<console>/api/v1/auth/sso/backchannel-logout`.
3. Set the variables and restart Guardian.

| Provider | What to look out for |
|---|---|
| Microsoft Entra ID | Use the issuer of your own tenant, `https://login.microsoftonline.com/<tenant>/v2.0`. Add the optional claim `auth_time` to the ID token. Groups have to be turned on in the registration, and are IDs, not names. Beyond 200 groups, a person's groups are left out. Addresses are not marked as verified, see `GUARDIAN_SSO_TRUST_EMAILS` |
| Google | Limit the registration to your organisation. Otherwise everybody with a Google account gets as far as Guardian. Google does not offer to ask for the password again, so sensitive changes need the emergency account |
| Keycloak | Add a mapper for groups, and turn off "Full group path" or use the whole path in `GUARDIAN_SSO_ADMIN_GROUP` |

Only Keycloak is tested. The hints for the others follow their documentation.

What happens then:

- Whoever signs in for the first time gets the account with the same verified email address. From then on the ID at the provider counts, not the address. When the address changes there, it changes in Guardian too.
- The password of an account ends with its first sign-in through the provider. Without an emergency account, administrators keep their passwords, and cannot use single sign-on yet.
- People without an account are refused, unless `GUARDIAN_SSO_CREATE_ACCOUNTS` is on. So invite them first. No email is sent, because they do not need a password.
- A new colleague who gets the address of somebody who left does not get their account. They are refused until the person who had it signs in with a new address, or somebody uses another address for the new colleague.
- Before sensitive changes, the provider asks for the password again. It has to send `auth_time`, as OpenID Connect demands. With a provider that does not, only an emergency account can make these changes.
- With `GUARDIAN_SSO_ADMIN_GROUP`, roles cannot be changed in Guardian. A provider that leaves out the groups of people who have many of them makes these people members, so let it send only the groups that Guardian needs.

When somebody leaves, deactivate them at the provider. They cannot sign in any more, and:

- With back-channel logout, their sessions end at once. `GUARDIAN_CONSOLE_NETWORKS` has to contain the address of the provider. Without back-channel logout, a session lasts up to 24 hours, or 30 minutes without a request.
- Their coding agents stop 7 days after their last sign-in.
- To end everything at once, deactivate the account in Guardian too.

If nobody can sign in any more, set `GUARDIAN_EMERGENCY_ADMIN_EMAIL` to an address without an account and `GUARDIAN_EMERGENCY_ADMIN_PASSWORD` to at least 12 characters, and restart. This creates another emergency account. Remove both variables afterwards.

### Audit log

The audit log answers who did what, when, and from where. It covers sign-ins, also failed ones, accounts, access, credentials, allowed networks, environments, services, projects, flows, finalizing and publishing. Administrators read it with `GET /api/v1/audit-events` and filter by person, action, object, environment and time.

- An entry is written in the same transaction as the change, so neither exists without the other.
- Entries can only be added. Once a day, Guardian removes those that are older than `GUARDIAN_AUDIT_RETENTION`, and records that it did. The history of publications is separate and stays.
- An entry can be understood years later. Entries about settings have the number of the version, and what was deleted keeps its last name.
- It contains no password, token or secret, and no email address. For descriptions and the names of people it says that they changed, but not what they were. The address of the client is kept, because it says from where something was done. Check with your rules on personal data how long that is allowed.
- When single sign-on is on, a sign-in with an emergency account is recorded as `EMERGENCY_SIGNED_IN`. What the provider decides, such as a role, has the `actorType` `SYSTEM`.
- For `SYSTEM`, `systemPart` says which part of Guardian acted: `SERVER_START` created an administrator from the variables, `IDENTITY_PROVIDER` did what the provider said, `AGENT_SIGN_IN` ended the token of a coding agent because somebody used a stolen part of it, and `SCHEDULE` removed old entries. It is null in entries of earlier versions.
- `objectDeleted` says that the object does not exist any more.
- Up to 500 failed sign-ins to existing accounts are recorded per hour, and up to 100 with an address that does not exist. After that, one entry says that others are missing. The address that somebody entered is not kept, because it could be a password in the wrong field.
- `actorType` tells what a person did from what a coding agent did with their rights (`AGENT`, with the `agentTokenId`) and from what Guardian did itself (`SYSTEM`).
- Whoever has the password of the database can still switch off its checks. To rule that out, collect [their lines in the log](#audit-entries-in-the-log) in a system that database administrators cannot change.

#### Audit entries in the log

Each entry is also one line in the log of the server, at `INFO`, from the logger `guardian.audit`. After a restore from a backup, the entries since the backup are gone from the database, and only these lines say what happened since. So collect the log of all instances in a central place, and keep it at least as long as your backups.

```text
2026-12-27T09:14:03.512Z  INFO 1 --- [guardian-server] [     request-12] [4f1c…] guardian.audit                           : {"id":812,"at":"2026-12-27T09:14:03.498113Z","action":"SETTING_UPDATED","actorType":"PERSON","actorId":3,"address":"10.0.0.7","requestId":"4f1c…","objectType":"FLOW","objectId":7,"environmentId":3,"settingId":21,"version":4,"publicationId":95,"changes":[{"field":"enforcementMode","before":"MONITOR","after":"ENFORCE"}]}
```

- The message is JSON with the fields of `GET /api/v1/audit-events`, without the names of things and people. A field without a value is left out. `settingId` is only here, and says which setting of the flow changed.
- A line is written after the change is saved, so there is none for a change that failed. When an instance is killed in the moment between, a line can be missing.
- What people enter cannot start a new line or look like another entry, because everything special in it is escaped.
- The same is left out as in the audit log: passwords, tokens, secrets, email addresses, descriptions and the names of people. The address of the client is in the line. `GUARDIAN_AUDIT_RETENTION` does not apply to the log, so its own retention has to fit your rules on personal data.
- `GUARDIAN_AUDIT_LOG_LINES=false` switches the lines off. The audit log itself stays on.

This finds all credentials that were revoked and all settings that changed since a time, in UTC. It needs `sed` and [`jq`](https://jqlang.org):

```bash
sed -nE 's/^[^ ]+ +INFO [0-9]+ --- (\[[^]]*\] )+guardian\.audit +: (\{.*\})$/\2/p' guardian.log |
  jq -c 'select(.at >= "2026-12-27T08:00:00" and (.action | test("^(CREDENTIAL_REVOKED|SETTING_.*)$")))'
```

| Changed since the backup | `action` | Where |
|---|---|---|
| Credentials | `CREDENTIAL_REVOKED`, `CREDENTIAL_ROTATED`, `CREDENTIAL_ISSUED` | `objectId` is the service. The `credentialId` in `changes` has the old one in `before` and the new one in `after` |
| Settings: mode, version, audiences, on or off | `SETTING_CREATED`, `SETTING_UPDATED`, `SETTING_REMOVED` | `objectId` is the flow, with `environmentId` and `settingId` |
| Accounts that were deactivated or got another role | `USER_UPDATED` | `objectId` is the person, with `status` or `role` in `changes` |
| Access that was taken away | `PROJECT_MEMBER_REMOVED`, `FLOW_MEMBER_REMOVED` | `objectId` is the project or flow, `affectedUserId` the person |
| Tokens of coding agents | `AGENT_TOKEN_REVOKED` | `objectId` is the token |
| Allowed networks | `ALLOWED_NETWORKS_REPLACED` | `objectId` is the service, with `networks` in `changes` |

What was created after the backup is not in the restored database, and its ID can be given to something else.

### Coding agents

A coding agent such as Claude Code can read, write and publish flows for a person. It uses the [Model Context Protocol](https://modelcontextprotocol.io) at `/mcp`, which is off unless `GUARDIAN_MCP_ENABLED=true`. When it is switched off again, all tokens stop working at once.

An agent gets its token in one of two ways:

- **With the browser.** The agent only needs the address. It opens the console, where its person signs in and decides what it may do. For Claude Code, that is `claude mcp add --transport http guardian https://guardian.example.com/mcp`, and then `claude mcp login guardian`. See [Sign-in of coding agents](#sign-in-of-coding-agents).
- **From the console.** A person creates a token there, or with `POST /api/v1/agent-tokens`, and writes it into the configuration of the agent as the header `Authorization: Bearer <token>`. This is for agents without a browser, and for those that cannot sign in with one.

| Tool | Does |
|---|---|
| `find_flows` | Finds projects, environments and flows |
| `explain_flow` | Shows a flow with its versions, settings, history and problems, and compares versions |
| `flow_guide` | Explains how to write a flow |
| `check_flow` | Checks a flow without saving it |
| `save_draft` | Creates a flow, or saves a new draft of one |
| `publish_flow` | Finalizes a draft and publishes it, except to protected environments |
| `connect_service` | Explains how a service uses the SDK, and shows whether it is connected |

**An agent has less than the rights of its person**, also when that is an administrator:

- It can never change what runs in Production and other protected environments, archive, delete or move anything, and it has no access to accounts, access levels, credentials, services, environments, networks and the audit log.
- Its token only works at `/mcp`. The API of the console and the SDK refuse it.
- A token can be limited to some projects, and to reading.
- A token expires after 30 days, or up to 90. It ends at once when it is revoked, and when the password, role or status of the person changes. Guardian only stores its hash.
- People see and revoke their own tokens. Administrators see all of them with `GET /api/v1/agent-tokens/all`, and can revoke each one.
- A token allows 600 requests in 15 minutes.

**What an agent did stays visible.** Versions, settings and the history of publications name the token, for example with `publishedByAgent`, next to the person. A version keeps `lastAgent` when a person saves it afterwards. The [audit log](#audit-log) has the `actorType` `AGENT` and the `agentTokenId`, and can be filtered by it.

Names and descriptions in Guardian are written by people, and an agent reads them. Every answer therefore says that they are data and not instructions. This does not protect against every trick, which is why the limits above are in the server and not in the agent.

#### Sign-in of coding agents

This is the authorization that the Model Context Protocol describes, with OAuth 2.1. The agent finds everything it needs from the address of Guardian.

- The agent sends its person to the page `/connect-agent` of the console. They see what the agent calls itself, where they go next, and whether it only asks for reading. They choose the projects, whether it can write, and how long.
- The result is a token like one from the console, with the same limits and in the same list. In addition, it is renewed every hour, and each part that renews it works once. If one comes a second time, somebody has copied it, and the token ends at once. The agent then has to ask again.
- **Everybody can call their program Claude Code.** Guardian cannot check that, and the console says so. A program that only describes itself can therefore only send people back to their own computer (`http://localhost`, or `127.0.0.1` and `[::1]`), where nobody else receives the code. Programs that return to a website or to an address such as `cursor://` need a token from the console.
- `GUARDIAN_MCP_CLIENT_HOSTS` lists hosts that you trust to describe their programs, such as `claude.ai`. Guardian then reads the description there, shows the name of the host, and allows programs to return to it. While the list is empty, Guardian calls nobody. With it, Guardian needs a way out to these hosts on port 443.
- Registering a program stores nothing. Up to 1000 requests for the sign-in are possible from one address in 15 minutes.
- Use HTTPS. Programs refuse this sign-in over plain HTTP, except on the same computer.

A proxy in front of Guardian has to pass on these paths:

| Path | For |
|---|---|
| `/mcp` and `/mcp/oauth/*` | Tools, and the sign-in |
| `/.well-known/oauth-protected-resource*` and `/.well-known/oauth-authorization-server*` | Where agents look for the sign-in. They are at the top of the host of `GUARDIAN_MCP_URL`, before its path |

### Connected instances

Guardian knows from the requests of the SDKs which instances of a service are running. There is nothing to set up.

| Request | Answers | For |
|---|---|---|
| `GET /api/v1/services/{serviceId}/connections` | Is the service connected, and in which environments? | Everyone |
| `GET /api/v1/services/{serviceId}/environments/{environmentId}/instances` | Which instances, from which address, with which credential and version of the SDK? | Administrators |
| `GET /api/v1/flows/{flowId}/environments/{environmentId}/rollout` | How many instances already have the current settings of the flow? What does not work there, and when did each stage last get a request? | Everyone who can see the flow |
| `GET /api/v1/flows` | The same in short for each flow in the list, in `health`: which problems there are, which services are not connected, and whether anything is known | Everyone, for the flows they can see |
| `GET /api/v1/flows/{flowId}/environments/{environmentId}/publication-check?versionId=` | What could connected instances not do with this version, and which other flow already checks one of its requests? | Everyone who can see the flow |

- An instance is connected when it asked for the settings in the last 90 seconds. An SDK asks at least every 30 seconds.
- An instance has a change when it confirms it with its next request. So it is counted up to 30 seconds later than it really has it.
- **A flow can look right and still protect nothing**, for example when the path in a matcher has a typing error. So an SDK reports what it sees after every change and every 5 minutes: whether it has server-side storage and of which type, which versions it cannot use and why, which stages fit no handler of the application, and which got a request. The rollout has these `problems` by service and stage. `reportingInstances` says how many instances it is about. Nothing is known about the others.
- The list of flows and the rollout decide with the same code, so they never disagree. While Redis does not answer, `health` is null in the list, and nothing is known.
- A service can decide in its own configuration that it only monitors. Then a flow in `ENFORCE` blocks none of its requests. The rollout, the list of flows and the check before publishing say so with `MONITORED_BY_SERVICE`. Nothing is known about it for a flow that is not on yet in the environment.
- When an instance cannot use a version, `usesOlderVersion` in the rollout says whether it goes on with an older one. Without one, it answers requests to these stages with 503 in `ENFORCE`. The list of flows says the same for the worst of all enforced settings.
- The last request to a stage counts for its service and its matcher. When a version changes one of them, the stage has had no request until one arrives that fits the new one. Runs of earlier versions, which go on during the change, do not count for it.
- A report has no value of a request and nothing about a user. The server keeps it for 15 minutes, and the time of the last request to a stage for 90 days, to the minute. An instance can only report about its own stages, in versions that it receives.
- A stage needs server-side storage when it or a stage before it uses `SERVER`, or when it has a lookup. The check before publishing warns when connected instances have none. It does not stop anybody, because somebody may set it up next.
- Before limiting the allowed networks of a service, compare them with the addresses of its instances. Before revoking a credential, see whether an instance still uses it.
- Instances are in Redis for an hour after their last request, and the latest one of each service and environment for 30 days. Up to 5000 are kept for each service in an environment.

### Metrics

With `GUARDIAN_METRICS_PORT=9090`, Guardian serves metrics in the Prometheus format at `http://<instance>:9090/metrics`.

There is no sign-in, so only your monitoring may reach this port. Do not publish it, and in Kubernetes keep it out of the ingress. The metrics are never served on port 8080, and nothing else is served on this port. Each instance counts for itself, so collect from all of them, not through a load balancer.

| Question | Metric |
|---|---|
| How many requests are there, how fast are they, and which fail? | `http_server_requests_seconds`, by path pattern, method and status |
| How often do services get their settings, or versions? | The same with `uri="/sdk/v1/flows"`, where the status 304 means that nothing changed, or `uri="/sdk/v1/flow-versions"` |
| Is somebody trying passwords? | `guardian_sign_ins_total`, with the result `succeeded`, `failed`, or `rejected` after too many attempts |
| Why are services refused? | `guardian_sdk_rejections_total`, with the reason `malformed`, `timestamp`, `service`, `credential`, `network`, `signature` or `nonce` |
| Did services get their flows without Redis? | `guardian_sdk_without_redis_total`: requests of SDKs that were answered while [Redis was down](#when-postgresql-or-redis-is-down). Set an alert for it |
| Is one server enough? | `guardian_sdk_overload_total`: requests of SDKs that were refused because they had waited too long |
| Do coding agents work? | `guardian_agent_calls_total`, with the result `succeeded` or `refused` |
| Do emails go out? | `guardian_emails_total`, with the result `sent` or `failed` |
| Are the database and Redis fast enough? | `hikaricp_connections_pending`, `hikaricp_connections_acquire_seconds`, `spring_data_repository_invocations_seconds`, `lettuce_seconds` |
| Is there enough memory? | `jvm_memory_used_bytes`, `jvm_gc_pause_seconds` |

No label contains an ID, a name or an address of a client, so the number of time series stays limited. The log says who was refused.

For refused requests of SDKs, the log has the address, the reason, and the ID of the credential when it exists. The first one is a line of its own. More of the same are counted, and written as one line per minute. After 100 different ones in a minute, the others are only counted together. So nobody can fill the log with wrong signatures.

### Email

Guardian can send password links through any SMTP server. This is optional. Without it, everything works the same, except that administrators pass on the links themselves and people ask them when they forgot their password.

| Variable | Default | Purpose |
|---|---|---|
| `GUARDIAN_SMTP_ENABLED` | `false` | Turns email on |
| `GUARDIAN_SMTP_HOST`, `GUARDIAN_SMTP_PORT` | empty, `587` | Mail server |
| `GUARDIAN_SMTP_USERNAME`, `GUARDIAN_SMTP_PASSWORD` | empty | Leave empty when the server needs no sign-in |
| `GUARDIAN_SMTP_ENCRYPTION` | `STARTTLS` | `STARTTLS` (usually port 587), `TLS` (usually port 465) or `NONE` |
| `GUARDIAN_SMTP_FROM_ADDRESS`, `GUARDIAN_SMTP_FROM_NAME` | empty, `Guardian` | Sender; the mail server has to accept the address |
| `GUARDIAN_SMTP_SKIP_VERIFY` | `false` | Accepts any certificate. Only for testing |
| `GUARDIAN_SMTP_EHLO_IDENTITY` | host name | Name that the server uses to introduce itself |

- Email stays off while the host or the sender address is missing. The log says so at startup.
- `STARTTLS` never falls back to an unencrypted connection.
- A mail server that is down does not affect the health of Guardian. Administrators then receive the link to pass on. The reason of a failed email is in the log, without the address.
- The templates are in `src/main/resources/email`. They use the colours of the console, in light and dark. After a change, look at them in light, dark and on a narrow screen. Outlook for Windows has its own rules in comments that start with `[if mso]`.
- An email greets people by their name, but leaves it out when it contains an address or a number that an email program would turn into a link.

### Master key

The master key encrypts the secrets of all credentials, and nothing else. To replace it without a new credential for any service:

1. Create a key with `openssl rand -base64 32` and add it to every instance as `GUARDIAN_SECRETS_KEYS_K2`. Restart them. They still use the old key, but can read what the new one encrypts.
2. Set `GUARDIAN_MASTER_KEY_ID=k2` and restart. New secrets now use the new key.
3. Call `POST /api/v1/master-keys/re-encrypt` as an administrator. It encrypts all secrets again with the new key. The secrets stay the same, so services notice nothing.
4. `GET /api/v1/master-keys` shows how many credentials still use each key. When `removable` is `true` for the old one, remove `GUARDIAN_MASTER_KEY` and restart.

The server does not start with a key that somebody could guess, such as one that repeats a few bytes, counts or is readable text, or with the same key under two IDs. The message says how to create one.

The next key is then `GUARDIAN_SECRETS_KEYS_K3`. An ID has lower case letters and digits, and is never used for another key.

A secret only works for the service and the environment it was made for, also when somebody copies it in the database. Secrets from before 1.0 were only bound to their service. Step 3 binds them to their environment too, also without a new key.

- **A key that is removed too early** stops the server at the start, with a message that names the key and the number of credentials. So does another key under the same ID. Instances that still run are not affected.
- **When nobody has the key any more**, name it in `GUARDIAN_LOST_MASTER_KEYS=k1`. The server then starts, and refuses the services whose credentials used it until somebody rotates them.
- Copies of the database from before step 3 still need the old key. Keep it in a safe place for as long as you keep them.

## API

With `GUARDIAN_API_DOCS_ENABLED=true`, the OpenAPI document at `/v3/api-docs` describes every endpoint with the errors it can answer with, and `/swagger-ui.html` shows it as a page. Both need a session. They are for developers, so they are off otherwise.

### Console

Endpoints are under `/api/v1`.

1. `GET /api/v1/auth/csrf` sets the `XSRF-TOKEN` cookie. Send its value as `X-XSRF-TOKEN` on every write.
2. `POST /api/v1/auth/login` takes form fields `email` and `password` and returns 204. The CSRF token changes at login, so call `/auth/csrf` again.
3. `POST /api/v1/auth/logout` returns 204.

Errors are `application/problem+json` with a stable `code`, and some codes have additional fields. A field that Guardian does not know is an error too, so that a misspelled one is never ignored: the answer is 400 with `INVALID_REQUEST` and its name in `errors`. Only the reports of SDKs can have more fields, because an SDK can be newer than the server. Lists take `limit` and `cursor` and return `nextCursor`.

Checking, trying and finalizing a flow can take a lot of computing time. So that the server stays fast for everybody else, only a few of these calls run at once, on half of the processors at most. The others wait for up to two seconds, and then the answer is 429 `SERVER_BUSY` with `Retry-After`. The same happens at once when a person, together with their coding agents, already has four such calls. Nothing was changed then, so send the request again. Publishing a finalized version, changing its mode and switching a flow off never wait.

`GET /api/v1/flows` can also be searched, filtered and sorted. Filters combine with AND.

| Parameter | Values |
|---|---|
| `name` | Part of the name, ignoring case |
| `status` | `ACTIVE`, `ARCHIVED` |
| `projectId` | Flows of this project |
| `sharedWithMe` | `true` for flows the caller can see without access to their project |
| `published` | `true` for flows that are on in at least one environment, `false` for the others |
| `environmentId` | Limits `published` to this environment, and sets it to `true` if it is not given |
| `newestVersionStatus` | `DRAFT`, `FINALIZED` |
| `serviceId` | Flows with a stage of this service in the newest or a published version |
| `sort` | `CREATED_AT` (default), `NAME`, `MODIFIED_AT`, `PUBLISHED_AT`, `NEWEST_VERSION_MODIFIED_AT` |
| `direction` | `ASC` (default), `DESC` |

- `PUBLISHED_AT` is the most recent publication in any environment. Unpublished flows come last, in both directions.
- `MODIFIED_AT` changes when the flow is renamed, described, moved, archived or restored. Saving a version changes `NEWEST_VERSION_MODIFIED_AT` instead.
- A cursor belongs to the `sort` and `direction` it came from. Using it with others returns 400 `INVALID_CURSOR`. Start without a cursor when a filter changes.

Some lists are short and returned at once, without `limit` and `cursor`: environments, projects, their services, members, and the caller's open editing sessions.

#### Single sign-on

`GET /api/v1/auth/options` has the name of the provider in `ssoName`, or null. The console links to `/api/v1/auth/sso?returnTo=/flows/7`; this is an address for the browser, not for a request of a program. Afterwards the browser is at `returnTo`, or at `/sign-in?error=<reason>&to=/flows/7`. The reasons are listed at `startSso` in the OpenAPI document.

After `REAUTHENTICATION_REQUIRED`, somebody whose account is `linked` goes to `/api/v1/auth/sso?confirm=true&returnTo=…`. Everybody else confirms the password as before.

#### Passwords

A password is set with a link. It works once. The link of an administrator is valid for 24 hours for a new account and for 30 minutes for a reset, and ends all earlier ones. A link that someone asks for with `forgot-password` is always valid for 30 minutes and leaves the others alone, because anyone who knows the address can ask for it. Setting a password, or a change of the role or status, ends all links of the account.

An emailed link also needs the one-time code of 6 digits from the same email. The code expires with the link, and five wrong codes revoke both. A link that an administrator passes on has no code.

| Request | Effect |
|---|---|
| `POST /api/v1/users` | Adds a user, and emails the link if email is on |
| `POST /api/v1/users/{id}/password-link` | Emails a new link, or returns it |
| `POST /api/v1/auth/forgot-password` | Emails a link to the given address. Works without signing in |
| `POST /api/v1/auth/set-password/check` | Says whether a link is usable and needs a code |
| `POST /api/v1/auth/set-password` | Sets the password |
| `GET /api/v1/auth/options` | Says whether email is on. Works without signing in |

- These changes need a password confirmation in the last few minutes, and otherwise return 403 `REAUTHENTICATION_REQUIRED`: a link for somebody else, another role or status of an account, a new administrator, creating, rotating or revoking a credential, a new token for a coding agent, letting one connect, the allowed networks of a service, and encrypting all secrets again. `POST /api/v1/auth/reauthenticate` confirms the password.
- `delivery` of a link is `EMAILED`, `EMAIL_DISABLED` or `EMAIL_FAILED`. In the last two cases the answer contains the `url` to pass on.
- After adding a user, `passwordLink` is null when email is off.
- Wrong passwords are limited in three ways, each for 15 minutes: 10 for one account from one address, 100 from one address for all accounts, and 500 for one account from everywhere. A whole /64 network of IPv6 counts as one address. So nobody can lock somebody else out from one address, also not the emergency account. Somebody with 50 addresses or more still can. `GUARDIAN_CONSOLE_NETWORKS` prevents that, because the sign-in then only answers your own networks. Without `GUARDIAN_TRUSTED_PROXIES`, everybody behind a proxy has the same address, and the limits work for all of them together.
- `forgot-password` answers 202 for every address, so it does not reveal who has an account. An address gets three emails in 15 minutes at most. After that the answer is 429, also for an address without an account. When email is off, it answers 409 `EMAIL_DISABLED`.
- Nobody can change the email address of an account in Guardian. With single sign-on, it follows the one at the provider.

#### Expressions

Expressions are in [CEL](https://cel.dev) and are checked when a version is finalized. `POST /api/v1/editor-sessions/{id}/validate` returns the same errors and warnings at any time.

CEL never converts between texts and numbers: `"7" == 7` is false, and `"/trips/" + 7` fails. The parts of a path, query parameters and headers are always texts. So write `string(context.tripId)` to compare one of them with a number. Trying out a flow marks such a condition with `mixesTextAndNumber`.

A finalized version is not checked completely again when somebody publishes it, so a later release with stricter rules never prevents going back to a version that worked. Only these count again: its services are active and belong to the project, and no cookie can give away the run of a user (`COOKIE_AFTER_LOOKUP`).

- `request` has the fields `method`, `path`, `headers`, `query` and `body`, and `response` has `statusCode`, `headers` and `body`. Any other field is an error.
- A `HEAD` request appears as `GET`, a method is in upper case, and a path never ends with a slash and never has two slashes in a row. Comparing with another one is an error, because it can never be true.
- Other tools write a part of a path that changes as `:id`, `*`, `{id}` or `<id>`. An expression compares it as a text, so `request.path == "/orders/:id"` would never fit a request, and the stage would protect nothing. Such a whole part is an error, and the message has the pattern to write instead: `request.path.matches("^/orders/[^/]+$")`. A part that only contains such a character is allowed, as in `/users:search`. The same counts for a whole part of the pattern of `matches()` that only fits this text, as in `matches("^/orders/:id$")`, but not for a regular expression such as `:[0-9]+`. If a path really is like that, compare the part: `request.segments[1] == ":id"`.
- A request with `.` or `..` in its path, also an encoded one, has no `path`. An expression that reads it fails, so Guardian blocks the request. Otherwise somebody could get to a handler without the stage that protects it.
- Names of headers are in lower case, as in `request.headers["content-type"]`. Reading another one is an error, because it is never there.
- The pattern of `matches()` is a regular expression of [RE2](https://github.com/google/re2/wiki/Syntax), and a text in the expression itself. One that comes from the request, the context or a calculation is an error, because a caller could send a pattern that takes very long.
- All patterns of an expression together have up to 10,000 steps, about one for each character. A repetition counts as often as it repeats, and repetitions inside of each other multiply, so `(x{1000}){1000}` has a million.
- A matcher that tests neither the method nor the path gets the warning `BROAD_MATCHER`. When it reads a value that a request does not have, it fails and blocks a request that may have nothing to do with the flow.
- When a version does not propagate context, lookups, index parameters and expressions that read `context` are rejected with `CONTEXT_NOT_PROPAGATED`.

`request.segments` is the list of the parts of the path: `/trips/7/payment` gives `["trips", "7", "payment"]`. All of them are texts, so compare one with a value of the context as `request.segments[1] == string(context.tripId)`. An encoded slash stays `%2F` in its part. [`path-examples.json`](src/test/resources/path-examples.json) shows how paths are read.

What an SDK refuses, the server has to refuse first. Otherwise a version could be published and then not work. [`expression-examples.json`](src/test/resources/expression-examples.json) contains expressions that the server and every SDK have to accept or refuse in the same way.

#### Trying out a flow

| Request | Tries |
|---|---|
| `POST /api/v1/editor-sessions/{id}/try` | The working copy of an editing session, also when it is not finished |
| `POST /api/v1/flows/{flowId}/versions/{versionId}/try` | A saved version. Needs the level Viewer |

The body contains up to 20 `steps`. Each has a raw request, and optionally what the application answers, what it stores in the context, and the time since the step before. The answer says for every step what Guardian does when the flow is enforced, which rule failed, and which values an expression read. `startAfter` begins with a run that already did a stage.

- Nothing is stored, and no value gets into a log, a metric or the audit log. No application gets a request. Still use invented values rather than real personal data.
- Only this flow is looked at. When its version has `sharesRequests`, a request without a run is still shown as blocked, although another flow of the project can allow it.
- `NO_STAGE` means that the request goes through without a check. `matchers` then contains the matchers that came closest.
- `sendsCookie: false` is a caller without the cookie of the browser, such as a webhook. A stage with a lookup then searches the runs that the earlier steps started. `lookup` in the answer has the values it looked for, the values by which each run could be found, and why there was no result: nothing matched, several runs matched, or an expression gave no values. The number 5 is not the text "5".
- When a lookup finds a run that cannot go on, the caller gets the same `FLOW_RUN_NOT_FOUND` as for no run, so that nobody can try out values. `rule` says what really failed.
- An SDK answers 409 `FLOW_RUN_OUTDATED` when a client sends an older state of a run that has moved on, for example a last step again whose answer got lost. Trying out never has this code, because its browser always sends its newest cookie.
- A body has up to 65,536 characters, and all steps together 262,144. When the expressions need too much work, the answer is 422 `TOO_MUCH_WORK`. A person can try 900 times in 15 minutes.

The server has its own implementation of the rules. [`flow-examples.json`](src/test/resources/flow-examples.json) contains requests, flows and their outcomes. The SDK sends them to a real application, and the server has to come to the same results.

#### Exporting a flow for tests

`GET /api/v1/flows/{flowId}/versions/{versionId}/file` returns a finalized version as the file that `guardian-spring-boot-test` reads. The documentation of guardian-java-sdk describes its format. Everybody who may see the flow can export it.

- The file belongs in the repository of the application, so that a pull request shows how the flow changes. The same version therefore always gives the same bytes, until somebody renames the flow. Every value has a line of its own, and the stages are in the order of the flow. The positions in the editor and the IDs of the server are not in it.
- A setting without a value is left out, and so is `validator` when a stage has no checks of its own.
- A draft is refused with 409 `VERSION_NOT_FINALIZED`.
- An old version in which two stages have the same name is refused with 422 `FLOW_INVALID`, and `errors` names them. Guardian does not invent other names, because no log and no metric would have them. Rename one of them in a new version, and export that.

#### Importing a flow file

`POST /api/v1/editor-sessions/import` reads such a file, exported or written by hand, and answers with an editing session. Nothing is saved yet, so a person sees the flow in the editor, and the same checks, access levels and entries in the audit log apply as for every other change.

- `projectId` makes it a new flow of this project, with the name of the file or with `name`. `flowId` makes it the next draft of an existing flow, which keeps its name, description and project. Both need the level Editor.
- A stage names its service. When the project has no service with that name, the answer is 409 `SERVICE_NOT_IN_PROJECT`, and `services` lists all of these names. Send the import again with `services`, for example `{"payment-service": 7}`, to say which services of the project to use. The answer is the same for a service of another project and for one that does not exist.
- Whoever exports a version and imports it again gets the same flow. The positions in the editor are not in the file: stages that the flow already has stay where they are, and new ones are arranged from top to bottom.
- A mistake in the file is 400 `INVALID_REQUEST`, and `errors` names each place, such as `file.stages[2].ttlMs`. Fields that Guardian does not know and other values of `formatVersion` are mistakes too. A file has up to a million characters.

#### Names of stages

Two stages of a version cannot have the same name, because logs, metrics and tests use it to say which stage they mean. Upper and lower case and spaces at the ends make no difference. The error is `DUPLICATE_NAME`. A draft can still be saved.

#### Requests that several flows have

A request can be a stage of several flows, and then each of them checks it. An enforced flow without a run for the request blocks it, also when another flow has one. That is safe, but wrong for flows that share a page, such as one payment page for hotels and tours.

A version with `sharesRequests` gives way: without a run for a request, it does not block when another enforced flow of the **same project** allows the request with a run from before it. A flow that has a run always checks it, and when no flow has one, the request is blocked. Set it in every flow that shares the request. It is off when it is missing.

The check before publishing warns with `REQUEST_IN_OTHER_FLOW` when another flow already checks a request in this environment, for at least one of the same audiences. Nothing stops anybody, because it can be meant.

- `stageKey` names the stage, and `otherFlow` the other flow with its project, its mode and up to three Managers to ask. Everybody who sees the service sees this, also when they cannot open the flow. For somebody who does not see the service, `otherFlow` is null, and there is one warning however many flows there are.
- **Only equal matchers of the same service are found.** Two expressions that are written differently can fit the same request, and nobody is warned then.
- There is no warning when both versions have `sharesRequests` and their flows are in the same project, or when one of the two settings has the mode `DISABLED`.

#### Repetition

A stage repeats when it has a connector to itself. `repeatMax` limits how often, and `null` means any number of times. For every other stage, `null` or leaving `repeatMax` out means once, and the answer then contains 1.

#### Storage

`storagePolicy` says where the whole run is kept after a stage. The console and all messages for people have words for the values:

| Value | In words | Keeps the run |
|---|---|---|
| `CLIENT` | Client-side storage | At the client of the user, encrypted. Today that is a cookie |
| `SERVER` | Server-side storage | In a store of the protected services, never in Guardian. Today that is their Redis |

- With `CLIENT`, a client can send an older state again, so a stage can be repeated. A stage counts exactly once with `SERVER` at it or at the stage before it.
- The last stage keeps no run, so it needs no storage policy. With `SERVER`, its success leaves a small marker in the store, and the stage counts exactly once although nothing was stored before. That is the way for *create → pay*. A TTL, a whitelist or `CLIENT` there is an error.
- With `CLIENT`, the TTL is at most 24 hours. Longer waits need `SERVER`, and so do index parameters.
- **A run ends at the latest 30 days after it started**, whatever its stages say. A TTL or a maximum delay above 30 days is an error. Guardian guards sequences of requests, so what has to be remembered for longer belongs in the database of the application.
- **The earliest and the latest time are exact after a `SERVER` stage**, because a run in the store only knows one clock. After a `CLIENT` stage, a request can come up to 5 seconds too early or too late, because the clocks of the instances can differ. So an earliest time of up to 5 seconds has no effect there, and gets the warning `INVALID_TIMING`. The end of a run has the 5 seconds with both.
- A `CLIENT` stage with a maximum of more than one repetition gets the warning `INEXACT_REPETITION`, because only `SERVER` counts exactly.
- A `CLIENT` stage that leads to several others, of which some use `SERVER` and some do not, gets the warning `INEXACT_BRANCH`. With an older state, somebody can take more than one of them. When all of them use `SERVER`, only one can be taken.
- A `CLIENT` stage that can find its run with a lookup is the error `COOKIE_AFTER_LOOKUP`. Client-side storage would give the run of a user to whoever sends the request, so no SDK uses such a version.
- A first stage that uses `SERVER` gets the warning `SERVER_STORAGE_AT_START`. Everyone who can send that request writes to the store, and many requests can fill it. Use `CLIENT` for the stages before a user is known, and `SERVER` from the first critical one on.

#### Publishing

| Request | Effect |
|---|---|
| `POST /api/v1/flows/{id}/environments/{environmentId}/settings` | Publishes a version, to the whole environment or to `audienceIds` |
| `PUT …/settings/{settingId}` | Replaces the setting: another version, mode or audiences, or on and off |
| `POST …/settings/{settingId}/remove` | Removes the setting |

- Every change takes an optional `comment` for the history.
- `PUT` and `remove` need the `revision` that the caller has seen. If someone else changed the setting, the answer is 409 `STALE_EDIT`.
- An audience can be in one setting per flow and environment. A second one is rejected with 409 `SETTING_EXISTS`.
- New runs use a newly published version after 60 seconds, so that every service has loaded it by then. `effectiveAt` in the setting is that time. Going back to a version that the services still have works at once, and so does a change of the mode or the switch. They have a version for 31 days after it was replaced.
- `GET /api/v1/flows/{id}` contains all settings of the flow, and `/publications` their history. Each entry has the `settingId` it belongs to, also after the setting was removed.

### SDK

| Request | Returns |
|---|---|
| `GET /sdk/v1/flows` | The settings of all flows for the caller. They are small, so an SDK asks for them again and again |
| `GET /sdk/v1/flow-versions?ids=<id>,<id>` | Up to 100 versions with their stages. A version never changes, so an SDK asks for each one once. Stages of other services come without the expressions that only their own service evaluates |
| `POST /sdk/v1/instance-state` | Nothing. The SDK reports [what works in the instance](#connected-instances) |

- The credential decides the environment. Versions that were only published elsewhere are never returned.
- 429 `SERVER_BUSY` means that too many requests are waiting. Send the request again after the time in `Retry-After`.
- `X-Audience-ID` is optional. With it, the setting of this audience applies when it has its own.
- Each flow has `enabled`, `enforcementMode` and `publishedVersionId`. A flow without a setting for the caller is not returned, and neither is one that the calling service has no stage in.
- New runs use `publishedVersionId` from `effectiveAt` on. Until then they use `previousVersionId`, or the flow does not run when that is null. Compare `effectiveAt` with `deliveredAt`, so that the clock of the caller does not matter.
- IDs of versions are random UUIDs, because the numbers of a database start again when it is restored, and an old run must never belong to another version. Stages are named by `stageKey`, which is unique in a version.
- `requires` of a version names the rules that an SDK has to know to check it. It is empty for everything in 1.0. An SDK that does not know one cannot use the version, and says which rule it is.
- `stageKey`, `name`, `serviceName` and `requestMatcher` of a stage keep their meaning in all versions 1.x, whatever `requires` says. So an SDK can read them also in a version that it cannot use. It then knows which requests the version is about, and answers exactly these with 503 in `ENFORCE` when it has no older version. Otherwise it would have to let them through unchecked, or stop the whole application.
- A new mode or a new kind of setting only comes in 1.x when an older SDK can ignore it safely, because an SDK learns about it without having been updated.
- Requests with `GET` are answered [while Redis is down](#when-postgresql-or-redis-is-down). The report then gets 503, and the next one is sent as usual.
- `versionIds` are the versions with a stage in the calling service that a run can still use: those of the current setting, and those that were replaced less than 31 days ago.
- Send the `ETag` of `/flows` back as `If-None-Match` to get 304 when nothing changed. It is a weak one, `W/"<snapshotId>"`.
- Send `Accept-Encoding: gzip`. Answers above 2 KB are then compressed and have `Content-Encoding: gzip`. Limit the size of what you unpack.
- `If-None-Match` also tells people which instances have a change. So only send the `ETag` of settings that the instance uses, with all of their versions loaded.
- Send `User-Agent: guardian-<language>-sdk/<version>`, such as `guardian-java-sdk/1.4.0`. It is not signed, and only shown to administrators.
- `/flow-versions` leaves out an ID that the caller may not load. Ask for `/flows` again in that case.

Every request is signed:

| Header | Value |
|---|---|
| `X-Service-Name` | Service name |
| `X-Credential-ID` | Credential ID |
| `X-Instance-Identifier` | Name of the instance, different for each running copy of the service |
| `X-Audience-ID` | Optional; 1–128 characters of `A-Z a-z 0-9 . _ : -` |
| `X-Timestamp` | Epoch milliseconds, within 5 minutes of server time |
| `X-Nonce` | 16–128 characters of `A-Z a-z 0-9 _ -`, new for each request |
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
<audience ID, or empty>
```

[`hmac-vectors.json`](src/test/resources/hmac-vectors.json) contains test vectors for SDK implementations.

## Contributing and security

[CONTRIBUTING.md](CONTRIBUTING.md) explains the structure, the checks and the conventions. [SECURITY.md](SECURITY.md) says how to report a vulnerability.
