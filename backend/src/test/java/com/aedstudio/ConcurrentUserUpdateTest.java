package com.aedstudio;

import com.aedstudio.dto.CodeRunRequest;
import com.aedstudio.dto.CodeRunResponse;
import com.aedstudio.dto.LoginRequest;
import com.aedstudio.dto.XpAwardRequest;
import com.aedstudio.model.User;
import com.aedstudio.repository.UserRepository;
import com.aedstudio.service.AuthService;
import com.aedstudio.service.CodeExecutionService;
import com.aedstudio.service.ProgressService;
import com.aedstudio.service.TopicCatalog;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/** Sem transação no teste: o que importa é o que cada requisição confirma no banco. */
@SpringBootTest(properties = {"code.sandbox.mode=local", "code.sandbox.timeout-seconds=20"})
@ActiveProfiles("test")
@DisplayName("Atualizações simultâneas do aluno")
class ConcurrentUserUpdateTest {

    // Cada um dos três cenários do judge demora 700 ms.
    private static final String SLOW_SOLUTION = """
            long end = System.nanoTime() + 700_000_000L;
            while (System.nanoTime() < end) { }
            int total = 0;
            for (int value : values) total += value;
            return total;
            """;

    @Autowired CodeExecutionService codeExecutionService;
    @Autowired ProgressService progressService;
    @Autowired AuthService authService;
    @Autowired TopicCatalog topicCatalog;
    @Autowired UserRepository userRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired HikariDataSource dataSource;
    @SpyBean PasswordEncoder passwordEncoder;

    private User principal;

    @BeforeEach
    void setUp() {
        principal = userRepository.save(User.builder().username("simultaneo").email("simultaneo@aedstudio.com")
                .password(passwordEncoder.encode("Senha123!")).fullName("Aluno Simultâneo").build());
    }

    @AfterEach
    void tearDown() {
        for (String table : List.of("xp_events", "exercise_attempts", "code_submissions", "topic_progress",
                "user_badges", "refresh_tokens", "reading_quiz_misses")) {
            jdbc.update("DELETE FROM " + table + " WHERE user_id = ?", principal.getId());
        }
        jdbc.update("DELETE FROM users WHERE id = ?", principal.getId());
    }

    @Test
    @DisplayName("XP ganho em outra tela durante a execução do código permanece no total")
    void keepsXpEarnedDuringCodeRun() throws Exception {
        CompletableFuture<CodeRunResponse> run = CompletableFuture.supplyAsync(() ->
                codeExecutionService.run(principal, new CodeRunRequest("algoritmos-code-sum", SLOW_SOLUTION)));
        TimeUnit.MILLISECONDS.sleep(1_000);

        int connectionsInUse = dataSource.getHikariPoolMXBean().getActiveConnections();
        answerQuiz();
        assertFalse(run.isDone(), "o quiz precisa terminar enquanto o código ainda roda");

        CodeRunResponse response = run.get(30, TimeUnit.SECONDS);
        assertTrue(response.getAccepted(), response.getFeedback());
        assertEquals(30, response.getAwarded());
        assertXpMatchesEvents(5 + 30 + 25);
        assertEquals(60, response.getProgress().getTotalXp());
        assertEquals(1, userRepository.findById(principal.getId()).orElseThrow().getTopicsCompleted());
        assertEquals(0, connectionsInUse, "nenhuma conexão fica presa durante a execução");
    }

    @Test
    @DisplayName("XP ganho enquanto o login confere a senha permanece no total")
    void keepsXpEarnedDuringLogin() {
        doAnswer(invocation -> {
            CompletableFuture.runAsync(this::answerQuiz).get(10, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(passwordEncoder).matches(any(), any());

        authService.loginJwt(new LoginRequest("simultaneo@aedstudio.com", "Senha123!"), "10.0.0.1");

        assertXpMatchesEvents(5);
        assertEquals(1, userRepository.findById(principal.getId()).orElseThrow().getStreakDays());
    }

    private void answerQuiz() {
        String eventKey = "quiz_algoritmos_q1";
        progressService.submitReadingAnswer(principal, new XpAwardRequest("algoritmos", eventKey,
                topicCatalog.readingActivity("algoritmos", eventKey).orElseThrow().correctAnswer()));
    }

    private void assertXpMatchesEvents(int expected) {
        assertEquals(expected, jdbc.queryForObject(
                "SELECT SUM(amount) FROM xp_events WHERE user_id = ?", Integer.class, principal.getId()));
        assertEquals(expected, userRepository.findById(principal.getId()).orElseThrow().getXp());
    }
}
