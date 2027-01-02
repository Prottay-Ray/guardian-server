# How flows work

A flow is the allowed order of requests, such as *create booking → pay → confirm*. Each request is a **stage**, and **connectors** lead from a stage to the ones that may come next. When a user begins the first stage, a **run** starts. Guardian blocks a request that does not fit the state of its run, when the flow is published with `ENFORCE`.

## Rules for the graph

- Exactly one first stage. Its `resolutionPolicy` is `INITIALIZE`, and no other stage uses it.
- At least one last stage. Every stage can be reached from the first one and leads to a last one.
- A stage that can happen several times in a row has a connector to itself and `repeatMax` above 1, or `null` for any number of times.
- The first stage and the last ones cannot repeat, because no connector leads to a first stage or away from a last one. When the last request can come again, such as a download, let the flow end one request earlier.
- Several connectors from one stage are alternatives.
- Every stage has a name of its own. Upper and lower case make no difference.
- Every stage except a last one needs `storagePolicy` and `ttlMs`. A last stage has no `ttlMs`, and `storagePolicy` only as `SERVER`, when it has to count exactly once.

## Which request, and which run

`requestMatcher` says which requests are the stage. Test the method and the path, so that it does not block other requests.

**It has to fit every request that reaches the same code.** A request that fits no stage goes through without a check. So look at the handler in the code, and write the matcher as wide as it is:

- For an ID in the path, use `[^/]+` and not `[0-9]+`: `request.path.matches('^/bookings/[^/]+$')`. Spring also reads a number from `+7`, `0x7` or `#7`, and the application itself refuses an ID that is none. `check_flow` warns about a part that only fits digits, but not about a pattern for a UUID, which Spring also reads from capital letters. Use `[^/]+` there too.
- Guardian already evens out some differences. It removes a slash at the end and matrix parameters such as `;v=1`, counts repeated slashes as one, and decodes `%20`, but keeps an encoded slash as `%2F`. `HEAD` appears as `GET`.
- It does not change upper and lower case in the path. When the application ignores case there, begin the pattern with `(?i)`, as in `'(?i)^/bookings/[^/]+$'`.
- A handler with several paths or methods needs all of them in the matcher.

`resolutionPolicy` says how the run is found:

| Policy | In the console and in messages | Use it for |
|---|---|---|
| `INITIALIZE` | Starts a new run | The first stage |
| `COOKIE_ONLY` | Sent by the client, in its cookie | Almost every other stage |
| `IDENTIFIER_ONLY` | Found by lookup, with values of the request | A webhook, or another caller without the cookie |
| `COOKIE_OR_IDENTIFIER` | Sent by the client, otherwise found by lookup | Both |

A lookup finds a run that the stage directly before it made findable: that stage needs `SERVER`, and `indexParams` with the same group. When several stages lead to the lookup, each of them needs this. With `COOKIE_OR_IDENTIFIER`, one of them is enough. The stage with the lookup needs `SERVER` too, unless it is a last one.

## Where a run is kept

| `storagePolicy` | In the console and in messages | Good for | Limits |
|---|---|---|---|
| `CLIENT` | Client-side: the client of the user keeps the run, encrypted in a cookie | Stages before a user is known | An old cookie can be sent again, so a stage can be repeated. `ttlMs` is at most 24 hours |
| `SERVER` | Server-side: a store of the services keeps the run | Everything critical, such as payments | Needs a Redis that all services of the flow share |

- A stage counts exactly once when it or the stage before it uses `SERVER`. That also works for the last stage, such as the payment in *create → pay*.
- When a `CLIENT` stage has several next stages and only one of them may be taken, use `SERVER` on each of them.
- Use `CLIENT` for the first stage when anybody can send it. Otherwise anybody can fill the store.
- A run ends at the latest 30 days after it started.
- A client has one run of a flow at a time. When it begins the first stage again, for example in a second tab, the new run replaces the old one, and the client cannot go on with that. Only a lookup still finds the old one, when it is kept with `SERVER`, until it expires.

## Requests that several flows have

