package com.aedstudio.controller;

import com.aedstudio.dto.RegisterRequest;
import com.aedstudio.model.CodeSubmission;
import com.aedstudio.model.ExerciseAttempt;
import com.aedstudio.model.SimulationEvent;
import com.aedstudio.model.User;
import com.aedstudio.model.XpEvent;
import com.aedstudio.repository.CodeSubmissionRepository;
import com.aedstudio.repository.ExerciseAttemptRepository;
import com.aedstudio.repository.SimulationEventRepository;
import com.aedstudio.repository.UserRepository;
import com.aedstudio.repository.XpEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Evolução por semana")
class WeeklyProgressTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired XpEventRepository xpEventRepository;
    @Autowired ExerciseAttemptRepository exerciseAttemptRepository;
    @Autowired CodeSubmissionRepository codeSubmissionRepository;
    @Autowired SimulationEventRepository simulationEventRepository;

    private final LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    private String token;
    private User user;

    @BeforeEach
    void setUp() throws Exception {
        token = register("weekuser", "week@aedstudio.com");
        user = userRepository.findByEmail("week@aedstudio.com").orElseThrow();
    }

    @Test
    @DisplayName("agrupa de segunda a domingo e mantém as semanas sem atividade")
    void groupsByWeek() throws Exception {
        LocalDateTime lastMonday = monday.minusWeeks(1).atStartOfDay();
        LocalDateTime lastSunday = monday.minusDays(1).atTime(23, 59);
        xp("a", 10, lastMonday);
        xp("b", 15, lastSunday);
        xp("c", 7, monday.atStartOfDay());
        attempt(true, lastMonday.plusHours(1));
        attempt(true, lastMonday.plusHours(2));
        attempt(false, lastSunday);
        submission("SUCCESS", lastMonday.plusDays(2));
        submission("ERROR", lastMonday.plusDays(2));
        simulation(lastMonday.plusDays(3));

        weekly("?weeks=3")
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].weekStart").value(monday.minusWeeks(2).toString()))
                .andExpect(jsonPath("$[0].xp").value(0))
                .andExpect(jsonPath("$[0].activeDays").value(0))
                .andExpect(jsonPath("$[0].accuracyPercent").value(nullValue()))
                .andExpect(jsonPath("$[1].weekStart").value(monday.minusWeeks(1).toString()))
                .andExpect(jsonPath("$[1].xp").value(25))
                .andExpect(jsonPath("$[1].activeDays").value(4))
                .andExpect(jsonPath("$[1].attempts").value(3))
                .andExpect(jsonPath("$[1].correctAttempts").value(2))
                .andExpect(jsonPath("$[1].accuracyPercent").value(67))
                .andExpect(jsonPath("$[1].codeSubmissions").value(2))
                .andExpect(jsonPath("$[1].codeSuccesses").value(1))
                .andExpect(jsonPath("$[1].simulatorInteractions").value(1))
                .andExpect(jsonPath("$[2].weekStart").value(monday.toString()))
                .andExpect(jsonPath("$[2].xp").value(7));
    }

    @Test
    @DisplayName("limita o período e não mostra dados de outro aluno")
    void limitsRangeAndUser() throws Exception {
        xp("a", 10, monday.atStartOfDay());
        token = register("otherweek", "otherweek@aedstudio.com");

        weekly("").andExpect(jsonPath("$.length()").value(8)).andExpect(jsonPath("$[7].xp").value(0));
        weekly("?weeks=0").andExpect(jsonPath("$.length()").value(1));
        weekly("?weeks=999").andExpect(jsonPath("$.length()").value(26));
    }

    private ResultActions weekly(String query) throws Exception {
        return mockMvc.perform(get("/api/analytics/weekly" + query).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    private void xp(String key, int amount, LocalDateTime at) {
        xpEventRepository.save(XpEvent.builder().user(user).eventKey(key).amount(amount).earnedAt(at).build());
    }

    private void attempt(boolean correct, LocalDateTime at) {
        exerciseAttemptRepository.save(ExerciseAttempt.builder().user(user).topicId("algoritmos")
                .exerciseId("algoritmos-check").type("MULTIPLE_CHOICE").answer("B").correct(correct).attemptedAt(at).build());
    }

    private void submission(String status, LocalDateTime at) {
        codeSubmissionRepository.save(CodeSubmission.builder().user(user).topicId("algoritmos")
                .exerciseId("algoritmos-code-sum").sourceCode("return 0;").status(status).createdAt(at).build());
    }

    private void simulation(LocalDateTime at) {
        simulationEventRepository.save(SimulationEvent.builder().user(user).topicId("arrays")
                .simulatorType("ARRAY").action("insert").createdAt(at).build());
    }

    private String register(String username, String email) throws Exception {
        String body = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(username, email, "Senha123!", "Week User"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }
}
