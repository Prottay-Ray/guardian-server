# Connect a service with the Java SDK

The SDK needs Java 17 or later and a Servlet application with Spring Boot 3.5 or 4. It has the same version as Guardian.

1. Add the dependency. It is the only one, unless a stage of a flow uses `SERVER` storage.

   ```kotlin
   implementation("io.github.prottay-ray:guardian-spring-boot-starter:<version>")
   ```

2. Set these properties. The name has to be the one of the service in Guardian. `connections` is only in the answer when you call `connect_service` with `serviceId`.

   ```properties
   spring.application.name=<name of the service>
   guardian.server-url=<connections.serverUrl. Ask the user when it is null>
   guardian.credential-id=<ask the user>
   ```

3. Two secrets come from environment variables. Never write them into a file of the project, and do not ask the user to paste them into the conversation.

   | Variable | Value |
   |---|---|
   | `GUARDIAN_CREDENTIAL_SECRET` | The secret of the credential |
   | `GUARDIAN_KEYS_K1` | A key that protects the cookies, from `openssl rand -base64 32`. All services of a flow need the same one, and every environment its own |

4. When a stage uses `SERVER` storage, add `io.lettuce:lettuce-core` and set `guardian.redis.host`. All services of a flow need the same Redis. Its password belongs in `GUARDIAN_REDIS_PASSWORD`.

Every request that is a stage of a published flow is then checked, without changes to the code. To carry values from one request to the next, inject `FlowContext` and use `put` and `get`.

## What a person has to do in the console

You cannot do these steps, so tell the user about them:

- An administrator adds the service, when it does not exist yet, and assigns it to the project.
- An administrator creates a credential for the service in the environment. The console shows its ID and its secret once.

Afterwards, `connections` says whether instances of the service reach Guardian.
