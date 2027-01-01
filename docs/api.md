# API

With `GUARDIAN_API_DOCS_ENABLED=true`, the OpenAPI document at `/v3/api-docs` describes every endpoint with the errors it can answer with, and `/swagger-ui.html` shows it as a page. Both need a session. They are for developers, so they are off otherwise.

## Console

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

### Single sign-on

`GET /api/v1/auth/options` has the name of the provider in `ssoName`, or null. The console links to `/api/v1/auth/sso?returnTo=/flows/7`; this is an address for the browser, not for a request of a program. Afterwards the browser is at `returnTo`, or at `/sign-in?error=<reason>&to=/flows/7`. The reasons are listed at `startSso` in the OpenAPI document.

After `REAUTHENTICATION_REQUIRED`, somebody whose account is `linked` goes to `/api/v1/auth/sso?confirm=true&returnTo=…`. Everybody else confirms the password as before.

### Passwords

A password is set with a link. It works once. The link of an administrator is valid for 24 hours for a new account and for 30 minutes for a reset, and ends all earlier ones. A link that someone asks for with `forgot-password` is always valid for 30 minutes and leaves the others alone, because anyone who knows the address can ask for it. Setting a password, or a change of the email address, role or status, ends all links of the account.

An emailed link also needs the one-time code of 6 digits from the same email. The code expires with the link, and five wrong codes revoke both. A link that an administrator passes on has no code.

| Request | Effect |
|---|---|
| `POST /api/v1/users` | Adds a user, and emails the link if email is on |
| `POST /api/v1/users/{id}/password-link` | Emails a new link, or returns it |
| `POST /api/v1/auth/forgot-password` | Emails a link to the given address. Works without signing in |
| `POST /api/v1/auth/set-password/check` | Says whether a link is usable and needs a code |
| `POST /api/v1/auth/set-password` | Sets the password |
| `GET /api/v1/auth/options` | Says whether email is on. Works without signing in |

- These changes need a password confirmation in the last few minutes, and otherwise return 403 `REAUTHENTICATION_REQUIRED`: a link for somebody else, another email address, role or status of an account, a new administrator, creating, rotating or revoking a credential, a new token for a coding agent, letting one connect, the allowed networks of a service, and encrypting all secrets again. `POST /api/v1/auth/reauthenticate` confirms the password.
- `delivery` of a link is `EMAILED`, `EMAIL_DISABLED` or `EMAIL_FAILED`. In the last two cases the answer contains the `url` to pass on.
- After adding a user, `passwordLink` is null when email is off.
- Wrong passwords are limited in three ways, each for 15 minutes: 10 for one account from one address, 100 from one address for all accounts, and 500 for one account from everywhere. A whole /64 network of IPv6 counts as one address. So nobody can lock somebody else out from one address, also not the emergency account. Somebody with 50 addresses or more still can. `GUARDIAN_CONSOLE_NETWORKS` prevents that, because the sign-in then only answers your own networks. Without `GUARDIAN_TRUSTED_PROXIES`, everybody behind a proxy has the same address, and the limits work for all of them together.
- `forgot-password` answers 202 for every address, so it does not reveal who has an account. An address gets three emails in 15 minutes at most. After that the answer is 429, also for an address without an account. When email is off, it answers 409 `EMAIL_DISABLED`.
- An administrator can change the email address of an account with `PATCH /api/v1/users/{id}`, and people cannot change their own. The sessions, agent tokens and password links of the account end, and the password stays. Somebody who was invited needs a new link. The address of a `linked` account follows the identity provider, so this is refused with 409 `CONFLICT`.
- When an invitation went to a wrong address and a stranger already accepted it, do not change the address, because the stranger knows the password. Deactivate that account, and invite the person again.

### Expressions

