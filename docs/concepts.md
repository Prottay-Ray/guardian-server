# Concepts

**Environments** belong to the whole organisation. Development and Production exist once and keep their names. Staging environments can be added, renamed and removed by an administrator.

An environment can be **protected**. Then only managers and administrators change what runs there, coding agents never do, and it is not split into audiences. Production always is protected and Development never. Administrators decide it for the others, for example for a second region that real users have.

**Services** have separate credentials for each environment, and can be limited to [allowed networks](configuration.md#allowed-networks).

**Projects** contain flows and the services that these flows may use. The first project is "Main", and it can be renamed.

**Publishing** creates a setting: the version, the enforcement mode, and whether the flow is on. Every environment has its own settings, so the same version can run in `ENFORCE` in staging and in `MONITOR` in production.

**Audiences** separate teams that share an environment. Outside protected environments, a setting can be limited to a list of audience IDs. An SDK that sends one of them uses this setting. Every other SDK uses the setting for the whole environment.

[docs/data-model.md](data-model.md) describes how all of this is stored.

## Access

An account is an administrator or a member. Members only see projects and flows they were added to. Access to a project covers all of its flows, and the higher level counts.

| Can do | Viewer | Editor | Manager | Administrator |
|---|---|---|---|---|
| See flows, versions and history | ✓ | ✓ | ✓ | ✓ |
| Create and edit flows, finalize, delete drafts | | ✓ | ✓ | ✓ |
| Publish, start or cancel a version that waits, except in protected environments | | ✓ | ✓ | ✓ |
| The same in protected environments such as Production, archive and move flows, manage people | | | ✓ | ✓ |
| Create, change and delete projects | | | ✓ | ✓ |
| Assign services to projects | | | | ✓ |
| Manage accounts, services, credentials and environments, read the audit log | | | | ✓ |

- `GET …/projects/{id}/members` and `…/flows/{id}/members` list the people who were added there. `…/access` lists everyone who can see the project or flow, with each reason: `ADMINISTRATOR`, `PROJECT` or `FLOW`. Both need the level Manager.
- A flow can block requests of its services, so only administrators decide which services a project may use. Members see the services of their projects, and for each of them the names of all projects that use it. `GET …/services/{id}/usage` also names all flows that check its requests, with their environments, audiences and mode. That is true for flows that the caller cannot open, and then it names up to three Managers to ask. `monitoredByService` says that a flow should block, but the service [only monitors it](monitoring.md#connected-instances). It says nothing about the stages and versions of these flows.
- A service cannot be deactivated or taken away from a project while a flow that uses it is on. The same goes for a version that was replaced, for as long as its runs can last and a day more, because they still use it and somebody may have to go back to it. The answer `SERVICE_STILL_DELIVERED` names these versions, and an administrator who does not want to wait sends `evenIfDelivered`.
- A coding agent has less than the rights of its person. An administrator can let it [read the audit log](coding-agents.md#reading-the-audit-log).
- Something the caller cannot see is answered with 404. Something they can see but not change is answered with 403 and the `requiredLevel`.
