package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.prottayray.guardian.server.GuardianServerApplication;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.FlowStatus;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.AgentAccess;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.FlowSelection;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.requestdto.AllowedNetworkRequest;
import io.github.prottayray.guardian.server.requestdto.CancelPublicationRequest;
import io.github.prottayray.guardian.server.requestdto.ChangePasswordRequest;
import io.github.prottayray.guardian.server.requestdto.CreateAgentTokenRequest;
import io.github.prottayray.guardian.server.requestdto.CreateEnvironmentRequest;
import io.github.prottayray.guardian.server.requestdto.CreateProjectRequest;
import io.github.prottayray.guardian.server.requestdto.CreateServiceRequest;
import io.github.prottayray.guardian.server.requestdto.CreateUserRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.ImportFlowRequest;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.RemoveSettingRequest;
import io.github.prottayray.guardian.server.requestdto.ReplaceGraphRequest;
import io.github.prottayray.guardian.server.requestdto.ReplaceNetworksRequest;
import io.github.prottayray.guardian.server.requestdto.SaveRequest;
import io.github.prottayray.guardian.server.requestdto.StartVersionRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateEnvironmentRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateFlowRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateProjectRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateServiceRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateUserRequest;
import io.github.prottayray.guardian.server.responsedto.ManagedServiceResponse;
import io.github.prottayray.guardian.server.service.AgentConnectionService;
import io.github.prottayray.guardian.server.service.AgentTokenService;
import io.github.prottayray.guardian.server.service.AllowedNetworkService;
import io.github.prottayray.guardian.server.service.AuditService;
import io.github.prottayray.guardian.server.service.CredentialService;
import io.github.prottayray.guardian.server.service.EditorSaveService;
import io.github.prottayray.guardian.server.service.EditorSessionService;
import io.github.prottayray.guardian.server.service.EnvironmentService;
import io.github.prottayray.guardian.server.service.FlowImportService;
import io.github.prottayray.guardian.server.service.FlowMemberService;
import io.github.prottayray.guardian.server.service.FlowPublicationService;
import io.github.prottayray.guardian.server.service.FlowService;
import io.github.prottayray.guardian.server.service.FlowSettingService;
import io.github.prottayray.guardian.server.service.ManagedServiceService;
import io.github.prottayray.guardian.server.service.MasterKeyService;
import io.github.prottayray.guardian.server.service.PasswordLinkDeliveryService;
import io.github.prottayray.guardian.server.service.PasswordService;
import io.github.prottayray.guardian.server.service.ProjectAssignmentService;
import io.github.prottayray.guardian.server.service.ProjectMemberService;
import io.github.prottayray.guardian.server.service.ProjectService;
import io.github.prottayray.guardian.server.service.PublicationCancelService;
import io.github.prottayray.guardian.server.service.SessionService;
import io.github.prottayray.guardian.server.service.SignInAuditService;
import io.github.prottayray.guardian.server.service.UserService;
import io.github.prottayray.guardian.server.service.VersionStartService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/*
 * The token of a coding agent does nothing outside its scope, also when somebody adds an endpoint or a service and does
 * not think of agents. These tests fail then, and ask for a decision.
 */
class AgentLimitsTest extends FlowIntegrationTest {

    private static final Set<String> WITHOUT_SIGN_IN = Set.of(
            "GET " + ApiPaths.CSRF,
            "GET " + ApiPaths.AUTH_OPTIONS,
            "POST " + ApiPaths.FORGOT_PASSWORD,
            "POST " + ApiPaths.SET_PASSWORD,
            "POST " + ApiPaths.SET_PASSWORD_CHECK,
            "POST " + ApiPaths.SSO_LOGOUT);

