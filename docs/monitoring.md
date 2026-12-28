# Monitoring

What guardian-server says about itself, and about the applications that use it. A [dashboard and alerts](https://github.com/Prottay-Ray/guardian/blob/main/deploy/monitoring/README.md) for Prometheus are in the repository guardian.

## Metrics

With `GUARDIAN_METRICS_PORT=9090`, Guardian serves metrics in the Prometheus format at `http://<instance>:9090/metrics`.

There is no sign-in, so only your monitoring may reach this port. Do not make it public, and in Kubernetes keep it out of the ingress. The metrics are never served on port 8080, and nothing else is served on this port. When your monitoring runs on another machine, publish the port only at an internal address, and let a firewall admit only your monitoring. Docker passes published ports around the usual rules of a firewall, so check from a third machine that nobody else gets an answer. Each instance counts for itself, so collect from all of them, not through a load balancer.

| Question | Metric |
|---|---|
| How many requests are there, how fast are they, and which fail? | `http_server_requests_seconds`, by path pattern, method and status |
| How often do services get their settings, or versions? | The same with `uri="/sdk/v1/flows"`, where the status 304 means that nothing changed, or `uri="/sdk/v1/flow-versions"` |
| Is somebody trying passwords? | `guardian_sign_ins_total`, with the result `succeeded`, `failed`, or `rejected` after too many attempts |
| Why are services refused? | `guardian_sdk_rejections_total`, with the reason `malformed`, `timestamp`, `service`, `credential`, `network`, `signature` or `nonce` |
| Did services get their flows without Redis? | `guardian_sdk_without_redis_total`: requests of SDKs that were answered while [Redis was down](deployment.md#when-postgresql-or-redis-is-down). Set an alert for it |
| Is one server enough? | `guardian_sdk_overload_total`: requests of SDKs that were refused because they had waited too long |
| Does a published version not start? | `guardian_versions_waiting` with `late="true"`: versions that wait for longer than 5 minutes for an instance. Every server counts all of them, so take the highest number and not the sum |
| Do coding agents work? | `guardian_agent_calls_total`, with the result `succeeded` or `refused` |
| Do emails go out? | `guardian_emails_total`, with the result `sent` or `failed` |
| Are the database and Redis fast enough? | `hikaricp_connections_pending`, `hikaricp_connections_acquire_seconds`, `spring_data_repository_invocations_seconds`, `lettuce_seconds` |
| Is there enough memory? | `jvm_memory_used_bytes`, `jvm_gc_pause_seconds` |

No label contains an ID, a name or an address of a client, so the number of time series stays limited. The log says who was refused.

For refused requests of SDKs, the log has the address, the reason, and the ID of the credential when it exists. The first one is a line of its own. More of the same are counted, and written as one line per minute. After 100 different ones in a minute, the others are only counted together. So nobody can fill the log with wrong signatures.

## Connected instances

Guardian knows from the requests of the SDKs which instances of a service are running. There is nothing to set up.

| Request | Answers | For |
|---|---|---|
| `GET /api/v1/services/{serviceId}/connections` | Is the service connected, and in which environments? | Everyone |
| `GET /api/v1/services/{serviceId}/environments/{environmentId}/instances` | Which instances, from which address, with which credential and version of the SDK? | Administrators |
| `GET /api/v1/flows/{flowId}/environments/{environmentId}/rollout` | Has the version started, and which instances are missing? How many already have the current settings of the flow? What does not work there, and when did each stage last get a request? | Everyone who can see the flow |
| `GET /api/v1/flows` | The same in short for each flow in the list, in `health`: which problems there are, which services are not connected, and whether anything is known | Everyone, for the flows they can see |
| `GET /api/v1/flows/{flowId}/environments/{environmentId}/publication-check?versionId=` | What could connected instances not do with this version, and which other flow already checks one of its requests? | Everyone who can see the flow |

- An instance is connected when it asked for the settings in the last 90 seconds. An SDK asks at least every 30 seconds.
- An instance has a change when it confirms it with its next request, which it sends within a second. It notices the start of a version within about 5 seconds, and other changes within 30. When the version waited for longer than 5 minutes, its start takes up to 30 seconds too.
- A new version [waits](api.md#a-version-that-waits) until all connected instances have it. For each service, the rollout says in `settings` how many are ready, how many are missing and why:

  | Reason | Meaning |
  |---|---|
  | `NOT_CONFIRMED` | The instance does not have the version yet. That is normal for about 30 seconds |
  | `NOT_REPORTED` | It has the version and did not say yet whether it can use it |
  | `SERVER_STORAGE_MISSING` | Its stages in the version need server-side storage, and it has none |
  | Any other | The problem that the instance reported, such as `RULE_UNKNOWN` for an SDK that is too old |

  Administrators also see the IDs of these instances.
- While a version waits, `problems` in the rollout and in the list of flows are about this version. No run uses it yet, so it refuses nothing.
- **A flow can look right and still protect nothing**, for example when the path in a matcher has a typing error. So an SDK reports what it sees after every change and every 5 minutes: whether it has server-side storage and of which type, which versions it cannot use and why, which stages fit no handler of the application, and which got a request. The rollout has these `problems` by service and stage. `reportingInstances` says how many instances it is about. Nothing is known about the others.
- The list of flows and the rollout decide with the same code, so they never disagree. While Redis does not answer, `health` is null in the list, and nothing is known.
- A service can decide in its own configuration that it only monitors. Then a flow in `ENFORCE` blocks none of its requests. The rollout, the list of flows and the check before publishing say so with `MONITORED_BY_SERVICE`. Nothing is known about it for a flow that is not on yet in the environment.
- When an instance cannot use a version, `usesOlderVersion` in the rollout says whether it goes on with an older one. Without one, it answers requests to these stages with 503 in `ENFORCE`. The list of flows says the same for the worst of all enforced settings.
- The last request to a stage counts for its service and its matcher. When a version changes one of them, the stage has had no request until one arrives that fits the new one. Runs of earlier versions, which go on during the change, do not count for it.
- A report has no value of a request and nothing about a user. The server keeps it for 15 minutes, and the time of the last request to a stage for 90 days, to the minute. An instance can only report about its own stages, in versions that it receives.
- A stage needs server-side storage when it or a stage before it uses `SERVER`, or when it has a lookup. The check before publishing warns when connected instances have none. It does not stop anybody, because somebody may set it up next.
- Before limiting the allowed networks of a service, compare them with the addresses of its instances. Before revoking a credential, see whether an instance still uses it.
- Instances are in Redis for an hour after their last request, and the latest one of each service and environment for 30 days. Up to 5000 are kept for each service in an environment.
