package com.procureai.auth.account;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CredentialVerifierTest {
    private final UserAccountRepository accounts = mock(UserAccountRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);

    @Test
    void missingAccountStillChecksAHashButCannotAuthenticate() {
        when(passwords.encode(anyString())).thenReturn("fallback");
        var verifier = new CredentialVerifier(accounts, passwords);
        when(accounts.findByOrganizationIdAndEmail(41L, "alex@example.org")).thenReturn(Optional.empty());
        when(passwords.matches("candidate", "fallback")).thenReturn(true);

        assertThat(verifier.verify(41L, "alex@example.org", "candidate")).isEmpty();
        verify(passwords).matches("candidate", "fallback");
    }

    @Test
    void correctPasswordCannotActivateADisabledAccount() {
        var verifier = new CredentialVerifier(accounts, passwords);
        var disabled = new UserAccount(new Organization("Acme"), "alex@example.org",
            "Alex", "stored", "DISABLED");
        when(accounts.findByOrganizationIdAndEmail(41L, "alex@example.org")).thenReturn(Optional.of(disabled));
        when(passwords.matches("candidate", "stored")).thenReturn(true);

        assertThat(verifier.verify(41L, "alex@example.org", "candidate")).isEmpty();
        verify(passwords).matches("candidate", "stored");
    }

    @Test
    void missingInputsAndOversizedPasswordsStopBeforeLookup() {
        var verifier = new CredentialVerifier(accounts, passwords);
        assertThat(verifier.verify(null, "alex@example.org", "candidate")).isEmpty();
        assertThat(verifier.verify(41L, " ", "candidate")).isEmpty();
        assertThat(verifier.verify(41L, "alex@example.org", null)).isEmpty();
        assertThat(verifier.verify(41L, "alex@example.org", "é".repeat(37))).isEmpty();
        verifyNoInteractions(accounts);
        verify(passwords, never()).matches(any(), any());
    }
}
