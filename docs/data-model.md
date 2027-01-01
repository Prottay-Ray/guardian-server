# Data model

PostgreSQL holds everything that has to last. Redis holds what may be lost: sessions, open editing sessions, password links, rate limits, used nonces and connected instances.

The diagram leaves out who created or changed a row and when, which most tables record in `created_by`, `created_at`, `modified_by` and `modified_at`. The migrations in `src/main/resources/db/migration` are the exact definition.

```mermaid
erDiagram
    project ||--o{ flow : contains
    project ||--o{ project_member : "is open to"
    app_user ||--o{ project_member : has
    flow ||--o{ flow_member : "is open to"
    app_user ||--o{ flow_member : has
    project ||--o{ project_service : "may use"
    service ||--o{ project_service : "is assigned by"
    service ||--o{ service_credential : "signs with"
    environment ||--o{ service_credential : "is entered with"
    service ||--o{ service_allowed_network : "connects from"
    environment ||--o{ service_allowed_network : has
    flow ||--o{ flow_version : has
    flow_version ||--o{ stage : contains
    service ||--o{ stage : handles
    stage ||--o| stage_identifier : "is recognised by"
    stage ||--o| stage_validator : "is checked by"
    flow_version ||--o{ stage_connector : contains
    stage ||--o{ stage_connector : "leads to"
    flow ||--o{ flow_setting : "runs by"
    environment ||--o{ flow_setting : has
    flow_version ||--o{ flow_setting : "is run by"
    flow_setting ||--|{ flow_setting_audience : "is for"
    flow_version ||--o{ flow_version_delivery : "is delivered by"
    flow ||--o{ flow_publication : "has history"
    app_user ||--o{ agent_token : "lets an agent act with"
    agent_token ||--o{ agent_token_project : "is limited to"
    project ||--o{ agent_token_project : "is open to"
    agent_token ||--o{ agent_token_flow : "is limited to"
    flow ||--o{ agent_token_flow : "is open to"
    agent_token |o--o{ flow_version : "last saved"
    agent_token |o--o{ flow_setting : "last changed"
    agent_token |o--o{ flow_publication : "acted in"
    agent_token |o--o{ audit_event : "acted in"
    app_user |o--o{ audit_event : "acted in"
    flow_publication |o--o{ audit_event : "is recorded in"

    app_user {
        text email UK
        user_role role
        user_status status
        bigint authentication_version
        text issuer
        text subject
        boolean emergency
    }
    agent_token {
        text name
        text token_hash UK
        bigint authentication_version
        boolean read_only
        boolean reads_audit_log
        boolean all_flows
        timestamptz expires_at
        timestamptz revoked_at
        text client_name
        timestamptz access_expires_at
        text refresh_family_hash UK
    }
    environment {
        text name UK
        environment_type type
        entity_status status
        boolean protected
    }
    service {
        text name UK
        entity_status status
        bigint credential_rotation_grace_period_ms
    }
    service_allowed_network {
        cidr network
        text description
    }
    service_credential {
        text secret_ciphertext
        credential_status status
        timestamptz expires_at
    }
    project {
        text name UK
    }
    project_member {
        access_level access_level
    }
    flow_member {
        access_level access_level
    }
    flow {
        text name
        flow_status status
    }
    flow_version {
        int version
        uuid random_id UK
        flow_version_status status
        boolean context_propagation_enabled
        boolean shares_requests
        bigint longest_run_ms
        bigint revision
    }
    stage {
        uuid stage_key
        text name
        storage_policy storage_policy
        bigint ttl_ms
        text_array context_keys
    }
    stage_identifier {
        text request_matcher
        flow_resolution_policy resolution_policy
        text lookup_params
        text index_params
    }
    stage_validator {
        bigint delay_min_ms
        bigint delay_max_ms
        int repeat_min
        int repeat_max
        text request_validator
        text response_validator
    }
    flow_setting {
        enforcement_mode enforcement_mode
        boolean enabled
        timestamptz started_at
        timestamptz waiting_since
        bigint waiting_publication_id
        bigint revision
    }
    flow_setting_audience {
        text audience_id
        bigint previous_version_id
        enforcement_mode previous_enforcement_mode
        bigint fallback_version_id
    }
    flow_version_delivery {
        text audience_id
        timestamptz kept_until
    }
    audit_event {
        timestamptz at
        text action
        audit_actor actor_type
        inet address
        text object_type
        bigint object_id
        jsonb changes
    }
    flow_publication {
        bigint setting_id
        text comment
    }
```

## People and access

