package com.aedstudio;

import com.aedstudio.dto.*;
import com.aedstudio.exception.SimulationMismatchException;
import com.aedstudio.model.*;
import com.aedstudio.repository.*;
import com.aedstudio.service.ProgressService;
import com.aedstudio.service.TopicCatalog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sem transação no teste: cada chamada confirma a sua, como em uma requisição real. */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Regras de XP")
class XpRulesTest {

    @Autowired ProgressService progressService;
    @Autowired TopicCatalog topicCatalog;
    @Autowired UserRepository userRepository;
    @Autowired TopicProgressRepository topicProgressRepository;
    @Autowired XpEventRepository xpEventRepository;
    @Autowired ExerciseAttemptRepository exerciseAttemptRepository;
    @Autowired GeneratedExerciseRepository generatedExerciseRepository;
    @Autowired SimulationEventRepository simulationEventRepository;
    @Autowired ReadingQuizMissRepository readingQuizMissRepository;
    @Autowired UserBadgeRepository userBadgeRepository;
    @Autowired TransactionTemplate transaction;

    private User user;

    @BeforeEach
    void setUp() {
        user = userRepository.save(User.builder()
                .username("xprules").email("xprules@aedstudio.com").password("x").fullName("Regras de XP").build());
        for (String topicId : List.of("algoritmos", "tad", "arrays")) {
            TopicProgress progress = TopicProgress.builder().user(user).topicId(topicId).build();
            progress.markCompleted();
            topicProgressRepository.save(progress);
        }
    }

    @AfterEach
    void tearDown() {
        transaction.executeWithoutResult(status -> {
            xpEventRepository.deleteAll(xpEventRepository.findByUser(user));
            exerciseAttemptRepository.deleteAll(exerciseAttemptRepository.findByUser(user));
            simulationEventRepository.deleteAll(simulationEventRepository.findByUser(user));
            generatedExerciseRepository.deleteAll(generatedExerciseRepository.findTop20ByUserOrderByCreatedAtDesc(user));
            topicProgressRepository.deleteAll(topicProgressRepository.findByUser(user));
            userBadgeRepository.deleteAll(userBadgeRepository.findByUser(user));
            readingQuizMissRepository.deleteAll();
            userRepository.deleteById(user.getId());
        });
    }

    @Test
    @DisplayName("exercício obrigatório: cheio de primeira, metade depois de um erro")
    void requiredExercise() {
        ExerciseSubmitResponse first = submitRequired("algoritmos-check", true);
        assertEquals(10, first.getAwarded());
        assertNull(first.getXpNotice());

        assertEquals(0, submitRequired("tad-check", false).getAwarded());
        submitRequired("tad-check", false);
        ExerciseSubmitResponse retry = submitRequired("tad-check", true);
        assertEquals(5, retry.getAwarded());
        assertNotNull(retry.getXpNotice());
        assertEquals(0, submitRequired("tad-check", true).getAwarded());
        assertEquals(15, currentXp());
    }

    @Test
    @DisplayName("quiz de leitura: metade arredondada para cima e o erro não entra nas tentativas")
    void readingQuiz() {
        assertEquals(5, submitQuiz("quiz_algoritmos_q1", true).getAwarded());

        assertFalse(submitQuiz("quiz_algoritmos_q2", false).getCorrect());
        submitQuiz("quiz_algoritmos_q2", false);
        XpAwardResponse retry = submitQuiz("quiz_algoritmos_q2", true);
        assertEquals(3, retry.getAwarded());
        assertNotNull(retry.getXpNotice());
        assertEquals(List.of(), exerciseAttemptRepository.findByUser(user));
    }

    @Test
    @DisplayName("tarefa de simulador exige uso do simulador do tópico depois da geração")
    void simulatorTask() {
        LocalDateTime createdAt = LocalDateTime.now().minusMinutes(10);
        GeneratedExercise task = generated("SIMULATOR_TASK", 1, createdAt);
        simulation(user, "arrays", "ARRAY", createdAt.minusMinutes(1));
        simulation(user, "arrays", "OUTRO", createdAt.plusMinutes(1));
        simulation(user, "pilhas", "STACK", createdAt.plusMinutes(1));

        ExerciseSubmitResponse missing = submitGenerated(task, "A");
        assertTrue(missing.isPending());
        assertFalse(missing.getCorrect());
        assertTrue(missing.getFeedback().contains("Falta usar o simulador"));
        assertEquals(List.of(), exerciseAttemptRepository.findByUser(user));
        assertFalse(generatedExerciseRepository.findById(task.getId()).orElseThrow().getAnswered());

        simulation(user, "arrays", "ARRAY", createdAt.plusMinutes(2));
        assertTrue(submitGenerated(task, "B").isPending());
        ExerciseSubmitResponse done = submitGenerated(task, "A");
        assertFalse(done.isPending());
        assertTrue(done.getCorrect());
        assertEquals(12, done.getAwarded());
        assertNull(done.getXpNotice());
    }