    // What agents may change, or what these two methods consist of. AgentToolsTest covers them.
    private static final Set<String> OPEN_TO_AGENTS = Set.of(
            "AgentDraftService.saveDraft",
            "AgentPublicationService.publish",
            "AgentPublicationWriter.publish",
            "EditorVersionService.persist",
            "EditorSessionFactory.nextExpiry",
            "FlowPublicationService.publish",
            "FlowPublicationService.update",
            "FlowSettingService.publish",
            "FlowSettingService.startReady",
            "FlowSettingService.update");

    /*
     * They change nothing that lasts, or only work for somebody who is not signed in, an SDK or the server itself. No
     * tool uses them, which ArchitectureTest checks.
     */
    private static final Set<String> NOT_FOR_SOMEBODY_SIGNED_IN = Set.of(
            "ActorNameService.find",
            "AgentAuthenticationService.authenticate",
            "AgentClientDocumentService.read",
            "AgentClientService.encode",
            "AgentClientService.find",
            "AgentClientService.parse",
            "AgentClientService.readsDescriptions",
            "AgentClientService.register",
            "AgentConnectionService.ask",
            "AgentConnectionService.describe",
            "AgentConnectionService.findCode",
            "AgentGrantEndingService.endByProgram",
            "AgentGrantEndingService.endStolen",
            "AgentGrantService.findBySecret",
            "AgentGrantService.findRenewable",
            "AgentGrantService.issue",
            "AgentGrantService.refuse",
            "AgentGrantService.renew",
            "AgentTokenResponseAssembler.forTokens",
            "AgentTokenResponseAssembler.toResponse",
            "AuditRetentionService.removeOldEvents",
            "BootstrapAdminService.run",
            "ConfigurationAssembler.assemble",
            "EmailService.isEnabled",
            "EmailService.send",
            "EmergencyAdminService.run",
            "ExpressionWorkService.requireRunning",
            "ExpressionWorkService.enter",
            "ExpressionWorkService.leave",
            "ExpressionWorkService.run",
            "FlowFileReader.read",
            "FlowGraphReader.read",
            "FlowGraphReader.readAll",
            "FlowHealthService.find",
            "FlowListService.list",
            "InstanceReportService.find",
            "FlowResponseAssembler.forFlows",
            "FlowResponseAssembler.toResponse",
            "MeterService.setWaiting",
            "SettingRolloutService.summarize",
            "VersionReadinessService.find",
            "VersionReadinessService.keepListening",
            "VersionStartService.startReady",
            "WaitingVersionService.startAllReady",
            "WaitingVersionService.startReady",
            "FlowTryService.tryVersion",
            "FlowTryService.tryWorkingCopy",
            "FlowValidationService.requireFinalizable",
            "FlowValidationService.requireStorable",
            "FlowValidationService.validate",
            "ForgotPasswordService.options",
            "ForgotPasswordService.request",
            "MasterKeyRing.activeKey",
            "MasterKeyRing.find",
            "MasterKeyRing.getActiveKeyId",
            "MasterKeyRing.ids",
            "MasterKeyRing.statusOf",
            "MeterService.countAgentCall",
            "MeterService.countEmail",
            "MeterService.countOverload",
            "MeterService.countSdkRejection",
            "MeterService.countSignIn",
            "MeterService.countWithoutRedis",
            "MetricsEndpointService.isRunning",
            "MetricsEndpointService.start",
            "MetricsEndpointService.stop",
            "MonitoredSettingService.find",
            "PasswordEmailService.send",
            "PasswordLinkService.issue",
            "PasswordLinkService.issueOnRequest",
            "PasswordLinkService.issueWithCode",
            "PasswordRedemptionService.check",
            "PasswordRedemptionService.redeem",
            "PasswordResetService.sendLink",
            "PasswordService.reauthenticate",
            "AffectedInstanceService.countMonitoring",
            "AffectedInstanceService.findMonitoredFlowIds",
            "AffectedInstanceService.countUpdated",
            "AffectedInstanceService.find",
            "AffectedInstanceService.findPlanned",
            "AffectedInstanceService.findStates",
            "AffectedInstanceService.select",
            "ProjectResponseAssembler.toResponse",
            "ProjectResponseAssembler.toResponses",
            "PublicationResponseAssembler.forPublications",
            "PublicationResponseAssembler.settingsByFlow",
            "RateLimitService.check",
            "RateLimitService.reset",
            "RateLimitService.takeBack",
            "RedisOutageService.ask",
            "RedisOutageService.isRunning",
            "RedisOutageService.start",
            "RedisOutageService.stop",
            "RedisOutageService.wasReached",
            "RejectionLogService.record",
            "RejectionLogService.summarize",
            "SdkAuthenticationService.authenticate",
            "SdkInstanceService.findConnected",
            "SdkInstanceService.isKnown",
            "SdkInstanceService.list",
            "SdkInstanceService.recordRequest",
            "SdkInstanceService.summarize",
            "SecretEncryptionService.decrypt",
            "SecretEncryptionService.encrypt",
            "SecretEncryptionService.hasKeyOf",
            "SecretEncryptionService.isReadable",
            "SecretEncryptionService.keyIdOf",
            "ServiceFlowSettingService.find",
            "ServiceOverviewService.findUsage",
            "ServiceRolloutService.summarize",
            "ServiceUsageService.requireUnused",
            "SessionService.end",
            "SessionService.isValid",
            "SessionService.markAuthenticated",
            "SessionService.requireRecentAuthentication",
            "SessionService.startSso",
            "SignInAuditService.recordFailure",
            "SignInLimitService.check",
            "SignInLimitService.succeed",
            "SignInLimitService.takeBack",
            "SignInPolicyService.canSetPassword",
            "SignInPolicyService.canUsePassword",
            "SignInPolicyService.isOnlyWayIn",
            "SignInPolicyService.mustSignInAgain",
            "SignInPolicyService.requirePasswordChange",
            "SignInPolicyService.requirePasswordUse",
            "SsoAccountService.signIn",
            "SsoLogoutService.end",
            "SsoSignInService.signIn",
            "UserAccessService.requireAllowed",
            "UserAccessService.requireCreatable",
            "UserAccessService.resolve",
            "VersionResponseAssembler.forVersions",
            "VersionResponseAssembler.toResponse");

