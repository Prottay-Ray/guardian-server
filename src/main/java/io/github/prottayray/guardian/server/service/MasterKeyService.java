package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.MasterKeyStatus;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.MasterKeyUse;
import io.github.prottayray.guardian.server.repository.ServiceCredentialRepository;
import io.github.prottayray.guardian.server.responsedto.MasterKeyListResponse;
import io.github.prottayray.guardian.server.responsedto.MasterKeyResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Secrets of credentials are all that is encrypted with a master key. Whatever is added belongs in here as well.
@Slf4j
@Service
@RequiredArgsConstructor
public class MasterKeyService implements ApplicationRunner {

    private final MasterKeyRing masterKeys;
    private final SecretEncryptionService secretEncryption;
    private final ServiceCredentialRepository credentials;
    private final AuditService audit;
    private final Clock clock;

    // A key that was removed too early stops the start. Otherwise services would be refused later, one after another.
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void run(ApplicationArguments args) {
        Map<String, Long> uses = countUses();
        credentials.findOneUsableForEachMasterKey(clock.instant()).forEach(credential -> {
            String keyId = secretEncryption.keyIdOf(credential);
            requireReadable(credential, keyId, Lookup.require(uses, keyId));
        });
    }

    private void requireReadable(ServiceCredential credential, String keyId, long uses) {
        MasterKeyStatus status = masterKeys.statusOf(keyId);
        if (status == MasterKeyStatus.LOST) {
            log.warn("The master key {} is lost, so {} credentials do not work until they are rotated", keyId, uses);
            return;
        }
        if (status == MasterKeyStatus.MISSING) {
            throw new IllegalStateException("The master key " + keyId + " is missing, and " + uses
                    + " credentials are still encrypted with it. Configure it again, and move them to the active key "
                    + "before you remove it. If nobody has the key any more, set GUARDIAN_LOST_MASTER_KEYS=" + keyId
                    + " and rotate the credentials");
        }
        if (!secretEncryption.isReadable(credential)) {
            throw new IllegalStateException("The master key " + keyId + " is not the one that credential "
                    + credential.getId() + " was encrypted with. Configure the earlier key as " + keyId
                    + ", and a new key under an ID of its own");
        }
        if (status == MasterKeyStatus.OLD) {
            log.info("{} credentials are still encrypted with the old master key {}, so keep it", uses, keyId);
        }
    }

    @Transactional(readOnly = true)
    public MasterKeyListResponse list() {
        Map<String, Long> uses = countUses();
        Set<String> ids = new TreeSet<>(masterKeys.ids());
        ids.addAll(uses.keySet());
        log.debug("Listed {} master keys", ids.size());
        return new MasterKeyListResponse(
                ids.stream().map(id -> describe(id, uses.getOrDefault(id, 0L))).toList());
    }

    // A credential that cannot be read stays as it is.
    @Transactional
    public MasterKeyListResponse reEncrypt(Caller caller) {
        caller.requirePerson();
        Map<String, Long> movedFrom = new TreeMap<>();
        for (ServiceCredential credential : credentials.findWithOtherKeyOrOldFormat(masterKeys.getActiveKeyId())) {
            if (secretEncryption.isReadable(credential)) {
                String ciphertext = secretEncryption.encrypt(
                        credential.getServiceId(), credential.getEnvironmentId(), secretEncryption.decrypt(credential));
                credentials.replaceCiphertext(credential.getId(), ciphertext);
                movedFrom.merge(secretEncryption.keyIdOf(credential), 1L, Long::sum);
            }
        }
        if (!movedFrom.isEmpty()) {
            long moved = movedFrom.values().stream().mapToLong(Long::longValue).sum();
            audit.record(AuditEntry.of(AuditAction.SECRETS_RE_ENCRYPTED, null)
                    .changing(
                            Map.of("masterKeyId", String.join(", ", movedFrom.keySet())),
                            Map.of("masterKeyId", masterKeys.getActiveKeyId(), "credentials", Long.toString(moved))));
            log.info("Moved {} credentials to the master key {}", moved, masterKeys.getActiveKeyId());
        }
        return list();
    }

    private Map<String, Long> countUses() {
        return credentials.countUsableByMasterKey(clock.instant()).stream()
                .collect(Collectors.toMap(MasterKeyUse::getKeyId, MasterKeyUse::getCredentials));
    }

    private MasterKeyResponse describe(String id, long uses) {
        MasterKeyStatus status = masterKeys.statusOf(id);
        return new MasterKeyResponse(id, status, uses, status == MasterKeyStatus.OLD && uses == 0);
    }
}
