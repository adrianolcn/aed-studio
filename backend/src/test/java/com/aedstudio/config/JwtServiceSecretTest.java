package com.aedstudio.config;

import com.aedstudio.model.Role;
import com.aedstudio.model.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("JwtService - chave de assinatura")
class JwtServiceSecretTest {

    private static final String OWN_SECRET = "uma-chave-propria-com-mais-de-32-bytes";

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "dev-secret-min-32-chars-change-in-prod",
            "TROQUE_POR_UMA_CHAVE_SECRETA_LONGA_E_ALEATORIA_DE_AO_MENOS_256_BITS",
            "gere_uma_chave_com_64_bytes_em_base64"
    })
    @DisplayName("sem chave própria, só sobe em desenvolvimento e com chave aleatória")
    void requiresOwnSecretOutsideDevelopment(String secret) {
        for (String[] profiles : new String[][]{{"prod"}, {"staging"}, {}, {"dev", "prod"}}) {
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> service(secret, profiles));
            assertTrue(error.getMessage().contains("JWT_SECRET"), error.getMessage());
        }
        for (String profile : new String[]{"dev", "test", "e2e"}) {
            assertNotEquals(secretOf(service(secret, profile)), secretOf(service(secret, profile)));
        }
    }

    @Test
    @DisplayName("a chave aleatória assina e valida tokens")
    void randomSecretWorks() {
        JwtService service = service("", "dev");
        User user = User.builder().id(1L).email("a@aedstudio.com").role(Role.STUDENT).build();
        assertEquals("a@aedstudio.com", service.extractEmail(service.generateAccessToken(user)));
    }

    @Test
    @DisplayName("aceita chave própria em qualquer perfil e recusa chave curta")
    void acceptsOwnSecret() {
        assertDoesNotThrow(() -> service(OWN_SECRET, "prod"));
        assertEquals(OWN_SECRET, secretOf(service(OWN_SECRET)));
        assertThrows(IllegalStateException.class, () -> service("curta", "dev"));
    }

    private static Object secretOf(JwtService service) {
        return ReflectionTestUtils.getField(service, "secretKey");
    }

    private static JwtService service(String secret, String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        JwtService service = new JwtService(environment);
        ReflectionTestUtils.setField(service, "secretKey", secret);
        ReflectionTestUtils.setField(service, "accessTokenExpirationMs", 60_000L);
        service.validateSecret();
        return service;
    }
}
