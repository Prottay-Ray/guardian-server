package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.enums.FlowSort;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowCursor;
import io.github.prottayray.guardian.server.model.FlowFilter;
import io.github.prottayray.guardian.server.model.FlowOrder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;

// Builds the query from fixed fragments. Everything a caller sends is bound as a parameter.
@Slf4j
@Repository
@RequiredArgsConstructor
public class FlowSearchRepository {

    private static final String FLOWS_WITH_NEWEST_VERSION = """
            select f from Flow f
            join FlowVersion n on n.flowId = f.id
              and n.version = (select max(v.version) from FlowVersion v where v.flowId = f.id)
            """;

    private static final String USES_SERVICE = """
            exists (
              select 1 from Stage s
              where s.serviceId = :serviceId
                and (s.flowVersionId = n.id or s.flowVersionId in (
                  select setting.flowVersionId from FlowSetting setting where setting.flowId = f.id)))""";
    private static final String IS_PUBLISHED = """
            exists (
              select 1 from FlowSetting setting
              where setting.flowId = f.id and setting.enabled
                and (:environmentId is null or setting.environmentId = :environmentId))""";

    private static final String IN_VISIBLE_PROJECT =
            "exists (select 1 from ProjectMember m where m.projectId = f.projectId and m.userId = :userId)";
    private static final String IS_SHARED =
            "exists (select 1 from FlowMember m where m.flowId = f.id and m.userId = :userId)";
    private static final Map<FlowSort, String> SORT_KEYS = Map.of(
            FlowSort.NAME, "lower(f.name)",
            FlowSort.CREATED_AT, "f.createdAt",
            FlowSort.MODIFIED_AT, "f.modifiedAt",
            FlowSort.PUBLISHED_AT,
                    "(select max(setting.publishedAt) from FlowSetting setting where setting.flowId = f.id)",
            FlowSort.NEWEST_VERSION_MODIFIED_AT, "n.modifiedAt");

    private final EntityManager entityManager;

    public List<Flow> find(FlowFilter filter, Caller caller, FlowOrder order, @Nullable FlowCursor after, Limit limit) {
        StringJoiner conditions = new StringJoiner(" and ", " where ", "").setEmptyValue("");
        Map<String, Object> parameters = new HashMap<>();
        addAccess(filter.sharedWithMe(), caller, conditions, parameters);
        addFilter(filter, conditions, parameters);
        if (after != null) {
            addPosition(after, conditions, parameters);
        }
        String orderBy =
                " order by %1$s %2$s nulls last, f.id %2$s".formatted(SORT_KEYS.get(order.sort()), order.direction());
        TypedQuery<Flow> query =
                entityManager.createQuery(FLOWS_WITH_NEWEST_VERSION + conditions + orderBy, Flow.class);
        parameters.forEach(query::setParameter);
        log.debug("Searching flows{}{}", conditions, orderBy);
        return query.setMaxResults(limit.max()).getResultList();
    }

    private static void addAccess(
            @Nullable Boolean sharedWithMe, Caller caller, StringJoiner conditions, Map<String, Object> parameters) {
        String onlyShared = "%s and not %s".formatted(IS_SHARED, IN_VISIBLE_PROJECT);
        if (sharedWithMe != null) {
            conditions.add(sharedWithMe ? onlyShared : "not (%s)".formatted(onlyShared));
        }
        if (!caller.admin()) {
            conditions.add("(%s or %s)".formatted(IN_VISIBLE_PROJECT, IS_SHARED));
        }
        caller.selection().ifPresent(selection -> {
            conditions.add("(f.projectId in (:agentProjectIds) or f.id in (:agentFlowIds))");
            parameters.put("agentProjectIds", selection.projectIds());
            parameters.put("agentFlowIds", selection.flowIds());
        });
        if (sharedWithMe != null || !caller.admin()) {
            parameters.put("userId", caller.userId());
        }
    }

    private static void addFilter(FlowFilter filter, StringJoiner conditions, Map<String, Object> parameters) {
        if (filter.name() != null) {
            conditions.add("locate(lower(:name), lower(f.name)) > 0");
            parameters.put("name", filter.name());
        }
        if (filter.status() != null) {
            conditions.add("f.status = :status");
            parameters.put("status", filter.status());
        }
        if (filter.published() != null) {
            conditions.add(filter.published() ? IS_PUBLISHED : "not " + IS_PUBLISHED);
            parameters.put("environmentId", filter.environmentId());
        }
        if (filter.newestVersionStatus() != null) {
            conditions.add("n.status = :newestVersionStatus");
            parameters.put("newestVersionStatus", filter.newestVersionStatus());
        }
        if (filter.projectId() != null) {
            conditions.add("f.projectId = :projectId");
            parameters.put("projectId", filter.projectId());
        }
        if (filter.serviceId() != null) {
            conditions.add(USES_SERVICE);
            parameters.put("serviceId", filter.serviceId());
        }
    }

    private static void addPosition(FlowCursor after, StringJoiner conditions, Map<String, Object> parameters) {
        FlowSort sort = after.order().sort();
        String key = SORT_KEYS.get(sort);
        String comparison = after.order().direction().isAscending() ? ">" : "<";
        parameters.put("flowId", after.flowId());
        if (after.sortValue() == null) {
            conditions.add("%s is null and f.id %s :flowId".formatted(key, comparison));
            return;
        }
        String value = sort == FlowSort.NAME ? "lower(:sortValue)" : ":sortValue";
        conditions.add("(%1$s %2$s %3$s or %1$s = %3$s and f.id %2$s :flowId or %1$s is null)"
                .formatted(key, comparison, value));
        parameters.put("sortValue", after.sortValue());
    }
}
