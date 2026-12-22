package com.aedstudio.controller;

import com.aedstudio.dto.RegisterRequest;
import com.aedstudio.service.TopicCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Erros de requisição e ordenação dos analytics")
class ApiErrorHandlingTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TopicCatalog topicCatalog;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String body = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("erroruser", "error@aedstudio.com", "Senha123!", "Error User"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(body).get("accessToken").asText();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"exerciseId\":",
            "",
            "[]",
            "{\"exerciseId\":\"algoritmos-check\",\"answer\":\"B\",\"timeSpentSeconds\":\"dez\"}"
    })
    @DisplayName("corpo ilegível responde 400 no formato padrão, sem detalhes internos")
    void unreadableBody(String body) throws Exception {
        mockMvc.perform(post("/api/learning/attempts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Corpo da requisição ausente ou JSON inválido."))
                .andExpect(jsonPath("$.path").value("/api/learning/attempts"));
    }

    @Test
    @DisplayName("parâmetro obrigatório ausente responde 400 e diz qual é")
    void missingParameter() throws Exception {
        mockMvc.perform(get("/api/code/submissions/latest").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Parâmetro obrigatório ausente: exerciseId"));
    }

    @Test
    @DisplayName("strongestTopics lista primeiro o maior acerto e, no empate, o mais praticado")
    void strongestTopicsOrder() throws Exception {
        attempt("algoritmos-check", true);
        attempt("algoritmos-check", false);
        attempt("tad-check", true);
        attempt("notacao-check", true);
        attempt("notacao-check", true);
        attempt("analise-check", false);

        mockMvc.perform(get("/api/analytics/overview").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strongestTopics.length()").value(3))
                .andExpect(jsonPath("$.strongestTopics[0].topicId").value("notacao"))
                .andExpect(jsonPath("$.strongestTopics[1].topicId").value("tad"))
                .andExpect(jsonPath("$.strongestTopics[2].topicId").value("algoritmos"));
    }

    private void attempt(String exerciseId, boolean correct) throws Exception {
        String rightAnswer = topicCatalog.exercise(exerciseId).orElseThrow().correctAnswer();
        String answer = correct ? rightAnswer : "A".equals(rightAnswer) ? "B" : "A";
        mockMvc.perform(post("/api/learning/attempts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"exerciseId\":\"" + exerciseId + "\",\"answer\":\"" + answer + "\",\"timeSpentSeconds\":5}"))
                .andExpect(status().isOk());
    }
}
