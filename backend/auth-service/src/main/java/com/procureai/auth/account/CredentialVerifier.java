package com.procureai.auth.account;

import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class CredentialVerifier {
    record VerifiedAccount(Long organizationId, Long userId) {}

    private final UserAccountRepository accounts;
    private final PasswordEncoder passwords;
    private final String missingAccountHash;

    CredentialVerifier(UserAccountRepository accounts, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.missingAccountHash = passwords.encode("unused comparison value");
    }

    Optional<VerifiedAccount> verify(Long organizationId, String email, String password) {
        if (organizationId == null || organizationId <= 0 || email == null || email.isBlank()
                || password == null || password.isBlank() || PasswordConfiguration.exceedsBcryptLimit(password)) {
            return Optional.empty();
        }

        var account = accounts.findByOrganizationIdAndEmail(organizationId, email);
        // Do one BCrypt comparison even when the lookup misses. A missing account can never pass.
        String hash = account.map(UserAccount::passwordHash).orElse(missingAccountHash);
        if (!passwords.matches(password, hash)) {
            return Optional.empty();
        }

        return account.filter(UserAccount::isActive)
            .map(user -> new VerifiedAccount(organizationId, user.getId()));
    }
}