    @Autowired
    private ApplicationContext context;

    @Autowired
    @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping mappings;

    @Autowired
    private AgentConnectionService agentConnectionService;

    @Autowired
    private AgentTokenService agentTokenService;

    @Autowired
    private AllowedNetworkService allowedNetworkService;

    @Autowired
    private AuditService auditService;

    @Autowired
    private CredentialService credentialService;

    @Autowired
    private EditorSaveService editorSaveService;

    @Autowired
    private EditorSessionService editorSessionService;

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private FlowImportService flowImportService;

    @Autowired
    private FlowMemberService flowMemberService;

    @Autowired
    private FlowPublicationService flowPublicationService;

    @Autowired
    private FlowSettingService flowSettingService;

    @Autowired
    private PublicationCancelService publicationCancelService;

    @Autowired
    private VersionStartService versionStartService;

    @Autowired
    private FlowService flowService;

    @Autowired
    private ManagedServiceService managedServiceService;

    @Autowired
    private MasterKeyService masterKeyService;

    @Autowired
    private PasswordLinkDeliveryService passwordLinkDeliveryService;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private ProjectAssignmentService projectAssignmentService;

    @Autowired
    private ProjectMemberService projectMemberService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private SignInAuditService signInAuditService;

    @Autowired
    private UserService userService;

    private final MockHttpSession session = new MockHttpSession();
    private final Map<String, ThrowingCallable> refused = new LinkedHashMap<>();
    private Caller agent;
    private long flowId;
    private long versionId;
    private long settingId;
    private long draftFlowId;
    private long draftId;
    private long credentialId;
    private long memberId;
    private long tokenId;

