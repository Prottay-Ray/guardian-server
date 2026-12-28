# Deployment

How to run guardian-server in a container, how large it has to be, and how to update it. [Configuration](configuration.md) has all variables. [Guardian in production](https://github.com/Prottay-Ray/guardian/blob/main/docs/production.md) covers the whole product, with console and proxy.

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
- The first administrator is only created while no accounts exist. After the first sign-in, change the password and remove both variables. All instances can have them, and only one creates the account.

| Probe | Path | Answers `UP` while |
|---|---|---|
| Liveness | `/actuator/health/liveness` | The process works. A failure means that it has to be restarted |
| Readiness | `/actuator/health/readiness` | The instance accepts requests, PostgreSQL answers, and Redis answered at least once since the start |

An instance stays ready [while Redis is down](#when-postgresql-or-redis-is-down). Otherwise a load balancer would take all instances away, and with them the flows of the SDKs. A new instance only becomes ready after it reached Redis, so an update with a wrong address or password does not replace those that work. `/actuator/health` also says whether Redis answers now.

The health check of the image uses the readiness probe. When the server is asked to stop, it accepts no new requests, finishes the current ones within 20 seconds, and sends the emails it has started within another 20. Give it 45 seconds before it is killed: `--stop-timeout 45` in Docker, or `terminationGracePeriodSeconds: 45` in Kubernetes.

## Several instances

Several instances can run behind one load balancer, with the same PostgreSQL, Redis and variables. Any of them can answer any request, so sticky sessions are not needed. Sessions, unsaved work and rate limits are in Redis, and the nightly removal of old audit entries can run on all of them at once.

One limit is per instance: how many people can have a whole flow checked or tried at the same moment.

## Sizing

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

A published version is no such moment, because instances notice it at different times within 30 seconds. One server with 2 CPUs loads it for about 200 instances a second.

While the version [waits](api.md#a-version-that-waits), each instance that can use it asks every 3 to 5 seconds, for 5 minutes at most. So all of them use it within about 5 seconds after its start. When it waited for longer, that takes up to 30 seconds, and so does a change of the mode, switching a flow on or off, and going back to an earlier version.

| 200 instances of one service | Requests a second |
|---|---|
| Nothing changes | 7 |
| A version waits | 57 |
| The first seconds after its start | 80 |

One CPU answers 400 a second easily, as the first table shows. The number grows with the instances of all services in the flow, so plan for it when these are more than a thousand.

What one instance loads, for a service with flows of five stages, one of them in another service:

| | 20 flows | 200 flows |
|---|---|---|
| First start: the settings and all versions | 7 KB in 2 requests, 23 ms | 67 KB in 3 requests, 49 ms |
| The same without compression | 62 KB | 615 KB |
| Nothing changed | No body, 8 ms | No body, 13 ms |
| After one publication: the settings and one version | 2 KB, 16 ms | 12 KB, 22 ms |

The sizes are those of the bodies. The times are medians of 25 loads, one after the other, with server, database and SDK on one computer, so the network comes on top. Compression takes about a quarter of the computing time of a start, which only matters when very many start at once. Without it, 3,000 instances with 200 flows would load 1.8 GB instead of 0.2.

The flows of other services hardly count. For a service with 20 flows, the query behind the settings takes about 2 ms, whether the environment has 100 or 1,000 flows with 10 versions each that runs still use.

## Updates

Start new instances first and stop the old ones when the new ones are ready. Both releases can run at the same time: a new release only adds to the database what the previous one can ignore. So you can also go back to the previous release, without restoring the database.

- Go through each minor version in turn. What a release no longer needs is removed one release later at the earliest, so skipping one can break the instances that still run.
- After going back, the audit log leaves out entries about actions that the older release does not know. They are there again after the next update.
- Somebody whose session the other release cannot read has to sign in again.
- Make a copy of the database before an update all the same.

## When PostgreSQL or Redis is down

| | PostgreSQL is down | Redis is down |
|---|---|---|
| SDKs that ask for flows and versions | 503. Applications that run go on with the flows they have | Work as always, without the check for repeated requests |
| Reports of SDKs about [their instance](monitoring.md#connected-instances) | 503. No application waits for them | 503 at once. No application waits for them |
| Console and coding agents | 503 | 503, because sessions, limits and unsaved work are in Redis |
| [Connected instances](monitoring.md#connected-instances) | 503 | Nothing is known, and requests of this time are not counted |
| Readiness | `DOWN` | Stays `UP` |

- 503 comes within a few seconds, and Guardian works again by itself afterwards. Nothing has to be restarted.
- The first requests after Redis stops answering can wait up to 2 seconds. Then Guardian knows it, and asks Redis once per second whether it is back, while the requests of SDKs no longer wait for it. Redis also counts as down when it is full or refuses to write.
- The log has one line when Redis stops working and one when it is back. `guardian_sdk_without_redis_total` counts the requests of SDKs that were answered without it.
- Without the check for repeated requests, somebody who recorded a signed request can send it again while its `X-Timestamp` is valid. They only get the same settings that the service gets. A request that changes something is never accepted without the check.
- Redis can come back at another address, for example after a failover. Guardian looks up the name again after 5 seconds at most, and gives up a connection on which nothing arrived for 10 seconds.

A parameter in `GUARDIAN_DB_URL`, such as `?socketTimeout=10`, replaces the timeout that Guardian sets. It then also applies to migrations.
