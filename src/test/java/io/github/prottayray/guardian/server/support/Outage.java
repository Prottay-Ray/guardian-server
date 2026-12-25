package io.github.prottayray.guardian.server.support;

import java.util.function.Supplier;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;

// A container that takes connections but does not answer.
public final class Outage {

    private Outage() {}

    public static <T> T of(GenericContainer<?> container, Supplier<T> calls) {
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(container.getContainerId()).exec();
        try {
            return calls.get();
        } finally {
            docker.unpauseContainerCmd(container.getContainerId()).exec();
        }
    }
}
