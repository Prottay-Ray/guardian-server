# Configuration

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
| `GUARDIAN_METRICS_PORT` | off | The port for [metrics](monitoring.md#metrics), for example `9090` |
| `GUARDIAN_AUDIT_RETENTION` | `365d` | How long the [audit log](#audit-log) keeps its entries. More than 30 days |
| `GUARDIAN_AUDIT_LOG_LINES` | `true` | Writes each entry of the audit log [also into the log of the server](#audit-entries-in-the-log) |
| `GUARDIAN_SSO_ENABLED` | `false` | Turns on [single sign-on](#single-sign-on) |
| `GUARDIAN_CONSOLE_NETWORKS` | empty | Limits the console to these addresses and ranges. See [Allowed networks](#allowed-networks) |
| `GUARDIAN_API_DOCS_ENABLED` | `false` | Serves the [description of the API](api.md) |
| `GUARDIAN_MCP_ENABLED` | `false` | Lets [coding agents](coding-agents.md) connect |
| `GUARDIAN_MCP_URL` | `/mcp` below the console | Where coding agents reach Guardian, when that is another address |
| `GUARDIAN_MCP_CLIENT_HOSTS` | empty | Hosts that may describe programs for the [sign-in with the browser](coding-agents.md#sign-in-of-coding-agents), for example `claude.ai` |

## PostgreSQL

Guardian creates and changes its tables itself, so its user needs the right to do that. Since PostgreSQL 15, only the owner of a database has it by default. Give Guardian a database that belongs to its user:

```sql
CREATE DATABASE guardian OWNER guardian;
```

Outside of a private network, let Guardian check the certificate of PostgreSQL. `verify-full` encrypts the connection, and refuses a server with another name or a certificate from somebody else:

```bash
GUARDIAN_DB_URL='jdbc:postgresql://db.example.com:5432/guardian?sslmode=verify-full&sslrootcert=/certificates/ca.pem'
```

- `sslrootcert` is a PEM file with the certificate authority. In a container, mount it, for example with `--volume ./certificates:/certificates:ro`. The user 10001 has to be able to read it.
- For a certificate from a public authority, use `sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory` instead of `sslrootcert`.
- `sslmode=require` only encrypts. Somebody in between could still pretend to be PostgreSQL.

## Redis

Redis keeps sessions, unsaved work, rate limits, and what is known about connected instances. It needs version 7. SDKs get their flows [also without it](deployment.md#when-postgresql-or-redis-is-down).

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

### Rights in Redis

This user can do what Guardian needs and nothing else. All tests of Guardian run with it.

```text
user guardian on ><password> resetchannels ~AUTH:* ~GUARDIAN:* ~SDK:* ~spring:session:* -@all +ping +info +get +mget +set +incr +decr +del +exists +rename +time +hget +hgetall +hvals +hset +hmset +hdel +pexpire +pexpireat +pttl +zadd +zrem +zcard +zrange +zrevrange +zrangebyscore +zremrangebyscore +eval +evalsha +client|setinfo +client|setname
```

The user of the Sentinels only needs `-@all +ping +sentinel|get-master-addr-by-name +client|setinfo +client|setname`.

## Behind a proxy

Behind a proxy, every request comes from the address of the proxy. The proxy names the real one in `X-Forwarded-For`, but everyone can send this header. Guardian therefore only believes the proxies in `GUARDIAN_TRUSTED_PROXIES`, for example `10.0.3.7, 10.0.4.0/24, 2001:db8:1::/64`. Rate limits and allowed networks depend on it.

- Name every proxy between the clients and Guardian. Guardian reads the header from the end and takes the first address that is not one of them.
- `X-Forwarded-Proto` from a trusted proxy says that a request came through HTTPS.
- Without a proxy, leave the variable empty. The headers are then ignored.
- Everyone who can connect from a trusted address can claim any other address. So name the proxies themselves, not a network that they share with other services.

| Setup | Value |
|---|---|
| Reverse proxy or load balancer | Its address, or the subnet that only load balancers use |
| One proxy in front of the console, which also passes on `/sdk` to Guardian directly | The address of the console container and that of the proxy. Give the container a fixed address |
| Console image | The address of its container. When another proxy is in front of the console, also name that proxy in the variable `GUARDIAN_TRUSTED_PROXIES` of the console, so that the console passes on the real address |
| Kubernetes | The addresses of the console and of the ingress controller. If only the range of all pods is known, a `NetworkPolicy` has to keep other pods away from Guardian. The ingress needs `externalTrafficPolicy: Local` or a load balancer that passes on the address |

## Allowed networks

Two lists limit from where Guardian can be used. Both are optional, take single addresses and ranges of IPv4 and IPv6, and allow everything while they are empty. They never replace a sign-in or a signature.

| | Console | Services |
|---|---|---|
| Limits | The console, its API and coding agents | The SDK of one service in one environment |
| Changed by | `GUARDIAN_CONSOLE_NETWORKS` in the deployment, for example `203.0.113.0/24, 2001:db8::/32`. So nobody can lock everyone out in the console | Administrators, in the console or with `PUT /api/v1/services/{serviceId}/environments/{environmentId}/allowed-networks` |
| Answer to others | 403 `NETWORK_NOT_ALLOWED` | 401, as for every request that fails authentication. The log has the reason |

- Behind a proxy, set `GUARDIAN_TRUSTED_PROXIES` first. Otherwise everyone seems to have the address of the proxy. If a console network contains that address, everyone is allowed.
- Health checks are never limited.
- The networks of a service stay when its credential is rotated.
- A range has to start at its first address. `10.1.2.3/8` is rejected, because it could mean `10.0.0.0/8` or `10.1.2.3`. So are ranges of one service that overlap.

## Single sign-on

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

1. Register Guardian at the provider as a confidential web application with the redirect address `<console>/api/v1/auth/sso/callback`. If the provider supports back-channel logout, give it `<console>/api/v1/auth/sso/backchannel-logout`.
2. Set the variables and restart Guardian. Administrators can still sign in with their password.
3. Sign in with the password of an administrator, mark this account as emergency account in the console, and keep its password in a safe place. The console only offers this once single sign-on is on. It is the only account with a password later, for the time when the provider is down. It cannot sign in through the provider, so do not use the address of somebody who wants to.

| Provider | What to look out for |
|---|---|
| Microsoft Entra ID | Use the issuer of your own tenant, `https://login.microsoftonline.com/<tenant>/v2.0`. Add the optional claim `auth_time` to the ID token. Groups have to be turned on in the registration, and are IDs, not names. Beyond 200 groups, a person's groups are left out. Addresses are not marked as verified, see `GUARDIAN_SSO_TRUST_EMAILS` |
| Google | Limit the registration to your organisation. Otherwise everybody with a Google account gets as far as Guardian. Google does not offer to ask for the password again, so sensitive changes need the emergency account |
| Keycloak | Add a mapper for groups, and turn off "Full group path" or use the whole path in `GUARDIAN_SSO_ADMIN_GROUP` |

The certificate of the provider has to come from an authority that Java knows. There is no setting for your own one yet.

Only Keycloak is tested. The hints for the others follow their documentation.

What happens then:

- Whoever signs in for the first time gets the account with the same verified email address. From then on the ID at the provider counts, not the address. When the address changes there, it changes in Guardian too, and administrators cannot change it in Guardian.
- The password of an account ends with its first sign-in through the provider. Without an emergency account, administrators keep their passwords, and cannot use single sign-on yet.
- People without an account are refused, unless `GUARDIAN_SSO_CREATE_ACCOUNTS` is on. So invite them first. No email is sent, because they do not need a password.
- A new colleague who gets the address of somebody who left does not get their account. They are refused until the person who had it signs in with a new address, or somebody uses another address for the new colleague.
- Before sensitive changes, the provider asks for the password again. It has to send `auth_time`, as OpenID Connect demands. With a provider that does not, only an emergency account can make these changes.
- With `GUARDIAN_SSO_ADMIN_GROUP`, roles cannot be changed in Guardian. A provider that leaves out the groups of people who have many of them makes these people members, so let it send only the groups that Guardian needs.

When somebody leaves, deactivate them at the provider. They cannot sign in any more, and:

- With back-channel logout, their sessions end at once. `GUARDIAN_CONSOLE_NETWORKS` has to contain the address of the provider. Without back-channel logout, a session lasts up to 24 hours, or 30 minutes without a request.
- Their coding agents stop 7 days after their last sign-in.
- To end everything at once, deactivate the account in Guardian too.

If nobody can sign in any more, set `GUARDIAN_EMERGENCY_ADMIN_EMAIL` to an address without an account and `GUARDIAN_EMERGENCY_ADMIN_PASSWORD` to at least 12 characters, and restart. This creates another emergency account. Remove both variables afterwards. Otherwise, the next start creates one more when somebody has changed the address of this one.

## Audit log

The audit log answers who did what, when, and from where. It covers sign-ins, also failed ones, accounts, access, credentials, allowed networks, environments, services, projects, flows, finalizing and publishing. Administrators read it with `GET /api/v1/audit-events` and filter by person, action, object, environment and time. They can also [let a coding agent read it](coding-agents.md#reading-the-audit-log).

- An entry is written in the same transaction as the change, so neither exists without the other.
- Entries can only be added. Once a day, Guardian removes those that are older than `GUARDIAN_AUDIT_RETENTION`, and records that it did. The history of publications is separate and stays.
- An entry can be understood years later. Entries about settings have the number of the version, and what was deleted keeps its last name.
- It contains no password, token or secret, and no email address. For descriptions and the names of people it says that they changed, but not what they were. The address of the client is kept, because it says from where something was done. Check with your rules on personal data how long that is allowed.
- When single sign-on is on, a sign-in with an emergency account is recorded as `EMERGENCY_SIGNED_IN`. What the provider decides, such as a role, has the `actorType` `SYSTEM`.
- For `SYSTEM`, `systemPart` says which part of Guardian acted: `SERVER_START` created an administrator from the variables, `IDENTITY_PROVIDER` did what the provider said, `AGENT_SIGN_IN` ended the token of a coding agent because somebody used a stolen part of it, and `SCHEDULE` removed old entries. It is null in entries of earlier versions.
- `objectDeleted` says that the object does not exist any more.
- Up to 500 failed sign-ins to existing accounts are recorded per hour, and up to 100 with an address that does not exist. After that, one entry says that others are missing. The address that somebody entered is not kept, because it could be a password in the wrong field.
- `actorType` tells what a person did from what a coding agent did with their rights (`AGENT`, with the `agentTokenId`) and from what Guardian did itself (`SYSTEM`).
- It has what coding agents changed, and not what they read or what was refused, because that would hide the changes and fill the database. The [log of the server, a metric and the list of tokens](coding-agents.md) show that an agent works.
- Whoever has the password of the database can still switch off its checks. To rule that out, collect [their lines in the log](#audit-entries-in-the-log) in a system that database administrators cannot change.

### Audit entries in the log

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
  jq -c 'select(.at >= "2026-12-27T08:00:00" and (.action | test("^(CREDENTIAL_REVOKED|SETTING_.*|VERSION_STARTED.*|PUBLICATION_CANCELLED)$")))'
```

| Changed since the backup | `action` | Where |
|---|---|---|
| Credentials | `CREDENTIAL_REVOKED`, `CREDENTIAL_ROTATED`, `CREDENTIAL_ISSUED` | `objectId` is the service. The `credentialId` in `changes` has the old one in `before` and the new one in `after` |
| Settings: mode, version, audiences, on or off | `SETTING_CREATED`, `SETTING_UPDATED`, `SETTING_REMOVED`, `PUBLICATION_CANCELLED` | `objectId` is the flow, with `environmentId` and `settingId` |
| Versions that started | `VERSION_STARTED` by itself, `VERSION_STARTED_ANYWAY` by a person | `objectId` is the flow, with `environmentId` and `version` |
| Accounts that were deactivated or got another role | `USER_UPDATED` | `objectId` is the person, with `status` or `role` in `changes` |
| Access that was taken away | `PROJECT_MEMBER_REMOVED`, `FLOW_MEMBER_REMOVED` | `objectId` is the project or flow, `affectedUserId` the person |
| Tokens of coding agents | `AGENT_TOKEN_REVOKED` | `objectId` is the token |
| Allowed networks | `ALLOWED_NETWORKS_REPLACED` | `objectId` is the service, with `networks` in `changes` |

What was created after the backup is not in the restored database, and its ID can be given to something else.

## Email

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
- The certificate of the mail server has to come from an authority that Java knows. There is no setting for your own one yet.
- A mail server that is down does not affect the health of Guardian. Administrators then receive the link to pass on. The reason of a failed email is in the log, without the address.
- The templates are in `src/main/resources/email`. They use the colours of the console, in light and dark. After a change, look at them in light, dark and on a narrow screen. Outlook for Windows has its own rules in comments that start with `[if mso]`.
- An email greets people by their name, but leaves it out when it contains an address or a number that an email program would turn into a link.

## Master key

The master key encrypts the secrets of all credentials, and nothing else. To replace it without a new credential for any service:

1. Create a key with `openssl rand -base64 32` and add it to every instance as `GUARDIAN_SECRETS_KEYS_K2`. Restart them. They still use the old key, but can read what the new one encrypts.
2. Set `GUARDIAN_MASTER_KEY_ID=k2` and restart. New secrets now use the new key.
3. Call `POST /api/v1/master-keys/re-encrypt` as an administrator. It encrypts all secrets again with the new key. The secrets stay the same, so services notice nothing.
4. `GET /api/v1/master-keys` shows how many credentials still use each key. When `removable` is `true` for the old one, remove `GUARDIAN_MASTER_KEY` and restart.

The server does not start with a key that somebody could guess, such as one that repeats a few bytes, counts or is readable text, or with the same key under two IDs. The message says how to create one.

When the server reads its secrets from files with `SPRING_CONFIG_IMPORT=configtree:…`, the file of the first key is called `GUARDIAN_MASTER_KEY`, but that of every other one `guardian.secrets.keys.k2`. A file with the name of the variable is ignored.

The next key is then `GUARDIAN_SECRETS_KEYS_K3`. An ID has lower case letters and digits, and is never used for another key.

A secret only works for the service and the environment it was made for, also when somebody copies it in the database. Secrets from before 1.0 were only bound to their service. Step 3 binds them to their environment too, also without a new key.

- **A key that is removed too early** stops the server at the start, with a message that names the key and the number of credentials. So does another key under the same ID. Instances that still run are not affected.
- **When nobody has the key any more**, name it in `GUARDIAN_LOST_MASTER_KEYS=k1`. The server then starts, and refuses the services whose credentials used it until somebody rotates them.
- Copies of the database from before step 3 still need the old key. Keep it in a safe place for as long as you keep them.
