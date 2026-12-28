package com.procureai.auth.account;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class OrganizationRegistrationServiceTest {
    static Stream<String> invalidPasswords() {
        return Stream.of(null, "", " ".repeat(15), "a".repeat(14), "é".repeat(37)); // 37 × 2 UTF-8 bytes exceeds 72
    }

    @ParameterizedTest
    @MethodSource("invalidPasswords")
    void rejectsMissingOrOversizedPasswordsBeforeHashing(String password) {
        var passwords = mock(PasswordEncoder.class);
        var store = mock(RegistrationStore.class);
        var registration = new OrganizationRegistrationService(passwords, store);

        assertThatThrownBy(() -> registration.register("Example", "Alex", "alex@example.org", password))
            .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(passwords, store);
    }
}
