# Security

## Reporting a vulnerability

Please report vulnerabilities privately, not in a public issue. Open the **Security** tab of this repository on GitHub and choose **Report a vulnerability**.

Describe what an attacker can do, the version, and the steps to reproduce it. Leave out real secrets and personal data.

We aim to answer within 5 working days. When the report is confirmed, we agree with you on a date to publish the fix and the advisory, and name you in it if you like.

## Supported versions

| Version | Security fixes |
|---|---|
| Newest minor version of the newest major version | Yes |
| Everything older | No, please update |

Guardian has not been released yet. Until 1.0.0, only the newest commit on `main` gets fixes.

## What to know when running Guardian

The token of a [coding agent](https://github.com/Prottay-Ray/guardian/blob/main/docs/agents/tools-and-limits.md) is a secret of its person. Its limits hold in the server, whatever the agent is told to do. A way around them is a vulnerability.

The documentation describes the [master key](https://github.com/Prottay-Ray/guardian/blob/main/docs/operate/secrets.md#the-master-key), the [passwords](https://github.com/Prottay-Ray/guardian/blob/main/docs/reference/api.md#passwords) and the [signatures of SDK requests](https://github.com/Prottay-Ray/guardian/blob/main/docs/reference/sdk-api.md#sdk). A vulnerability in a library that Guardian uses is handled like one in Guardian itself.