    @BeforeEach
    void createEverything() {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = version.json().path("flowId").asLong();
        versionId = version.json().path("id").asLong();
        publish(version);
        settingId = setting(flowId, DEVELOPMENT).path("id").asLong();
        ApiClient.Response draft = save(openNewFlow("Draft"), 0);
        draftFlowId = draft.json().path("flowId").asLong();
        draftId = draft.json().path("id").asLong();
        memberId = createUser("member@guardian.test", "MEMBER");
        addToProject(MAIN, memberId, "VIEWER");
        admin.put("/api/v1/flows/" + flowId + "/members/" + memberId, Map.of("accessLevel", "VIEWER"));
        credentialId = admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT)
                .json()
                .path("credentialId")
                .asLong();
        tokenId = createToken(admin, Map.of()).path("token").path("id").asLong();
        long adminId = jdbc.sql("select id from app_user where role = 'ADMIN'")
                .query(Long.class)
                .single();
        agent = new Caller(adminId, 0, true, new AgentAccess(tokenId, false, false, null));
        sessionService.markAuthenticated(session);
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void whenTokenIsUsedOutsideOfTheTools_thenEveryEndpointRefusesIt() {
        String secret = createToken(admin, Map.of()).path("secret").asString();
        ApiClient client = anonymous();
        Set<String> accepted = endpoints()
                .filter(endpoint -> {
                    String[] parts = endpoint.split(" ");
                    String path = parts[1].replaceAll("\\{[^}]+}", "1");
                    return client.send(
                                            parts[0],
                                            path,
                                            "GET".equals(parts[0]) ? null : "{}",
                                            "application/json",
                                            Map.of("Authorization", "Bearer " + secret))
                                    .status()
                            != 401;
                })
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(accepted).containsExactlyInAnyOrderElementsOf(WITHOUT_SIGN_IN);
    }

    @Test
    void whenServiceCanChangeSomething_thenSomebodyDecidedAboutAgents() {
        describeRefused();
        List<String> decided = Stream.of(refused.keySet(), OPEN_TO_AGENTS, NOT_FOR_SOMEBODY_SIGNED_IN)
                .flatMap(Set::stream)
                .map(name -> name.replaceFirst(" .*", ""))
                .distinct()
                .toList();

        assertThat(decided).containsExactlyInAnyOrderElementsOf(changingMethods());
    }

    @Test
    void whenAgentOfAdministratorCallsAnyOtherService_thenNothingChanges() {
        describeRefused();
        SecurityContextHolder.getContext()
                .setAuthentication(new PreAuthenticatedAuthenticationToken(agent, null, List.of()));
        String before = everythingStored();

        refused.forEach((name, call) -> {
            Throwable thrown = catchThrowable(call);
            assertThat(thrown).as(name).isInstanceOf(ApiException.class);
            assertThat(((ApiException) thrown).getCode()).as(name).isEqualTo(ErrorCode.ACCESS_DENIED);
            assertThat(everythingStored()).as(name).isEqualTo(before);
        });
    }

    @Test
    void whenTokenIsLimitedToProject_thenListsOnlyHaveWhatBelongsToIt() {
        long other = createProject("Other");
        createUnassignedService("unused");
        assign(createService("shared"), other);
        ApiClient.Response version = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        publish(version, STAGING, "team-main");
        CursorPageRequest page = new CursorPageRequest(null, null);

        assertThat(environmentService.listAudiences(STAGING, agent).audienceIds())
                .containsExactly("team-main");
        assertThat(environmentService.listAudiences(STAGING, limitedTo(MAIN)).audienceIds())
                .containsExactly("team-main");
        assertThat(environmentService.listAudiences(STAGING, limitedTo(other)).audienceIds())
                .isEmpty();
        assertThat(managedServiceService.list(null, page, agent).items())
                .extracting(ManagedServiceResponse::name)
                .contains("booking", "shared", "unused");
        assertThat(managedServiceService.list(null, page, limitedTo(other)).items())
                .extracting(ManagedServiceResponse::name)
                .containsExactly("shared");
    }

