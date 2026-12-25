package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.responsedto.MasterKeyListResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.MasterKeyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(
        name = "Master keys",
        description = "The keys that encrypt the secrets of services. The deployment configures them")
@RestController
@RequestMapping(ApiPaths.MASTER_KEYS)
@AdminOnly
@RequiredArgsConstructor
public class MasterKeyController {

    private final MasterKeyService masterKeyService;

    @GetMapping
    @Operation(
            operationId = "listMasterKeys",
            summary = "List the master keys, and what is still encrypted with each",
            description = "The keys themselves are never returned.")
    MasterKeyListResponse list() {
        return masterKeyService.list();
    }

    @PostMapping("/re-encrypt")
    @RequiresRecentAuthentication
    @Operation(
            operationId = "reEncryptSecrets",
            summary = "Encrypt all secrets with the active master key",
            description =
                    "The secrets stay the same, so services notice nothing. Every instance has to have the active "
                            + "key before.")
    MasterKeyListResponse reEncrypt(Caller caller) {
        return masterKeyService.reEncrypt(caller);
    }
}
