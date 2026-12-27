package io.github.prottayray.guardian.server.model;

import java.util.List;

// Whether the instances are known says if the server listened to them for long enough to miss nobody.
public record SettingReadiness(boolean instancesKnown, List<ServiceReadiness> services) {

    public boolean isReady() {
        return instancesKnown && services.stream().allMatch(ServiceReadiness::isReady);
    }
}
