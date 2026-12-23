package com.aedstudio.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CodeExecutionService - política do sandbox")
class CodeExecutionServiceSecurityTest {

    private final CodeExecutionService service = new CodeExecutionService(null, null, null, null, null);

    @ParameterizedTest
    @ValueSource(strings = {
            "System.out.println(\"FAIL:\" + System.getenv(\"JWT_SECRET\")); return 0;",
            "System.out.println(\"FAIL:\" + System.getenv()); return 0;",
            "S\\u0079stem.out.println(System.g\\u0065tenv()); return 0;",
            "R\\u0075ntime.getRuntime(); return 0;",
            "Class.forName(\"java.lang.Run\" + \"time\"); return 0;"
    })
    @DisplayName("rejeita leitura do ambiente, escapes Unicode e carga dinâmica de classes")
    void rejectsPolicyBypass(String code) {
        assertFalse(validate(code).isEmpty(), "deveria rejeitar: " + code);
    }

    @Test
    @DisplayName("continua aceitando uma solução comum")
    void acceptsRegularSolution() {
        String code = "int total = 0;\nfor (int value : values) {\n    total += value; // soma até o fim\n}\nreturn total;";
        assertEquals(List.of(), validate(code));
    }

    @Test
    @DisplayName("processo local não herda segredos do servidor")
    void localProcessDoesNotInheritServerEnvironment() {
        ProcessBuilder builder = new ProcessBuilder("java");
        Map<String, String> environment = builder.environment();
        environment.put("JWT_SECRET", "segredo");
        environment.put("DATABASE_PASSWORD", "segredo");

        CodeExecutionService.isolateEnvironment(builder);

        assertTrue(environment.keySet().stream().allMatch("SystemRoot"::equalsIgnoreCase),
                "variáveis restantes: " + environment.keySet());
    }

    @Test
    @DisplayName("solução válida ainda executa no ambiente isolado e preserva acentos")
    void validSolutionStillRunsInIsolatedEnvironment() {
        ReflectionTestUtils.setField(service, "timeoutSeconds", 10L);
        Object challenge = ReflectionTestUtils.invokeMethod(service, "codeChallenge", "algoritmos");

        Object result = ReflectionTestUtils.invokeMethod(service, "executeInLocalSandbox", challenge,
                "int total = 0; for (int value : values) { total += value; } return total;");

        assertEquals(List.of("casos públicos", "casos com negativos", "vetor vazio"),
                ReflectionTestUtils.invokeMethod(result, "passedChecks"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"algoritmos", "arrays", "pilhas", "tad", "notacao", "ll", "bst", "hash", "grafos"})
    @DisplayName("código inicial compila, mas não resolve o desafio")
    void starterCodeCompilesWithoutSolving(String topicId) {
        ReflectionTestUtils.setField(service, "timeoutSeconds", 10L);
        assertEquals(List.of(), validate(CodeExecutionService.STARTER_CODE));

        Object result = ReflectionTestUtils.invokeMethod(service, "executeInLocalSandbox",
                ReflectionTestUtils.<Object>invokeMethod(service, "codeChallenge", topicId),
                CodeExecutionService.STARTER_CODE);

        assertEquals("FAILURE", ReflectionTestUtils.invokeMethod(result, "status"));
    }

    private List<String> validate(String code) {
        return ReflectionTestUtils.invokeMethod(service, "validateSource", code);
    }
}