    @Test
    void whenTokenIsLimitedToFlow_thenListsOnlyHaveWhatBelongsToIt() {
        ApiClient.Response other = finalizeNewFlow("Other", BookingFlow.graph(serviceId));
        publish(other, STAGING, "team-other");
        publish(finalizeNextVersion(flowId, BookingFlow.graph(serviceId)), STAGING, "team-main");
        createUnassignedService("unused");
        Caller limited = new Caller(
                agent.userId(),
                0,
                true,
                new AgentAccess(tokenId, false, false, new FlowSelection(Set.of(), Set.of(flowId))));

        assertThat(environmentService.listAudiences(STAGING, limited).audienceIds())
                .containsExactly("team-main");
        assertThat(projectService.list(limited).items()).isEmpty();
        assertThat(managedServiceService
                        .list(null, new CursorPageRequest(null, null), limited)
                        .items())
                .extracting(ManagedServiceResponse::name)
                .containsExactly("booking");
    }

    private Caller limitedTo(long projectId) {
        return new Caller(
                agent.userId(),
                0,
                true,
                new AgentAccess(tokenId, false, false, new FlowSelection(Set.of(projectId), Set.of())));
    }

    private void describeRefused() {
        describeAccounts();
        describeAgents();
        describeServicesAndEnvironments();
        describeProjects();
        describeFlows();
        describeStarts();
        describePublishingToProduction();
        describeEditorSessions();
    }

    private void describeAccounts() {
        refused.put(
                "UserService.create",
                () -> userService.create(new CreateUserRequest("x@guardian.test", "x", UserRole.MEMBER, false)));
        refused.put(
                "UserService.update",
                () -> userService.update(
                        memberId, new UpdateUserRequest("x", null, null, UserStatus.INACTIVE, null), session));
        refused.put("UserService.recordLogin", () -> userService.recordLogin(memberId));
        refused.put(
                "PasswordLinkDeliveryService.invite",
                () -> passwordLinkDeliveryService.invite(
                        new CreateUserRequest("x@guardian.test", "x", UserRole.ADMIN, false), session));
        refused.put("PasswordLinkDeliveryService.sendLink", () -> passwordLinkDeliveryService.sendLink(memberId));
        refused.put(
                "PasswordService.change",
                () -> passwordService.change(
                        agent.userId(), new ChangePasswordRequest(PASSWORD, "another-password"), session));
        refused.put("SignInAuditService.recordSignOut", () -> signInAuditService.recordSignOut(agent));
        refused.put(
                "AuditService.recordSeparately",
                () -> auditService.recordSeparately(
                        AuditEntry.of(AuditAction.SIGNED_IN, memberId), AuditOrigin.current()));
    }

    private void describeAgents() {
        refused.put(
                "AgentTokenService.create",
                () -> agentTokenService.create(new CreateAgentTokenRequest("x", null, null, null, null, null), agent));
        refused.put(
                "AgentConnectionService.approve",
                () -> agentConnectionService.approve(
                        "x", new CreateAgentTokenRequest("x", null, null, null, null, null), agent));
        refused.put("AgentConnectionService.deny", () -> agentConnectionService.deny("x", agent));
        refused.put("AgentTokenService.revoke", () -> agentTokenService.revoke(tokenId, agent));
    }

