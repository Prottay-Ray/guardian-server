package io.github.prottayray.guardian.server.support;

import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

// The example flow from the specification.
public final class BookingFlow {

    public static final UUID CREATE = new UUID(0, 1);
    public static final UUID INITIATE = new UUID(0, 2);
    public static final UUID PROCESS = new UUID(0, 3);
    public static final UUID VERIFY = new UUID(0, 4);
    public static final UUID COMPLETE = new UUID(0, 5);

    private BookingFlow() {}

    public static FlowGraph graph(long serviceId) {
        List<StageNode> stages = List.of(
                createBooking(serviceId),
                initiatePayment(serviceId),
                processPayment(serviceId),
                verifyPayment(serviceId),
                completeBooking(serviceId));
        List<Connector> connectors = List.of(
                new Connector(CREATE, INITIATE),
                new Connector(INITIATE, PROCESS),
                new Connector(PROCESS, VERIFY),
                new Connector(VERIFY, COMPLETE));
        return new FlowGraph(true, false, stages, connectors);
    }

    // Every stage finds its run through the cookie, because lookups need the context.
    public static FlowGraph graphWithoutContext(long serviceId) {
        FlowGraph graph = graph(serviceId);
        List<StageNode> stages = graph.stages().stream()
                .map(stage -> stage.stageKey().equals(CREATE)
                        ? stage
                        : withIdentifier(
                                stage,
                                new IdentifierSpec(
                                        stage.identifier().requestMatcher(), ResolutionPolicy.COOKIE_ONLY, null, null)))
                .toList();
        return new FlowGraph(false, false, stages, graph.connectors());
    }

    private static StageNode createBooking(long serviceId) {
        IdentifierSpec identifier = new IdentifierSpec(matcher("/bookings"), ResolutionPolicy.INITIALIZE, null, null);
        return withStorage(stage(CREATE, serviceId, "Create booking", identifier), StoragePolicy.CLIENT, 300_000L);
    }

    private static StageNode initiatePayment(long serviceId) {
        String index = "{\"booking_user\": [context.bookingId, context.userId]}";
        IdentifierSpec identifier = new IdentifierSpec(matcher("/payments"), ResolutionPolicy.COOKIE_ONLY, null, index);
        return withStorage(stage(INITIATE, serviceId, "Initiate payment", identifier), StoragePolicy.SERVER, 900_000L);
    }

    private static StageNode processPayment(long serviceId) {
        String lookup = "{\"booking_user\": [request.body.bookingId, request.body.userId]}";
        String index = "{\"payment\": [context.paymentId]}";
        IdentifierSpec identifier =
                new IdentifierSpec(matcher("/payments/process"), ResolutionPolicy.IDENTIFIER_ONLY, lookup, index);
        return withStorage(stage(PROCESS, serviceId, "Process payment", identifier), StoragePolicy.SERVER, 1_800_000L);
    }

    private static StageNode verifyPayment(long serviceId) {
        String lookup = "{\"payment\": [request.body.paymentId]}";
        IdentifierSpec identifier =
                new IdentifierSpec(matcher("/payments/verify"), ResolutionPolicy.IDENTIFIER_ONLY, lookup, null);
        return withStorage(stage(VERIFY, serviceId, "Verify payment", identifier), StoragePolicy.SERVER, 300_000L);
    }

    private static StageNode completeBooking(long serviceId) {
        IdentifierSpec identifier =
                new IdentifierSpec(matcher("/bookings/complete"), ResolutionPolicy.COOKIE_ONLY, null, null);
        return stage(COMPLETE, serviceId, "Complete booking", identifier);
    }

    public static FlowGraph withStage(FlowGraph graph, UUID key, UnaryOperator<StageNode> change) {
        List<StageNode> stages = graph.stages().stream()
                .map(stage -> stage.stageKey().equals(key) ? change.apply(stage) : stage)
                .toList();
        return new FlowGraph(graph.contextPropagationEnabled(), graph.sharesRequests(), stages, graph.connectors());
    }

    public static FlowGraph sharingRequests(FlowGraph graph) {
        return new FlowGraph(graph.contextPropagationEnabled(), true, graph.stages(), graph.connectors());
    }

    public static FlowGraph withConnector(FlowGraph graph, UUID from, UUID to) {
        List<Connector> connectors = new ArrayList<>(graph.connectors());
        connectors.add(new Connector(from, to));
        return new FlowGraph(graph.contextPropagationEnabled(), graph.sharesRequests(), graph.stages(), connectors);
    }

    public static StageNode withService(StageNode stage, long serviceId) {
        return new StageNode(
                stage.stageKey(),
                serviceId,
                stage.name(),
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                stage.positionX(),
                stage.positionY(),
                stage.identifier(),
                stage.validator());
    }

    public static StageNode withIdentifier(StageNode stage, IdentifierSpec identifier) {
        return new StageNode(
                stage.stageKey(),
                stage.serviceId(),
                stage.name(),
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                stage.positionX(),
                stage.positionY(),
                identifier,
                stage.validator());
    }

    public static StageNode withValidator(StageNode stage, ValidatorSpec validator) {
        return new StageNode(
                stage.stageKey(),
                stage.serviceId(),
                stage.name(),
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                stage.positionX(),
                stage.positionY(),
                stage.identifier(),
                validator);
    }

    public static StageNode withStorage(StageNode stage, StoragePolicy policy, Long ttlMs) {
        return new StageNode(
                stage.stageKey(),
                stage.serviceId(),
                stage.name(),
                policy,
                ttlMs,
                stage.contextWhitelist(),
                stage.positionX(),
                stage.positionY(),
                stage.identifier(),
                stage.validator());
    }

    public static StageNode withName(StageNode stage, String name) {
        return new StageNode(
                stage.stageKey(),
                stage.serviceId(),
                name,
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                stage.positionX(),
                stage.positionY(),
                stage.identifier(),
                stage.validator());
    }

    private static StageNode stage(UUID key, long serviceId, String name, IdentifierSpec identifier) {
        return new StageNode(key, serviceId, name, null, null, null, 0.0, 0.0, identifier, null);
    }

    private static String matcher(String path) {
        return "request.method == \"POST\" && request.path == \"" + path + "\"";
    }
}
