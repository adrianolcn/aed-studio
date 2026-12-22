package com.aedstudio.exception;

import com.aedstudio.dto.ErrorResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("GlobalExceptionHandler - conflito")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");

    @Test
    @DisplayName("violação de integridade não expõe a mensagem do banco")
    void hidesDatabaseMessage() {
        ResponseEntity<ErrorResponse> response = handler.handleIntegrityViolation(
                new DataIntegrityViolationException("insert into users ... constraint [uk_users_email]"), request);

        assertEquals(409, response.getStatusCode().value());
        assertEquals("Não foi possível salvar: os dados conflitam com um registro existente.",
                response.getBody().getMessage());
    }

    @Test
    @DisplayName("duplicidade conhecida mantém a mensagem útil ao usuário")
    void keepsKnownDuplicateMessage() {
        assertEquals("Username já em uso: ana",
                handler.handleConflict(new DuplicateResourceException("Username já em uso: ana"), request).getBody().getMessage());
    }
}