    private void describeServicesAndEnvironments() {
        refused.put("MasterKeyService.reEncrypt", () -> masterKeyService.reEncrypt(agent));
        refused.put(
                "ManagedServiceService.create",
                () -> managedServiceService.create(new CreateServiceRequest("x", null, null)));
        refused.put(
                "ManagedServiceService.update",
                () -> managedServiceService.update(serviceId, new UpdateServiceRequest("x", null, null, null)));
        refused.put("CredentialService.generate", () -> credentialService.generate(serviceId, STAGING));
        refused.put("CredentialService.rotate", () -> credentialService.rotate(serviceId, DEVELOPMENT, agent.userId()));
        refused.put(
                "CredentialService.revoke", () -> credentialService.revoke(serviceId, credentialId, agent.userId()));
        ServiceEnvironment target = new ServiceEnvironment(serviceId, DEVELOPMENT);
        refused.put(
                "AllowedNetworkService.replace",
                () -> allowedNetworkService.replace(
                        target,
                        new ReplaceNetworksRequest(
                                allowedNetworkService.list(target).revision(),
                                List.of(new AllowedNetworkRequest("10.0.0.0/8", null))),
                        agent.userId()));
        refused.put(
                "EnvironmentService.create",
                () -> environmentService.create(new CreateEnvironmentRequest("x", null, null)));
        refused.put(
                "EnvironmentService.update",
                () -> environmentService.update(
                        STAGING, new UpdateEnvironmentRequest(null, null, EntityStatus.INACTIVE, null)));
        refused.put("EnvironmentService.delete", () -> environmentService.delete(STAGING));
    }

    private void describeProjects() {
        refused.put("ProjectService.create", () -> projectService.create(new CreateProjectRequest("x", null), agent));
        refused.put(
                "ProjectService.update", () -> projectService.update(MAIN, new UpdateProjectRequest("x", null), agent));
        refused.put("ProjectService.delete", () -> projectService.delete(MAIN, agent));
        refused.put(
                "ProjectMemberService.grant",
                () -> projectMemberService.grant(MAIN, memberId, AccessLevel.MANAGER, agent));
        refused.put("ProjectMemberService.revoke", () -> projectMemberService.revoke(MAIN, memberId, agent));
        refused.put("ProjectAssignmentService.assign", () -> projectAssignmentService.assign(MAIN, serviceId, agent));
        refused.put(
                "ProjectAssignmentService.remove",
                () -> projectAssignmentService.remove(MAIN, serviceId, false, agent));
    }

    private void describeFlows() {
        refused.put(
                "FlowService.update",
                () -> flowService.update(flowId, new UpdateFlowRequest("x", null, null, null), agent));
        refused.put(
                "FlowService.update (archive)",
                () -> flowService.update(flowId, new UpdateFlowRequest(null, null, FlowStatus.ARCHIVED, null), agent));
        refused.put("FlowService.deleteDraft", () -> flowService.deleteDraft(draftFlowId, draftId, agent));
        refused.put(
                "FlowMemberService.grant", () -> flowMemberService.grant(flowId, memberId, AccessLevel.MANAGER, agent));
        refused.put("FlowMemberService.revoke", () -> flowMemberService.revoke(flowId, memberId, agent));
        refused.put(
                "FlowPublicationService.remove",
                () -> flowPublicationService.remove(
                        new SettingReference(flowId, DEVELOPMENT, settingId),
                        new RemoveSettingRequest(0L, null),
                        agent));
    }

    private void describeStarts() {
        SettingReference setting = new SettingReference(flowId, DEVELOPMENT, settingId);
        refused.put(
                "VersionStartService.startAnyway",
                () -> versionStartService.startAnyway(setting, new StartVersionRequest(0L), agent));
        refused.put(
                "PublicationCancelService.cancel",
                () -> publicationCancelService.cancel(setting, new CancelPublicationRequest(0L, null), agent));
        refused.put(
                "FlowSettingService.startAnyway",
                () -> flowSettingService.startAnyway(setting, new StartVersionRequest(0L), agent));
        refused.put(
                "FlowSettingService.cancel",
                () -> flowSettingService.cancel(setting, new CancelPublicationRequest(0L, null), agent));
        refused.put(
                "FlowSettingService.remove",
                () -> flowSettingService.remove(setting, new RemoveSettingRequest(0L, null), agent));
    }