When a request is a stage of several flows, each of them checks it. An enforced flow without a run for it blocks the request, also when another flow has one. For flows that share a request, such as one payment page for hotels and tours, set `sharesRequests` to `true` in each of them. Then a flow without a run does not block when another enforced flow of the same project, with a run from before, allows the request. A flow that has a run always checks it.

## Expressions

They are in [CEL](https://cel.dev).

| Field | Can read | Returns |
|---|---|---|
| `requestMatcher` | `request` | true or false |
| `lookupParams` | `request` | Groups of values |
| `indexParams` | `context` | Groups of values |
| `requestValidator` | `request`, `context` | true or false |
| `responseValidator` | `request`, `response`, `context` | true or false |

- `request` has `method`, `path`, `segments`, `headers`, `query` and `body`. `response` has `statusCode`, `headers` and `body`. `context` has the values that the application stored.
- Placeholders in a path, such as `/bookings/:id`, `/bookings/*` or `/bookings/{id}`, are an error, because they are compared as they stand, also as a whole part of a pattern, as in `^/bookings/:id$`. The pattern is a text in the expression itself, in the syntax of RE2. Do not put large repetitions inside of each other.
- `request.segments` has the parts of the path as texts: `/trips/7/payment` gives `["trips", "7", "payment"]`. The order of requests alone does not say that they are about the same thing. So a stage with an ID in its path needs a `requestValidator` such as `request.segments[1] == string(context.tripId)`.
- Names of headers are in lower case: `request.headers['content-type']`. A method is in upper case.
- A check that uses a value of the `context` needs the code of an earlier stage to store it, with `FlowContext`. `check_flow` cannot see whether it does, and without the value the check fails and the request is blocked. So look into the code, and tell the user what is missing there.
- Use `has(request.body.id)` before you read a value that can be missing.
- Groups of values look like `{'payment': [request.body.paymentId]}`.

## Example

A user creates a booking, pays up to three times, and confirms. Replace 1 with the IDs of the services. The code of *Create booking* has to store `bookingId`.

```json
{
  "contextPropagationEnabled": true,
  "stages": [
    {
      "stageKey": "create",
      "serviceId": 1,
      "name": "Create booking",
      "storagePolicy": "CLIENT",
      "ttlMs": 900000,
      "identifier": {
        "requestMatcher": "request.method == 'POST' && request.path == '/bookings'",
        "resolutionPolicy": "INITIALIZE"
      }
    },
    {
      "stageKey": "pay",
      "serviceId": 1,
      "name": "Pay",
      "storagePolicy": "SERVER",
      "ttlMs": 1800000,
      "identifier": {
        "requestMatcher": "request.method == 'POST' && request.path == '/payments'",
        "resolutionPolicy": "COOKIE_ONLY"
      },
      "validator": {
        "repeatMax": 3,
        "requestValidator": "request.body.bookingId == context.bookingId"
      }
    },
    {
      "stageKey": "confirm",
      "serviceId": 1,
      "name": "Confirm booking",
      "identifier": {
        "requestMatcher": "request.method == 'POST' && request.path.matches('^/bookings/[^/]+/confirm$')",
        "resolutionPolicy": "COOKIE_ONLY"
      },
      "validator": {
        "requestValidator": "request.segments[1] == string(context.bookingId)"
      }
    }
  ],
  "connectors": [
    { "fromStageKey": "create", "toStageKey": "pay" },
    { "fromStageKey": "pay", "toStageKey": "pay" },
    { "fromStageKey": "pay", "toStageKey": "confirm" }
  ]
}
```

## Steps

1. Find the stages in the code of the services, and the IDs of project and services with `find_flows` and `connect_service`.
2. Write the graph, and repeat `check_flow` until it is valid, with `flowId` for an existing flow and `projectId` for a new one. Explain the warnings that stay.
3. Save it with `save_draft`, and show the user the link of the answer.
4. Publish only when the user asks for it, first with `MONITOR`. The logs of the services then say what would be blocked. A new version starts by itself when all connected instances of the services have it. Until then, `start` in the answer says `WAITING`. Do not publish it again because of that.
