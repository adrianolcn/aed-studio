package com.aedstudio.exception;

import com.aedstudio.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * Centraliza o tratamento de exceções para todos os controllers REST.
 *
 * Garante respostas JSON padronizadas em vez de páginas de erro HTML,
 * o que é essencial para clientes SPA que consomem a API.
 */
@Slf4j
@RestControllerAdvice(basePackages = "com.aedstudio.controller")
public class GlobalExceptionHandler {

    // ── 400 Bad Request ─────────────────────────────────────────────

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));

        return error(HttpStatus.BAD_REQUEST, "Dados inválidos", message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Dados inválidos",
                "Corpo da requisição ausente ou JSON inválido.", request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Dados inválidos",
                "Parâmetro obrigatório ausente: " + ex.getParameterName(), request);
    }

    // ── 401 Unauthorized ────────────────────────────────────────────

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ErrorResponse> handleAuth(
            AuthException ex, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "Não autorizado", ex.getMessage(), request);
    }

    @ExceptionHandler({AuthenticationException.class, BadCredentialsException.class})
    public ResponseEntity<ErrorResponse> handleSpringAuth(
            RuntimeException ex, HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "Não autorizado",
                "E-mail ou senha inválidos", request);
    }

    // ── 403 Forbidden ───────────────────────────────────────────────

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccess(
            AccessDeniedException ex, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "Acesso negado",
                "Você não tem permissão para este recurso", request);
    }

    // ── 409 Conflict ────────────────────────────────────────────────

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleConflict(
            DuplicateResourceException ex, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "Conflito", ex.getMessage(), request);
    }

    /** A mensagem do banco traz SQL e nomes de tabelas: fica só no log. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleIntegrityViolation(
            DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Violação de integridade em {}: {}", request.getRequestURI(), ex.getMessage());
        return error(HttpStatus.CONFLICT, "Conflito",
                "Não foi possível salvar: os dados conflitam com um registro existente.", request);
    }

    // ── 429 Too Many Requests ───────────────────────────────────────

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<ErrorResponse> handleTooManyLoginAttempts(
            TooManyLoginAttemptsException ex, HttpServletRequest request) {
        ResponseEntity<ErrorResponse> response =
                error(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas", ex.getMessage(), request);
        return ResponseEntity.status(response.getStatusCode())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(response.getBody());
    }

    // ── 422 Unprocessable Entity ────────────────────────────────────

    @ExceptionHandler(InvalidTopicException.class)
    public ResponseEntity<ErrorResponse> handleInvalidTopic(
            InvalidTopicException ex, HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "Tópico inválido", ex.getMessage(), request);
    }

    @ExceptionHandler(SimulationMismatchException.class)
    public ResponseEntity<ErrorResponse> handleSimulationMismatch(
            SimulationMismatchException ex, HttpServletRequest request) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "Simulação não confere", ex.getMessage(), request);
    }

    @ExceptionHandler(LockedTopicException.class)
    public ResponseEntity<ErrorResponse> handleLockedTopic(
            LockedTopicException ex, HttpServletRequest request) {
        return error(HttpStatus.LOCKED, "Tópico bloqueado", ex.getMessage(), request);
    }

    // ── 503 Service Unavailable ─────────────────────────────────────

    @ExceptionHandler(SandboxUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleSandboxUnavailable(
            SandboxUnavailableException ex, HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Execução de código indisponível", ex.getMessage(), request);
    }

    // ── 500 Internal Server Error ────────────────────────────────────

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(
            Exception ex, HttpServletRequest request) {
        log.error("Erro não tratado em {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno",
                "Ocorreu um erro inesperado. Tente novamente.", request);
    }

    // ── Builder ─────────────────────────────────────────────────────

    private ResponseEntity<ErrorResponse> error(
            HttpStatus status, String error, String message,
            HttpServletRequest request) {

        ErrorResponse body = ErrorResponse.builder()
                .status(status.value())
                .error(error)
                .message(message)
                .path(request.getRequestURI())
                .timestamp(System.currentTimeMillis())
                .build();

        return ResponseEntity.status(status).body(body);
    }
}