    @Test
    @DisplayName("evento só é aceito quando as operações levam ao estado informado")
    void simulationEventIsReplayed() {
        GeneratedExercise task = generated("SIMULATOR_TASK", 1, LocalDateTime.now().minusMinutes(1));
        List<SimulationOperation> one = List.of(new SimulationOperation("insert", 3));

        assertRejected("ARRAY", "FIRST_RUN", "[3]", null);
        assertRejected("ARRAY", "FIRST_RUN", "[]", List.of());
        assertRejected("ARRAY", "FIRST_RUN", "[3,6]", one);
        assertRejected("ARRAY", null, "[9]", one);
        assertRejected("ARRAY", "CHALLENGE_COMPLETED", "[3]", one);
        assertThrows(SimulationMismatchException.class, () -> progressService.recordSimulationEvent(user,
                new SimulationEventRequest("arrays", "ARRAY", "insert", "FIRST_RUN", null, one)));
        assertEquals(List.of(), simulationEventRepository.findByUser(user));
        assertEquals(0, currentXp());
        assertTrue(submitGenerated(task, "A").isPending());

        assertEquals(8, sendEvent("ARRAY", "FIRST_RUN", "[3]", one).getAwarded());
        assertEquals(15, sendEvent("ARRAY", "CHALLENGE_COMPLETED", "[3]", List.of(
                new SimulationOperation("insert", 3), new SimulationOperation("insert", 4),
                new SimulationOperation("remove", 4))).getAwarded());
        assertTrue(submitGenerated(task, "A").getCorrect());
    }

    @Test
    @DisplayName("missão usa o estado recalculado, e validar sem operar não conta como uso")
    void missionIsReplayed() {
        GeneratedExercise task = generated("SIMULATOR_TASK", 1, LocalDateTime.now().minusMinutes(1));
        assertThrows(SimulationMismatchException.class, () -> submitMission("[1,2,3]", List.of()));
        assertFalse(submitMission("[]", List.of()).getCompleted());
        assertTrue(submitGenerated(task, "A").isPending());

        SimulationMissionSubmitResponse done = submitMission("[1,2,3]", List.of(new SimulationOperation("insert", 1),
                new SimulationOperation("insert", 2), new SimulationOperation("insert", 3)));
        assertTrue(done.getCompleted());
        assertEquals(18, done.getAwarded());
        assertFalse(submitGenerated(task, "A").isPending());
    }

    private void assertRejected(String type, String milestone, String values, List<SimulationOperation> operations) {
        assertThrows(SimulationMismatchException.class, () -> sendEvent(type, milestone, values, operations));
    }

    private SimulationEventResponse sendEvent(
            String type, String milestone, String values, List<SimulationOperation> operations) {
        return progressService.recordSimulationEvent(user, new SimulationEventRequest(
                "arrays", type, "insert", milestone, snapshot(values), operations));
    }

    private SimulationMissionSubmitResponse submitMission(String values, List<SimulationOperation> operations) {
        return progressService.submitSimulationMission(user, "arrays-map-3",
                new SimulationMissionSubmitRequest(snapshot(values), operations));
    }

    private static String snapshot(String values) {
        return "{\"values\":" + values + ",\"edges\":[]}";
    }

    @Test
    @DisplayName("uso do simulador por outro aluno não conclui a tarefa")
    void simulatorTaskIgnoresOtherUsers() {
        GeneratedExercise task = generated("SIMULATOR_TASK", 1, LocalDateTime.now().minusMinutes(10));
        User other = userRepository.save(User.builder()
                .username("xpother").email("xpother@aedstudio.com").password("x").fullName("Outro").build());
        try {
            simulation(other, "arrays", "ARRAY", LocalDateTime.now());
            assertTrue(submitGenerated(task, "A").isPending());
        } finally {
            simulationEventRepository.deleteAll(simulationEventRepository.findByUser(other));
            userRepository.delete(other);
        }
    }

