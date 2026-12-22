package com.aedstudio.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CodeSandboxPolicy")
class CodeSandboxPolicyTest {

    @ParameterizedTest
    @ValueSource(strings = {"dev", "test", "e2e"})
    @DisplayName("aceita o sandbox local em desenvolvimento e testes")
    void allowsLocalInDevelopment(String profile) {
        assertDoesNotThrow(() -> policy("local", profile));
    }

    @Test
    @DisplayName("recusa o sandbox local nos demais perfis e diz como resolver")
    void rejectsLocalElsewhere() {
        for (String[] profiles : new String[][]{{"prod"}, {"staging"}, {}, {"dev", "prod"}}) {
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> policy("LOCAL", profiles));
            assertTrue(error.getMessage().contains("CODE_SANDBOX_MODE=docker"), error.getMessage());
            assertTrue(error.getMessage().contains("CODE_SANDBOX_MODE=disabled"), error.getMessage());
        }
    }

    @ParameterizedTest
    @CsvSource({"docker,prod", "disabled,prod", "docker,dev", "disabled,dev"})
    @DisplayName("aceita docker e disabled em qualquer perfil")
    void allowsIsolatedModes(String mode, String profile) {
        assertDoesNotThrow(() -> policy(mode, profile));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "dokcer"})
    @DisplayName("recusa valor desconhecido em vez de cair no modo local")
    void rejectsUnknownMode(String mode) {
        assertThrows(IllegalStateException.class, () -> policy(mode, "dev"));
    }

    private void policy(String mode, String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        new CodeSandboxPolicy(mode, environment);
    }
}