Expressions are in [CEL](https://cel.dev) and are checked when a version is finalized. `POST /api/v1/editor-sessions/{id}/validate` returns the same errors and warnings at any time.

CEL never converts between texts and numbers: `"7" == 7` is false, and `"/trips/" + 7` fails. The parts of a path, query parameters and headers are always texts. So write `string(context.tripId)` to compare one of them with a number. Trying out a flow marks such a condition with `mixesTextAndNumber`.

A finalized version is not checked completely again when somebody publishes it, so a later release with stricter rules never prevents going back to a version that worked. Only these count again: its services are active and belong to the project, and no cookie can give away the run of a user (`COOKIE_AFTER_LOOKUP`).

- `request` has the fields `method`, `path`, `headers`, `query` and `body`, and `response` has `statusCode`, `headers` and `body`. Any other field is an error.
- A `HEAD` request appears as `GET`, a method is in upper case, and a path never ends with a slash and never has two slashes in a row. Comparing with another one is an error, because it can never be true.
- A request that fits no stage goes through without a check. So a matcher has to fit every request that reaches the same code. For an ID in the path, write `[^/]+` and not `[0-9]+`, because Spring also reads a number from `+7`, `0x7` or `#7`, and the application itself refuses an ID that is none. Upper and lower case in a path stay as they are. For an application that ignores case there, begin the pattern with `(?i)`.
- A matcher gets a warning with the code `INVALID_EXPRESSION` when a whole part of the path only fits digits, as in `request.path.matches("^/rentals/[0-9]+$")` or `request.segments[1].matches("^[0-9]+$")`. The version can still be finalized and published. There is no warning for a UUID, although Spring also reads one from capital letters or without its zeros, because a pattern with letters is often right. So write `[^/]+` there too.
- Other tools write a part of a path that changes as `:id`, `*`, `{id}` or `<id>`. An expression compares it as a text, so `request.path == "/orders/:id"` would never fit a request, and the stage would protect nothing. Such a whole part is an error, and the message has the pattern to write instead: `request.path.matches("^/orders/[^/]+$")`. A part that only contains such a character is allowed, as in `/users:search`. The same counts for a whole part of the pattern of `matches()` that only fits this text, as in `matches("^/orders/:id$")`, but not for a regular expression such as `:[0-9]+`. If a path really is like that, compare the part: `request.segments[1] == ":id"`.
- A request with `.` or `..` in its path, also an encoded one, has no `path`. An expression that reads it fails, so Guardian blocks the request. Otherwise somebody could get to a handler without the stage that protects it.
- Names of headers are in lower case, as in `request.headers["content-type"]`. Reading another one is an error, because it is never there.
- The pattern of `matches()` is a regular expression of [RE2](https://github.com/google/re2/wiki/Syntax), and a text in the expression itself. One that comes from the request, the context or a calculation is an error, because a caller could send a pattern that takes very long.
- All patterns of an expression together have up to 10,000 steps, about one for each character. A repetition counts as often as it repeats, and repetitions inside of each other multiply, so `(x{1000}){1000}` has a million.
- A matcher that tests neither the method nor the path gets the warning `BROAD_MATCHER`. When it reads a value that a request does not have, it fails and blocks a request that may have nothing to do with the flow.
- When a version does not propagate context, lookups, index parameters and expressions that read `context` are rejected with `CONTEXT_NOT_PROPAGATED`.

`request.segments` is the list of the parts of the path: `/trips/7/payment` gives `["trips", "7", "payment"]`. All of them are texts, so compare one with a value of the context as `request.segments[1] == string(context.tripId)`. An encoded slash stays `%2F` in its part. [`path-examples.json`](../src/test/resources/path-examples.json) shows how paths are read.

What an SDK refuses, the server has to refuse first. Otherwise a version could be published and then not work. [`expression-examples.json`](../src/test/resources/expression-examples.json) contains expressions that the server and every SDK have to accept or refuse in the same way.

### Trying out a flow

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

The server has its own implementation of the rules. [`flow-examples.json`](../src/test/resources/flow-examples.json) contains requests, flows and their outcomes. The SDK sends them to a real application, and the server has to come to the same results.

### Exporting a flow for tests

`GET /api/v1/flows/{flowId}/versions/{versionId}/file` returns a finalized version as the file that `guardian-spring-boot-starter-test` reads. The documentation of guardian-java-sdk describes its format. Everybody who may see the flow can export it.

- The file belongs in the repository of the application, so that a pull request shows how the flow changes. The same version therefore always gives the same bytes, until somebody renames the flow. Every value has a line of its own, and the stages are in the order of the flow. The positions in the editor and the IDs of the server are not in it.
- A setting without a value is left out, and so is `validator` when a stage has no checks of its own.
- A draft is refused with 409 `VERSION_NOT_FINALIZED`.
- An old version in which two stages have the same name is refused with 422 `FLOW_INVALID`, and `errors` names them. Guardian does not invent other names, because no log and no metric would have them. Rename one of them in a new version, and export that.

### Importing a flow file

`POST /api/v1/editor-sessions/import` reads such a file, exported or written by hand, and answers with an editing session. Nothing is saved yet, so a person sees the flow in the editor, and the same checks, access levels and entries in the audit log apply as for every other change.

- `projectId` makes it a new flow of this project, with the name of the file or with `name`. `flowId` makes it the next draft of an existing flow, which keeps its name, description and project. Both need the level Editor.
- A stage names its service. When the project has no service with that name, the answer is 409 `SERVICE_NOT_IN_PROJECT`, and `services` lists all of these names. Send the import again with `services`, for example `{"payment-service": 7}`, to say which services of the project to use. The answer is the same for a service of another project and for one that does not exist.
- Whoever exports a version and imports it again gets the same flow. The positions in the editor are not in the file: stages that the flow already has stay where they are, and new ones are arranged from top to bottom.
- A mistake in the file is 400 `INVALID_REQUEST`, and `errors` names each place, such as `file.stages[2].ttlMs`. Fields that Guardian does not know and other values of `formatVersion` are mistakes too. A file has up to a million characters.

### Names of stages

Two stages of a version cannot have the same name, because logs, metrics and tests use it to say which stage they mean. Upper and lower case and spaces at the ends make no difference. The error is `DUPLICATE_NAME`. A draft can still be saved.

### Requests that several flows have

A request can be a stage of several flows, and then each of them checks it. An enforced flow without a run for the request blocks it, also when another flow has one. That is safe, but wrong for flows that share a page, such as one payment page for hotels and tours.

A version with `sharesRequests` gives way: without a run for a request, it does not block when another enforced flow of the **same project** allows the request with a run from before it. A flow that has a run always checks it, and when no flow has one, the request is blocked. Set it in every flow that shares the request. It is off when it is missing.

The check before publishing warns with `REQUEST_IN_OTHER_FLOW` when another flow already checks a request in this environment, for at least one of the same audiences. Nothing stops anybody, because it can be meant.

- `stageKey` names the stage, and `otherFlow` the other flow with its project, its mode and up to three Managers to ask. Everybody who sees the service sees this, also when they cannot open the flow. For somebody who does not see the service, `otherFlow` is null, and there is one warning however many flows there are.
- **Only equal matchers of the same service are found.** Two expressions that are written differently can fit the same request, and nobody is warned then.
- There is no warning when both versions have `sharesRequests` and their flows are in the same project, or when one of the two settings has the mode `CONTEXT_ONLY`.

### Repetition

A stage repeats when it has a connector to itself. `repeatMax` limits how often, and `null` means any number of times. For every other stage, `null` or leaving `repeatMax` out means once, and the answer then contains 1.

### Storage

`storagePolicy` says where the whole run is kept after a stage. The console and all messages for people have words for the values:

| Value | In words | Keeps the run |
|---|---|---|
| `CLIENT` | Client-side storage | At the client of the user, encrypted. Today that is a cookie |
| `SERVER` | Server-side storage | In a store of the protected services, never in Guardian. Today that is their Redis |

- With `CLIENT`, a client can send an older state again, so a stage can be repeated. A stage counts exactly once with `SERVER` at it or at the stage before it.
- The last stage keeps no run, so it needs no storage policy. With `SERVER`, its success leaves a small marker in the store, and the stage counts exactly once although nothing was stored before. That is the way for *create → pay*. A TTL, values to keep or `CLIENT` there is an error.
- With `CLIENT`, the TTL is at most 24 hours. Longer waits need `SERVER`, and so do index parameters.
- **A run ends at the latest 30 days after it started**, whatever its stages say. A TTL or a maximum delay above 30 days is an error. Guardian guards sequences of requests, so what has to be remembered for longer belongs in the database of the application.
- **The earliest and the latest time are exact after a `SERVER` stage**, because a run in the store only knows one clock. After a `CLIENT` stage, a request can come up to 5 seconds too early or too late, because the clocks of the instances can differ. So an earliest time of up to 5 seconds has no effect there, and gets the warning `INVALID_TIMING`. The end of a run has the 5 seconds with both.
- A `CLIENT` stage with a maximum of more than one repetition gets the warning `INEXACT_REPETITION`, because only `SERVER` counts exactly.
- A `CLIENT` stage that leads to several others, of which some use `SERVER` and some do not, gets the warning `INEXACT_BRANCH`. With an older state, somebody can take more than one of them. When all of them use `SERVER`, only one can be taken.
- A `CLIENT` stage that can find its run with a lookup is the error `COOKIE_AFTER_LOOKUP`. Client-side storage would give the run of a user to whoever sends the request, so no SDK uses such a version.
- A first stage that uses `SERVER` gets the warning `SERVER_STORAGE_AT_START`. Everyone who can send that request writes to the store, and many requests can fill it. Use `CLIENT` for the stages before a user is known, and `SERVER` from the first critical one on.

### Publishing

| Request | Effect |
|---|---|
| `POST /api/v1/flows/{id}/environments/{environmentId}/settings` | Publishes a version, to the whole environment or to `audienceIds` |
| `PUT …/settings/{settingId}` | Replaces the setting: another version, mode or audiences, or on and off |
| `POST …/settings/{settingId}/remove` | Removes the setting |
| `POST …/settings/{settingId}/start` | Starts a version that waits, although instances are missing |
| `POST …/settings/{settingId}/cancel` | Cancels a version that waits |

- Every change takes an optional `comment` for the history.
- `PUT`, `remove`, `start` and `cancel` need the `revision` that the caller has seen. If someone else changed the setting, the answer is 409 `STALE_EDIT`.
- An audience can be in one setting per flow and environment. A second one is rejected with 409 `SETTING_EXISTS`.
- A new version [waits](#a-version-that-waits) until all connected instances have it. A change of the mode or the switch without another version works at once.
- `GET /api/v1/flows/{id}` contains all settings of the flow, and `/publications` their history. Each entry has the `settingId` it belongs to, also after the setting was removed.

#### A version that waits

New runs only use a version when every connected instance of every service in it has it and can use it. So a flow across services never mixes versions. Guardian starts it by itself, usually within a minute.

- Until then, new runs use the version from before, with the less strict one of both modes. A flow without one does not run yet.
- `start` of a setting says `WAITING` or `STARTED`, since when, and in `newRuns` what new runs use now. `late` means that it waits for longer than 5 minutes. It still starts by itself.
- `GET …/environments/{environmentId}/rollout` has in `settings` which instances are missing in each service, and [why](monitoring.md#connected-instances).
- A version starts at once when no instance is connected, or when all of them still have it, as after going back to an earlier one.
- The version does not wait for an instance that has not asked for 90 seconds. `lostInstances` counts those that went away in the meantime, because they may still serve users.
- When somebody publishes another version while one waits, only the newest one starts. The one that waited never runs.
- A setting with several audiences starts for all of them together.
- When a setting for audiences is extended to the whole environment, those audiences go on with their version until the start.
- In an archived flow, no version starts. It goes on waiting when the flow is restored.
- `POST …/start` needs the same access level as publishing. Instances that cannot use the version go on with the one from before, or refuse requests in `ENFORCE` when there is none. It changes nothing when the version has started.
- `POST …/cancel` goes back to the setting from before, or removes it when there was none, with an entry in the history. A mode or switch that somebody made less strict in the meantime stays. When the version from before is no longer delivered, because the flow was off or ran for other audiences for a long time, it waits first too. When one of its services is inactive now, the answer is 422 `FLOW_INVALID`. After the start, the answer is 409 `ALREADY_STARTED`.
- After Redis or all servers were down, Guardian first listens for 90 seconds, so that it does not miss an instance. `instancesKnown` is false until then. `start` works during this time too.

## SDK

| Request | Returns |
|---|---|
| `GET /sdk/v1/flows` | The settings of all flows for the caller. They are small, so an SDK asks for them again and again |
| `GET /sdk/v1/flow-versions?ids=<id>,<id>` | Up to 100 versions with their stages. A version never changes, so an SDK asks for each one once. Stages of other services come without the expressions that only their own service evaluates |
| `POST /sdk/v1/instance-state` | Nothing. The SDK reports [what works in the instance](monitoring.md#connected-instances) |

- The credential decides the environment. Versions that were only published elsewhere are never returned.
- 429 `SERVER_BUSY` means that too many requests are waiting. Send the request again after the time in `Retry-After`.
- `X-Audience-ID` is optional. With it, the setting of this audience applies when it has its own.
- Each flow has `enabled`, `enforcementMode` and `publishedVersionId`. A flow without a setting for the caller is not returned, and neither is one that the calling service has no stage in.
- New runs use `publishedVersionId`. When it is null, the first version of the flow still waits: the flow does not run, and nothing is checked, whatever `enabled` and `enforcementMode` say.
- `nextVersionId` [waits](#a-version-that-waits) for all instances. Load it like the others, but never start a run with it. It becomes the `publishedVersionId` of a later answer.
- An instance that cannot use `publishedVersionId` uses `previousVersionId` for new runs, and has no version when that is null.
- `enforcementMode` is the mode that applies now. While a version waits, it is the less strict one of both.
- So a version starts soon, ask for `/flows` again with the `ETag` as soon as all versions are loaded, and send the report. Name every version there that you have or tried to load, first those in `nextVersionId`. Then going back to one of the others does not have to wait.
- IDs of versions are random UUIDs, because the numbers of a database start again when it is restored, and an old run must never belong to another version. Stages are named by `stageKey`, which is unique in a version.
- `requires` of a version names the rules that an SDK has to know to check it. It is empty for everything in 1.0. An SDK that does not know one cannot use the version, and says which rule it is.
- `stageKey`, `name`, `serviceName` and `requestMatcher` of a stage keep their meaning in all versions 1.x, whatever `requires` says. So an SDK can read them also in a version that it cannot use. It then knows which requests the version is about, and answers exactly these with 503 in `ENFORCE` when it has no older version. Otherwise it would have to let them through unchecked, or stop the whole application.
- A new mode or a new kind of setting only comes in 1.x when an older SDK can ignore it safely, because an SDK learns about it without having been updated.
- Requests with `GET` are answered [while Redis is down](deployment.md#when-postgresql-or-redis-is-down). The report then gets 503, and the next one is sent as usual.
- `versionIds` are the versions with a stage in the calling service that a run can still use. A version that was replaced stays for as long as its longest run can last, and a day more.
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

[`hmac-vectors.json`](../src/test/resources/hmac-vectors.json) contains test vectors for SDK implementations.
