package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowSort;
import org.springframework.data.domain.Sort;

public record FlowOrder(FlowSort sort, Sort.Direction direction) {}