    @Test
    @DisplayName("tarefa de simulador só é gerada em tópico com simulador e pode ser concluída")
    void simulatorTaskOnlyWhereSimulatorExists() {
        for (String topicId : List.of("algoritmos", "arrays")) {
            List<GeneratedExerciseDto> exercises = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                exercises.add(progressService.generateExercise(user, new GeneratedExerciseRequest(topicId, 1)));
            }
            long tasks = exercises.stream().filter(e -> "SIMULATOR_TASK".equals(e.getType())).count();
            assertEquals("arrays".equals(topicId) ? 1 : 0, tasks, topicId);
        }
    }

    @Test
    @DisplayName("limite diário: completa o que falta, grava sem XP e não paga o mesmo acerto no dia seguinte")
    void dailyLimit() {
        earnedGenerated("ontem", 90, LocalDate.now().atStartOfDay().minusSeconds(1));
        earnedGenerated("hoje", 85, LocalDate.now().atStartOfDay());
        GeneratedExercise crossing = generated("MULTIPLE_CHOICE", 3, LocalDateTime.now());
        GeneratedExercise above = generated("MULTIPLE_CHOICE", 3, LocalDateTime.now());

        ExerciseSubmitResponse partial = submitGenerated(crossing, "A");
        assertEquals(15, partial.getAwarded());
        assertTrue(partial.getXpNotice().contains("limite de 100 XP"));

        ExerciseSubmitResponse none = submitGenerated(above, "A");
        assertTrue(none.getCorrect());
        assertEquals(0, none.getAwarded());
        assertTrue(none.getXpNotice().contains("limite de 100 XP"));
        assertTrue(exerciseAttemptRepository.existsByUserAndExerciseIdAndCorrectTrue(user, above.getGeneratedId()));

        // O que foi ganho hoje passa a ser de ontem, como na virada do dia.
        xpEventRepository.deleteAll(xpEventRepository.findByUser(user));
        assertEquals(0, submitGenerated(above, "A").getAwarded());
        GeneratedExercise nextDay = generated("MULTIPLE_CHOICE", 3, LocalDateTime.now());
        submitGenerated(nextDay, "B");
        assertEquals(10, submitGenerated(nextDay, "A").getAwarded());
    }

    @Test
    @DisplayName("envios simultâneos não passam do limite nem perdem XP do total")
    void concurrentSubmissionsRespectDailyLimit() throws Exception {
        List<Callable<ExerciseSubmitResponse>> calls = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            GeneratedExercise exercise = generated("MULTIPLE_CHOICE", 3, LocalDateTime.now());
            calls.add(() -> submitGenerated(exercise, "A"));
        }
        assertEquals(100, runTogether(calls).stream().mapToInt(ExerciseSubmitResponse::getAwarded).sum());
        assertEquals(100, currentXp());
    }

    @Test
    @DisplayName("enviar todas as alternativas ao mesmo tempo grava os erros e concede XP uma vez")
    void concurrentAnswersToSameExercise() throws Exception {
        GeneratedExercise exercise = generated("MULTIPLE_CHOICE", 3, LocalDateTime.now());
        List<Callable<ExerciseSubmitResponse>> calls = new ArrayList<>();
        for (String answer : List.of("B", "C", "D", "A", "A")) calls.add(() -> submitGenerated(exercise, answer));

        int awarded = runTogether(calls).stream().mapToInt(ExerciseSubmitResponse::getAwarded).sum();
        List<ExerciseAttempt> attempts = exerciseAttemptRepository.findByUser(user).stream()
                .sorted(Comparator.comparing(ExerciseAttempt::getId)).toList();
        assertEquals(5, attempts.size());
        assertEquals(attempts.get(0).getCorrect() ? 20 : 10, awarded);
    }

    private <T> List<T> runTogether(List<Callable<T>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(calls)) results.add(future.get());
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private ExerciseSubmitResponse submitRequired(String exerciseId, boolean correct) {
        String right = topicCatalog.exercise(exerciseId).orElseThrow().correctAnswer();
        return progressService.submitExercise(user, new ExerciseSubmitRequest(exerciseId, correct ? right : other(right), 5));
    }

    private XpAwardResponse submitQuiz(String eventKey, boolean correct) {
        String right = topicCatalog.readingActivity("algoritmos", eventKey).orElseThrow().correctAnswer();
        return progressService.submitReadingAnswer(user,
                new XpAwardRequest("algoritmos", eventKey, correct ? right : other(right)));
    }

    private static String other(String answer) {
        return "A".equals(answer) ? "B" : "A";
    }

    private ExerciseSubmitResponse submitGenerated(GeneratedExercise exercise, String answer) {
        return progressService.submitGeneratedExercise(user, exercise.getGeneratedId(),
                new GeneratedExerciseSubmitRequest(answer, 5));
    }

    private int currentXp() {
        return userRepository.findById(user.getId()).orElseThrow().getXp();
    }

    private GeneratedExercise generated(String type, int difficulty, LocalDateTime createdAt) {
        return generatedExerciseRepository.save(GeneratedExercise.builder()
                .user(user).generatedId("gen-test-" + System.nanoTime()).topicId("arrays").type(type)
                .difficulty(difficulty).prompt("p").options("a\nb\nc\nd").correctAnswer("A")
                .correctFeedback("certo").wrongFeedback("errado").createdAt(createdAt).build());
    }

    private void simulation(User owner, String topicId, String simulatorType, LocalDateTime at) {
        simulationEventRepository.save(SimulationEvent.builder().user(owner).topicId(topicId)
                .simulatorType(simulatorType).action("insert").createdAt(at).build());
    }

    private void earnedGenerated(String key, int amount, LocalDateTime at) {
        xpEventRepository.save(XpEvent.builder().user(user).eventKey("generated_" + key).amount(amount).earnedAt(at).build());
    }
}
