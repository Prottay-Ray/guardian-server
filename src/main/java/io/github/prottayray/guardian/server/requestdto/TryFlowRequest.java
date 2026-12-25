package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.model.TrialStart;
import io.github.prottayray.guardian.server.model.TrialStep;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record TryFlowRequest(
        @Valid TrialStart startAfter,
        @NotEmpty @Size(max = Limits.TRIAL_STEPS) List<@NotNull @Valid TrialStep> steps) {

    @Override
    public String toString() {
        return "TryFlowRequest[hidden]";
    }
}
