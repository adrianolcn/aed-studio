package com.aedstudio.controller;

import com.aedstudio.dto.RegisterRequest;
import com.aedstudio.dto.TopicVisitRequest;
import com.aedstudio.dto.XpAwardRequest;
import com.aedstudio.service.TopicCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("ProgressController - testes de integração")
class ProgressControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TopicCatalog topicCatalog;

    @Test
    @DisplayName("POST /visit registra visita de forma idempotente")
    void visit_idempotent() throws Exception {
        String token = registerAndGetToken();
        TopicVisitRequest req = new TopicVisitRequest("algoritmos");

        mockMvc.perform(post("/api/progress/visit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topicsVisited").value(1))
                .andExpect(jsonPath("$.totalXp").value(5))
                .andExpect(jsonPath("$.earnedEventKeys", hasItem("visit_algoritmos")))
                .andExpect(jsonPath("$.topicStates.algoritmos.state").value("VISITED"))
                .andExpect(jsonPath("$.topicStates.tad.state").value("LOCKED"));

        mockMvc.perform(post("/api/progress/visit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/progress")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topicsVisited").value(1))
                .andExpect(jsonPath("$.totalTopics").value(20))
                .andExpect(jsonPath("$.progressPercent").value(0))
                .andExpect(jsonPath("$.topics", hasKey("algoritmos")));
    }

    @Test
    @DisplayName("POST /xp concede XP uma vez sem concluir tópico fora do fluxo de exercício")
    void awardXp_idempotent() throws Exception {
        String token = registerAndGetToken();
        XpAwardRequest req = correctQuiz("algoritmos", "quiz_algoritmos_q1");

        mockMvc.perform(post("/api/progress/xp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awarded").value(5))
                .andExpect(jsonPath("$.alreadyEarned").value(false))
                .andExpect(jsonPath("$.progress.totalXp").value(5))
                .andExpect(jsonPath("$.progress.topicsCompleted").value(0));

        mockMvc.perform(post("/api/progress/xp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awarded").value(0))
                .andExpect(jsonPath("$.alreadyEarned").value(true))
                .andExpect(jsonPath("$.progress.totalXp").value(5));

        mockMvc.perform(get("/api/progress")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalXp").value(5))
                .andExpect(jsonPath("$.topicsCompleted").value(0))
                .andExpect(jsonPath("$.earnedEventKeys", hasItem("quiz_algoritmos_q1")));
    }

    @Test
    @DisplayName("POST /learning/attempts corrige exercício, conclui tópico e desbloqueia próximo")
    void exerciseCompletesAndUnlocksNextTopic() throws Exception {
        String token = registerAndGetToken();

        mockMvc.perform(post("/api/progress/visit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TopicVisitRequest("algoritmos"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/learning/attempts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"exerciseId\":\"algoritmos-check\",\"answer\":\"" + correctAnswer("algoritmos-check") + "\",\"timeSpentSeconds\":42}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.topicCompleted").value(true))
                .andExpect(jsonPath("$.awarded").value(35))
                .andExpect(jsonPath("$.progress.topics.algoritmos").value("COMPLETED"))
                .andExpect(jsonPath("$.progress.topicStates.tad.state").value("AVAILABLE"))
                .andExpect(jsonPath("$.progress.badges[0].id").value("first-topic"));
    }

    @Test
    @DisplayName("POST /visit rejeita tópico bloqueado por pré-requisito")
    void visit_lockedTopic() throws Exception {
        String token = registerAndGetToken();

        mockMvc.perform(post("/api/progress/visit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TopicVisitRequest("tad"))))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.error").value("Tópico bloqueado"));
    }

    @Test
    @DisplayName("POST /visit rejeita topicId fora do catálogo")
    void visit_invalidTopic() throws Exception {
        String token = registerAndGetToken();
        TopicVisitRequest req = new TopicVisitRequest("topic-inexistente");

        mockMvc.perform(post("/api/progress/visit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("topicId não cadastrado: topic-inexistente"));
    }

    @Test
    @DisplayName("POST /xp rejeita topicId fora do catálogo")
    void awardXp_invalidTopic() throws Exception {
        String token = registerAndGetToken();
        XpAwardRequest req = new XpAwardRequest("topic-inexistente", "quiz_topic-inexistente_q1", "A");

        mockMvc.perform(post("/api/progress/xp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("topicId não cadastrado: topic-inexistente"));
    }

    @Test
    @DisplayName("POST /xp usa o valor do catálogo e ignora campos extras da requisição")
    void awardXp_serverDefinesAmount() throws Exception {
        String token = registerAndGetToken();

        mockMvc.perform(post("/api/progress/xp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topicId\":\"algoritmos\",\"reason\":\"quiz_algoritmos_q2\",\"answer\":\""
                                + correctQuiz("algoritmos", "quiz_algoritmos_q2").getAnswer() + "\",\"amount\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awarded").value(5))
                .andExpect(jsonPath("$.progress.totalXp").value(5));
    }

    @Test
    @DisplayName("POST /xp corrige a resposta: errada não concede XP e o acerto seguinte vale metade")
    void readingQuiz_wrongAnswer() throws Exception {
        String token = registerAndGetToken();
        mockMvc.perform(post("/api/learning/attempts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"exerciseId\":\"algoritmos-check\",\"answer\":\""
                                + correctAnswer("algoritmos-check") + "\"}"))
                .andExpect(status().isOk());

        answerQuiz(token, new XpAwardRequest("tad", "quiz_tad-q1", "A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.feedback").isNotEmpty())
                .andExpect(jsonPath("$.awarded").value(0))
                .andExpect(jsonPath("$.alreadyEarned").value(false))
                .andExpect(jsonPath("$.progress.totalXp").value(35));

        answerQuiz(token, correctQuiz("tad", "quiz_tad-q1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.awarded").value(5))
                .andExpect(jsonPath("$.xpNotice").isNotEmpty())
                .andExpect(jsonPath("$.feedback").value(containsString("contrato")))
                .andExpect(jsonPath("$.progress.totalXp").value(40));

        answerQuiz(token, new XpAwardRequest("tad", "quiz_tad-q1", null)).andExpect(status().isBadRequest());
    }

    private ResultActions answerQuiz(String token, XpAwardRequest request) throws Exception {
        return mockMvc.perform(post("/api/progress/xp")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private String correctAnswer(String exerciseId) {
        return topicCatalog.exercise(exerciseId).orElseThrow().correctAnswer();
    }

    private XpAwardRequest correctQuiz(String topicId, String eventKey) {
        return new XpAwardRequest(topicId, eventKey,
                topicCatalog.readingActivity(topicId, eventKey).orElseThrow().correctAnswer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"atividade-inexistente", "quiz_algoritmos_q4", "quiz_arrays_q1", "visit_algoritmos", "code_tad"})
    @DisplayName("POST /xp rejeita atividade que não pertence ao tópico")
    void awardXp_unknownActivity(String reason) throws Exception {
        String token = registerAndGetToken();

        mockMvc.perform(post("/api/progress/xp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new XpAwardRequest("algoritmos", reason, "A"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("reason não cadastrado para o tópico: " + reason));

        mockMvc.perform(get("/api/progress").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.totalXp").value(0));
    }

    @Test
    @DisplayName("simulador concede XP uma vez e só quando pertence ao tópico")
    void simulatorXp_onlyForTopicSimulators() throws Exception {
        String token = registerAndGetToken();
        for (String exercise : new String[]{"algoritmos-check", "tad-check"}) {
            mockMvc.perform(post("/api/learning/attempts")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"exerciseId\":\"" + exercise + "\",\"answer\":\"" + correctAnswer(exercise) + "\",\"timeSpentSeconds\":10}"))
                    .andExpect(status().isOk());
        }

        expectSimulatorXp(token, "ARRAY", 8);
        expectSimulatorXp(token, "ARRAY", 0);
        expectSimulatorXp(token, "GRAPH", 0);
        expectSimulatorXp(token, "OUTRO", 0);
    }

    private void expectSimulatorXp(String token, String simulatorType, int awarded) throws Exception {
        mockMvc.perform(post("/api/simulations/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topicId\":\"arrays\",\"simulatorType\":\"" + simulatorType
                                + "\",\"action\":\"insert\",\"milestone\":\"FIRST_RUN\",\"stateSnapshot\":\"{\\\"values\\\":[3],\\\"edges\\\":[]}\",\"operations\":[{\"action\":\"insert\",\"value\":3}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").isNumber())
                .andExpect(jsonPath("$.awarded").value(awarded));
    }

    @Test
    @DisplayName("GET /progress rejeita usuário não autenticado")
    void progress_unauthenticated() throws Exception {
        mockMvc.perform(get("/api/progress"))
                .andExpect(status().isUnauthorized());
    }

    private String registerAndGetToken() throws Exception {
        RegisterRequest req = new RegisterRequest(
                "progressuser",
                "progress@aedstudio.com",
                "Senha123!",
                "Progress User");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }
}
