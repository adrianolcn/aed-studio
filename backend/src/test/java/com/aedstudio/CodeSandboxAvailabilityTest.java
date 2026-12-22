package com.aedstudio.controller;

import com.aedstudio.dto.CodeRunRequest;
import com.aedstudio.dto.RegisterRequest;
import com.aedstudio.service.CodeExecutionService;
import com.aedstudio.service.DockerSandboxCommandFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"code.sandbox.mode=docker", "code.sandbox.timeout-seconds=20"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Judge indisponível")
class CodeSandboxAvailabilityTest {

    // O executável java existe em todos os sistemas do CI e substitui o cliente docker nos testes.
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    private static final List<String> SUCCEEDS = List.of(JAVA, "-version");
    private static final List<String> FAILS = List.of(JAVA, "--opcao-inexistente");

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired CodeExecutionService codeExecutionService;
    @MockBean DockerSandboxCommandFactory commandFactory;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        setMode("docker");
        String body = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("judgeuser", "judge@aedstudio.com", "Senha123!", "Judge User"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(body).get("accessToken").asText();
    }

    @Test
    @DisplayName("modo disabled avisa no desafio e recusa a execução sem registrar submissão")
    void disabledMode() throws Exception {
        setMode("disabled");

        mockMvc.perform(get("/api/code/topics/algoritmos/challenges").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("algoritmos-code-sum"))
                .andExpect(jsonPath("$[0].executionAvailable").value(false))
                .andExpect(jsonPath("$[0].executionMessage").value(containsString("desativada neste ambiente")));

        expectUnavailable("desativada neste ambiente");
    }

    @Test
    @DisplayName("docker não instalado responde 503 sem registrar submissão")
    void dockerNotInstalled() throws Exception {
        when(commandFactory.build(any())).thenReturn(List.of("docker-inexistente"));
        expectUnavailable("indisponível no momento");
    }

    @Test
    @DisplayName("daemon parado ou imagem ausente responde 503 sem registrar submissão")
    void dockerNotReady() throws Exception {
        when(commandFactory.build(any())).thenReturn(FAILS);
        when(commandFactory.buildReadinessCheck()).thenReturn(FAILS);
        expectUnavailable("indisponível no momento");
    }

    @Test
    @DisplayName("erro da solução com o docker funcionando continua sendo resultado do aluno")
    void studentErrorIsStillRecorded() throws Exception {
        when(commandFactory.build(any())).thenReturn(FAILS);
        when(commandFactory.buildReadinessCheck()).thenReturn(SUCCEEDS);

        run().andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(false))
                .andExpect(jsonPath("$.status").value("FAILURE"));
        expectSubmissions(1);
    }

    private void expectUnavailable(String message) throws Exception {
        run().andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString(message)));
        expectSubmissions(0);
    }

    private ResultActions run() throws Exception {
        return mockMvc.perform(post("/api/code/run")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CodeRunRequest("algoritmos-code-sum", "return 0;"))));
    }

    private void expectSubmissions(int total) throws Exception {
        mockMvc.perform(get("/api/code/submissions").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(total));
    }

    private void setMode(String mode) {
        ReflectionTestUtils.setField(AopTestUtils.<Object>getTargetObject(codeExecutionService), "sandboxMode", mode);
    }
}