| Table | Meaning |
|---|---|
| `app_user` | An account. It is never deleted, only made inactive, so that the history keeps its names. `authentication_version` rises when the password, role or status changes, or an administrator changes the email address, which ends all sessions. `issuer` and `subject` identify the person at the identity provider; such an account has no password. `emergency` marks an administrator who keeps a password while single sign-on is on |
| `project` | A group of flows |
| `project_member` | Someone's level in a project, which covers all of its flows |
| `flow_member` | Someone's level in a single flow. When there is also one for the project, the higher level counts |
| `agent_token` | Lets a coding agent act for a person, for at most 90 days. It is never deleted, because the history names it. It ends when the `authentication_version` of the person changes. When the person agreed in the browser, `token_hash` changes every hour, `access_expires_at` is the end of this hour, and `refresh_hash` belongs to what renews it. `client_name` is what the program calls itself. `reads_audit_log` is only set when an administrator allowed it, and only counts while they are one. `revoked_by` is null when Guardian ended the token itself |
| `agent_token_project` | The projects that a token is limited to, with all of their flows. `all_flows` in `agent_token` says that there is no limit, so a token whose only project or flow was deleted reaches nothing |
| `agent_token_flow` | The single flows that a token is limited to, in addition to those of its projects. A flow stays in here when it is moved to another project |

## Services and environments

| Table | Meaning |
|---|---|
| `environment` | Development, Production, or a staging environment. Development and Production exist once and are always active. In a `protected` one, only managers and administrators change something. Production always is protected, whatever the column says, and Development never |
| `service` | A backend service that uses the SDK. Its name is part of every signed request, so it cannot change |
| `service_credential` | The secret with which a service signs its requests in one environment, encrypted with the master key. Each service has at most one active credential per environment. A rotated one keeps working until `expires_at` |
| `service_allowed_network` | From where a service may use its credentials in an environment. Without rows, it may do so from everywhere |
| `project_service` | A service that the flows of a project may use |

## Flows

| Table | Meaning |
|---|---|
| `flow` | A business process |
| `flow_version` | A saved state of a flow. A draft can change, a finalized version never does. SDKs and runs only know its `random_id`, because the numbers of `id` start again after a restore. A draft gets a new one when it is finalized. `shares_requests` says that another flow of the project can allow a request for which this one has no run. `revision` detects conflicting edits. `saved_by_session_id` and `saved_edit_revision` name the save that wrote it last, so that a repeated save is recognised. `modified_by_agent_id` is set when an agent saved it last, and null again when a person does |
| `stage` | A step, which is a request to one service. `stage_key` stays the same from version to version, so versions can be compared. `storage_policy`, `ttl_ms` and `context_keys` describe the run after the step: whether the client of the user keeps it (`CLIENT`) or a store of the services (`SERVER`), for how long, and which values it keeps. A run ends at the latest 30 days after it started. A finalized version from before this rule can have a longer `ttl_ms`. It stays as it is, and the SDK ends its runs in time |
| `stage_identifier` | How a request is recognised as this step, and how its run is found |
| `stage_validator` | When and how often the step may happen, and what its request and response must look like |
| `stage_connector` | Which step may follow which |

## Publishing

