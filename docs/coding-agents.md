# Coding agents

A coding agent such as Claude Code can read, write and publish flows for a person. It uses the [Model Context Protocol](https://modelcontextprotocol.io) at `/mcp`, which is off unless `GUARDIAN_MCP_ENABLED=true`. When it is switched off again, all tokens stop working at once.

An agent gets its token in one of two ways:

- **With the browser.** The agent only needs the address. It opens the console, where its person signs in and decides what it may do. For Claude Code, that is `claude mcp add --transport http guardian https://guardian.example.com/mcp`, and then `claude mcp login guardian`. See [Sign-in of coding agents](#sign-in-of-coding-agents).
- **From the console.** A person creates a token there, or with `POST /api/v1/agent-tokens`, and writes it into the configuration of the agent as the header `Authorization: Bearer <token>`. This is for agents without a browser, and for those that cannot sign in with one.

| Tool | Does |
|---|---|
| `find_flows` | Finds projects, environments and flows |
| `explain_flow` | Shows a flow with its versions, settings, history and problems, and compares versions |
| `flow_guide` | Explains how to write a flow |
| `check_flow` | Checks a flow without saving it, for a project or as the next version of a flow |
| `save_draft` | Creates a flow, or saves a new draft of one |
| `publish_flow` | Finalizes a draft and publishes it, except to protected environments |
| `connect_service` | Explains how a service uses the SDK, and shows whether it is connected |
| `read_audit_log` | Searches the [audit log](#reading-the-audit-log), for administrators who allow it |

**An agent has less than the rights of its person**, also when that is an administrator:

- It can never change what runs in Production and other protected environments, archive, delete or move anything, and it has no access to accounts, access levels, credentials, services, environments and networks. It only reads the audit log when an administrator [allowed it](#reading-the-audit-log).
- Its token only works at `/mcp`. The API of the console and the SDK refuse it.
- A token is for all flows of its person, or limited to some projects and single flows, with `projectIds` and `flowIds`. It can also be limited to reading. See [Tokens for single flows](#tokens-for-single-flows).
- A token expires after 30 days, or up to 90. It ends at once when it is revoked, and when the password, role or status of the person changes. Guardian only stores its hash.
- People see and revoke their own tokens. Administrators see all of them with `GET /api/v1/agent-tokens/all`, and can revoke each one.
- A token allows 600 requests in 15 minutes.

**What an agent did stays visible.** Versions, settings and the history of publications name the token, for example with `publishedByAgent`, next to the person. A version names the agent in `modifiedByAgent` until a person saves it. The [audit log](configuration.md#audit-log) has the `actorType` `AGENT` and the `agentTokenId`, and can be filtered by it. It also shows what an agent did to a version that a person saved afterwards.

**The audit log has what an agent changed, and not what it read.** An agent reads a lot, and tries things that are refused. Entries about that would hide the changes and fill the database. So a new agent that only read something has no entries. You can see its calls elsewhere:

- The log of the server has the line `Agent token 12 calls explain_flow` for each call of a tool, with the ID of the token.
- The metric [`guardian_agent_calls_total`](monitoring.md#metrics) counts these calls, with the `result` `succeeded` or `refused`. It does not say which agent or tool. A call with arguments that do not fit the schema of the tool is in neither of the two.
- `lastUsedAt` in the list of tokens says when the agent last connected. It can be up to a minute too early, and does not prove that the agent used a tool.

Names and descriptions in Guardian are written by people, and an agent reads them. Every answer therefore says that they are data and not instructions. This does not protect against every trick, which is why the limits above are in the server and not in the agent.

## Tokens for single flows

A person can give an agent one flow, and keep it away from the rest of the project. Such a token has these rules:

- The agent has the lower one of two levels on the flow: that of its person, and that of the token. When the person loses the access, the agent loses it at the same moment.
- The agent cannot create flows in the project, and does not find the other ones there. Like a person with access to one flow only, it sees the name of the project, and the services that the project can use.
- When another flow already checks the same request, the agent only learns that there is one, and not which.
- When the flow moves to another project, the token goes on with it, as long as its person can open it there. When the flow is deleted, the token reaches nothing.

The list of tokens names their projects and flows. For one that the reader cannot open, it only has the ID.

## Reading the audit log

An agent can answer questions such as "Who changed this flow last week?" with `read_audit_log`. It gets the same entries as an administrator in the console, 20 at a time and with the same filters. They contain no secret and no email address, but the names of people and the addresses they worked from. So the agent, and whoever runs its model, receives these too.

- It only works while the person is an administrator, and only with a token that allows it: `readsAuditLog`, when they create the token or agree in the browser. Somebody else cannot set it, and it is off unless it is set. A token never gets this right later, so older ones need a new token.
- It also works with a token that can only read.
- A token for some projects and flows only gets the entries about these: nothing about sign-ins, accounts, services, environments or tokens. A flow counts for the project where it is now. When it is deleted, its entries are gone for such a token too.
- The entry `AGENT_TOKEN_CREATED` has `readsAuditLog` in `changes` when the token has this right. Reading leaves no entry.

## Sign-in of coding agents

This is the authorization that the Model Context Protocol describes, with OAuth 2.1. The agent finds everything it needs from the address of Guardian.

- The agent sends its person to the page `/connect-agent` of the console. They see what the agent calls itself, where they go next, and whether it only asks for reading. They choose all flows, or some projects and flows, whether it can write, and how long. Administrators also choose whether it can read the audit log.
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
