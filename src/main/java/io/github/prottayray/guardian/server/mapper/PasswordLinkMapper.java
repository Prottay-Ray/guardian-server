package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.enums.PasswordLinkDelivery;
import io.github.prottayray.guardian.server.model.PasswordLink;
import io.github.prottayray.guardian.server.responsedto.PasswordLinkResponse;

public final class PasswordLinkMapper {

    private PasswordLinkMapper() {}

    // An emailed link is only known to its recipient. Otherwise the administrator has to pass it on.
    public static PasswordLinkResponse toResponse(PasswordLink link, PasswordLinkDelivery delivery) {
        String url = delivery == PasswordLinkDelivery.EMAILED ? null : link.url();
        return new PasswordLinkResponse(delivery, url, link.expiresAt());
    }
}