    private void describePublishingToProduction() {
        refused.put(
                "FlowSettingService.publish (Production)",
                () -> flowSettingService.publish(
                        flowId, PRODUCTION, new PublishRequest(versionId, null, null, null, null), agent));
        refused.put(
                "FlowPublicationService.publish (Production)",
                () -> flowPublicationService.publish(
                        flowId, PRODUCTION, new PublishRequest(versionId, null, null, null, null), agent));
        refused.put(
                "FlowPublicationService.update (Production)",
                () -> flowPublicationService.update(
                        new SettingReference(flowId, PRODUCTION, settingId),
                        new UpdateSettingRequest(0L, versionId, List.of(), EnforcementMode.ENFORCE, true, null),
                        agent));
    }

    private void describeEditorSessions() {
        UUID own = UUID.fromString(openFlow(draftFlowId));
        SaveRequest request = new SaveRequest(0L);
        refused.put(
                "EditorSessionService.open",
                () -> editorSessionService.open(new OpenSessionRequest(flowId, null, null, null, null), agent));
        refused.put(
                "FlowImportService.open",
                () -> flowImportService.open(new ImportFlowRequest("{}", flowId, null, null, null, null), agent));
        refused.put("EditorSessionService.list", () -> editorSessionService.list(agent));
        refused.put("EditorSessionService.get", () -> editorSessionService.get(own, agent));
        refused.put(
                "EditorSessionService.replaceGraph",
                () -> editorSessionService.replaceGraph(own, new ReplaceGraphRequest(0L, FlowGraph.empty()), agent));
        refused.put("EditorSessionService.validate", () -> editorSessionService.validate(own, agent));
        refused.put("EditorSessionService.requireEditable", () -> editorSessionService.requireEditable(own, agent));
        refused.put("EditorSessionService.discard", () -> editorSessionService.discard(own, agent));
        refused.put("EditorSessionService.requireCurrent", () -> editorSessionService.requireCurrent(own, 0, agent));
        refused.put("EditorSaveService.save", () -> editorSaveService.save(own, request, agent));
        refused.put("EditorSaveService.finalizeVersion", () -> editorSaveService.finalizeVersion(own, request, agent));
    }

    private Stream<String> endpoints() {
        return mappings.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getValue()
                        .getBeanType()
                        .getPackageName()
                        .startsWith(GuardianServerApplication.class.getPackageName()))
                .flatMap(entry -> entry.getKey().getMethodsCondition().getMethods().stream()
                        .flatMap(method ->
                                entry.getKey().getPatternValues().stream().map(path -> method + " " + path)));
    }

    // Read-only methods change nothing, and the others that are left out only work inside a method that is included.
    private Set<String> changingMethods() {
        return context.getBeansWithAnnotation(Service.class).values().stream()
                .map(AopUtils::getTargetClass)
                .flatMap(type -> Arrays.stream(type.getDeclaredMethods())
                        .filter(AgentLimitsTest::canChangeSomething)
                        .map(method -> type.getSimpleName() + "." + method.getName()))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static boolean canChangeSomething(Method method) {
        if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic()) {
            return false;
        }
        Transactional own = AnnotatedElementUtils.findMergedAnnotation(method, Transactional.class);
        Transactional transaction = own == null
                ? AnnotatedElementUtils.findMergedAnnotation(method.getDeclaringClass(), Transactional.class)
                : own;
        return transaction == null || !transaction.readOnly() && transaction.propagation() != Propagation.MANDATORY;
    }

    private String everythingStored() {
        String tables = jdbc
                .sql("select table_name from information_schema.tables where table_schema = 'public' order by 1")
                .query(String.class)
                .list()
                .stream()
                .map(table -> table
                        + jdbc.sql("select md5(coalesce(string_agg(t::text, '' order by t::text), '')) from " + table
                                        + " t")
                                .query(String.class)
                                .single())
                .collect(Collectors.joining(" "));
        Set<String> keys = new TreeSet<>(redis.keys("*"));
        // The server writes it every second, whatever anybody does.
        keys.remove(RedisKeys.PROBE);
        return tables + keys;
    }
}
