# How flows work

A flow is the allowed order of requests, such as *create booking → pay → confirm*. Each request is a **stage**, and **connectors** lead from a stage to the ones that may come next. When a user begins the first stage, a **run** starts. Guardian blocks a request that does not fit the state of its run, when the flow is published with `ENFORCE`.

## Rules for the graph

- Exactly one first stage. Its `resolutionPolicy` is `INITIALIZE`, and no other stage uses it.
- At least one last stage. Every stage can be reached from the first one and leads to a last one.
- A stage that can happen several times in a row has a connector to itself and `repeatMax` above 1, or `null` for any number of times.
- Several connectors from one stage are alternatives.
- Every stage has a name of its own. Upper and lower case make no difference.
- Every stage except a last one needs `storagePolicy` and `ttlMs`. A last stage has no `ttlMs`, and `storagePolicy` only as `SERVER`, when it has to count exactly once.

## Which request, and which run

`requestMatcher` says which requests are the stage. Test the method and the path, so that it does not block other requests.

`resolutionPolicy` says how the run is found:

| Policy | In the console and in messages | Use it for |
|---|---|---|
| `INITIALIZE` | Starts a new run | The first stage |
| `COOKIE_ONLY` | Sent by the client, in its cookie | Almost every other stage |
| `IDENTIFIER_ONLY` | Found by lookup, with values of the request | A webhook, or another caller without the cookie |
| `COOKIE_OR_IDENTIFIER` | Sent by the client, otherwise found by lookup | Both |

A lookup needs an earlier stage that wrote the same group with `indexParams`, and that stage needs `SERVER`. The stage with the lookup needs `SERVER` too, unless it is a last one.

## Where a run is kept

| `storagePolicy` | In the console and in messages | Good for | Limits |
|---|---|---|---|
| `CLIENT` | Client-side: the client of the user keeps the run, encrypted in a cookie | Stages before a user is known | An old cookie can be sent again, so a stage can be repeated. `ttlMs` is at most 24 hours |
| `SERVER` | Server-side: a store of the services keeps the run | Everything critical, such as payments | Needs a store, which is Redis today |

- A stage counts exactly once when it or the stage before it uses `SERVER`. That also works for the last stage, such as the payment in *create → pay*.
- When a `CLIENT` stage has several next stages and only one of them may be taken, use `SERVER` on each of them.
- Use `CLIENT` for the first stage when anybody can send it. Otherwise anybody can fill the store.
- A run ends at the latest 30 days after it started.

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
- The path has no slash at the end, and repeated slashes count as one. For an ID in it, use `request.path.matches('^/bookings/[0-9]+$')`. Placeholders such as `/bookings/:id`, `/bookings/*` or `/bookings/{id}` are an error, because they are compared as they stand, also as a whole part of a pattern, as in `^/bookings/:id$`. The pattern is a text in the expression itself, in the syntax of RE2. Do not put large repetitions inside of each other.
- `request.segments` has the parts of the path as texts: `/trips/7/payment` gives `["trips", "7", "payment"]`. The order of requests alone does not say that they are about the same thing. So a stage with an ID in its path needs a `requestValidator` such as `request.segments[1] == string(context.tripId)`.
- Names of headers are in lower case: `request.headers['content-type']`. A method is in upper case, and `HEAD` appears as `GET`.
- Use `has(request.body.id)` before you read a value that can be missing.
- Groups of values look like `{'payment': [request.body.paymentId]}`.

## Example

A user creates a booking, pays up to three times, and confirms. Replace 1 with the IDs of the services.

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
        "requestMatcher": "request.method == 'POST' && request.path.matches('^/bookings/[0-9]+/confirm$')",
        "resolutionPolicy": "COOKIE_ONLY"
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
2. Write the graph, and repeat `check_flow` until it is valid. Explain the warnings that stay.
3. Save it with `save_draft`, and show the user the link of the answer.
4. Publish only when the user asks for it, first with `MONITOR`. The logs of the services then say what would be blocked.