| Table | Meaning |
|---|---|
| `flow_setting` | Which version runs in an environment, in which mode, and whether it is on. In the mode `CONTEXT_ONLY`, a flow that is on runs and passes values on, but checks nothing. Without `started_at`, the version still [waits](#a-version-that-waits). `published_by_agent_id` and `modified_by_agent_id` name the token when an agent did it |
| `flow_setting_audience` | Who the setting is for: audiences, or the empty ID for the whole environment. It also has what was there before the version of the setting |
| `flow_version_delivery` | The versions that services can load in an environment, for the whole of it or for an audience. A version is delivered while a setting names it, and otherwise until `kept_until`: as long as its runs can last after new runs stopped using it, and a day more. It has no entity on purpose: `VersionDeliveryRepository` writes and reads it with SQL for whole sets of rows |
| `flow_publication` | The history. `published_by_agent_id` names the token when an agent did it. Each entry has the state of a setting before and after a change. The first entry of a setting has no state before, and the entry of its removal has none after. `setting_id` is not a foreign key, because the entries stay when the setting is removed |

### A version that waits

A version starts when all connected instances have it and can use it. The columns mean something else before and after that:

| Column | While the version waits | After the start |
|---|---|---|
| `flow_setting.started_at` | Null | When it started |
| `flow_setting.waiting_since` | When it was published | Stays, to say who went away in between |
| `flow_setting.waiting_publication_id` | The first entry of the history that waits. Cancelling goes back to its state before | Null |
| `flow_setting_audience.previous_version_id` | What new runs use now. Null when the flow does not run | What an instance uses that cannot use the version |
| `flow_setting_audience.previous_enforcement_mode` | The mode of that version. The less strict one of both applies | Null |
| `flow_setting_audience.fallback_version_id` | What an instance uses that cannot use the previous version | Null |

- A setting starts as a whole. So a new audience waits together with those that already run the version.
- When a setting for audiences becomes one for the whole environment, it keeps a row for each of them until the start, next to the one with the empty ID. Otherwise the flow would stop for them until everybody else has the version. The API does not show them as audiences of the setting, only in `newRuns`.
- The start does not change `revision`, so nobody who edits the setting at that moment has a conflict.
- `flow_version.longest_run_ms` is calculated when a version is finalized: the longest way through the stages, each with its TTL times its repetitions. A loop, or a stage that can repeat without a limit, has 30 days, which no run exceeds.

### Indexes

Each index costs time and space with every version and publication, so there is one only when a query needs it. They were compared with all statements that the tests send, on a database with 10,000 flows, 200,000 versions and 1.2 million stages. There, a service gets its flows in 7 ms.

They were measured again with 1,000 flows of 50 versions, 200 instances, and 250 flows for each service. PostgreSQL reads what an instance needs in about 5 ms. The connections of the server switch its JIT compiler off, because that alone took 30 ms each time. Looking for versions that wait takes about 1 ms when none does, and 0.3 seconds when 1,000 do.

These look superfluous, but are not:

| Index | Why it stays |
|---|---|
| `flow_version (flow_id, id)`, `stage (flow_version_id, id)`, `flow_setting (id, flow_id, environment_id)` | Foreign keys refer to them. They guarantee that a setting only names a version of its own flow, and a connector only stages of its own version |
| `stage (flow_version_id, stage_key)` | Guarantees that a version has each key once |
| `stage_connector (flow_version_id, to_stage_id)` | Finds the connectors of a version, and those that lead to a stage when a draft is saved. Those that begin at a stage are in the primary key |
| `flow_setting (environment_id)` | Finds flows with the same requests, before publishing |
| `flow_setting (id)` where `started_at` is null | Guardian looks for versions that wait every 2 seconds |
| `flow_publication (environment_id)` where there are audiences | Suggests the names of audiences |

These have none on purpose:

- What refers to a token of an agent or to a user, because neither is ever deleted.
- The environment in `flow_publication` and `flow_version_delivery`. Only deleting an environment looks for it, which takes about 30 ms with half a million publications.
- Which flows use a service, for its page and before it is deactivated. That reads all settings, and takes about 0.1 seconds for 10,000 flows.

## Audit log

| Table | Meaning |
|---|---|
| `audit_event` | Who did what, when and from where. `actor_id` is the person, and `actor_type` says whether a coding agent acted for them, with `agent_token_id`. When Guardian acted itself, `system_part` says which part of it. It is null in entries from before it existed. `affected_user_id` is whose account or access changed. `object_id` and `environment_id` are not foreign keys, because the entry stays when the object is deleted. For publications, `publication_id` refers to `flow_publication`, which has the details, so they are not stored twice |

- The names in the answers of the API are those of today. For something that was deleted, the name comes from the entry about its deletion, which is the last one of the object and so removed last. So every `…_DELETED` action keeps the `name` in `changes`.
- Entries are never changed. `remove_audit_events(before)` is the only way to remove them, and never the last 30 days.
- `changes` never has values for descriptions and names of people, and secrets do not appear at all. The owner of the tables can disable the triggers, so they protect against mistakes and not against the owner.

The times are stored, not calculated from the history, because a delivery has to be fast and must not change by itself. They belong to an audience and not to the setting, because an audience that joins a setting may still have to load its version. Each audience has its own row, so the primary key is enough to keep it in one setting.

## What the database guarantees

The server checks these rules first and explains what is wrong. The database enforces them as well, so that a bug or a manual change does not break them by accident. They do not stop the owner of the tables, who can switch triggers off.

- An active account has a password or belongs to a person at the identity provider, but never both. An emergency account is an administrator with a password.
- A finalized version, its stages and its connectors do not change. Its `random_id` is never used again.
- Entries of the history are neither changed nor deleted.
- `TRUNCATE` is refused for the tables of versions, of the history and of the audit log, also when it would only get there from another table.
- An archived flow is switched off everywhere.
- A setting only refers to a finalized version of its own flow. The same goes for `previous_version_id` and `fallback_version_id` of its audiences.
- A flow has one setting for the whole environment at most, and an audience belongs to one of its settings at most.
- A setting is always for somebody: the whole environment or at least one audience.
- Production and other protected environments are not divided into audiences.
- The name of a service never changes.
- The allowed networks of a service in an environment do not overlap, and none has bits set after its prefix.
- Connectors only join stages of the same version.
- A token of an agent has an end, and an entry of the audit log names a token exactly when an agent acted.

Triggers enforce the rules that a constraint cannot express.
