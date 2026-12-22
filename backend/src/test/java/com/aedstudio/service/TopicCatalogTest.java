package com.aedstudio.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("TopicCatalog - alternativas dos exercícios")
class TopicCatalogTest {

    private final TopicCatalog catalog = new TopicCatalog();

    @Test
    @DisplayName("a letra correta aponta para a descrição do tópico e varia entre os tópicos")
    void correctAnswerFollowsShuffledOption() {
        Map<String, Integer> letters = new HashMap<>();
        for (TopicCatalog.TopicDefinition topic : catalog.topics()) {
            TopicCatalog.ExerciseDefinition exercise = catalog.exercise(topic.id() + "-check").orElseThrow();
            assertEquals(topic.description(), exercise.options().get(exercise.correctAnswer().charAt(0) - 'A'));
            assertEquals(4, exercise.options().size());
            letters.merge(exercise.correctAnswer(), 1, Integer::sum);
        }
        assertEquals(4, letters.size());
        letters.forEach((letter, count) -> assertTrue(count <= 8, letter + " é a correta em " + count + " exercícios"));
    }

    @Test
    @DisplayName("o sorteio preserva as alternativas e acompanha a correta em qualquer posição")
    void shuffleTracksCorrectOption() {
        List<String> options = List.of("um", "dois", "três", "quatro");
        Map<String, Integer> letters = new HashMap<>();
        Random random = new Random(1);
        for (int i = 0; i < 100; i++) {
            ShuffledOptions shuffled = ShuffledOptions.of(options, "C", random);
            assertEquals("três", shuffled.options().get(shuffled.correctAnswer().charAt(0) - 'A'));
            assertTrue(shuffled.options().containsAll(options));
            letters.merge(shuffled.correctAnswer(), 1, Integer::sum);
        }
        assertEquals(4, letters.size());
    }
}
