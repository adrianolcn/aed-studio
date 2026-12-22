package com.aedstudio.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Alternativas em ordem sorteada, com a letra da correta já ajustada à nova posição. */
record ShuffledOptions(List<String> options, String correctAnswer) {

    static ShuffledOptions of(List<String> options, String correctAnswer, Random random) {
        String correctOption = options.get(correctAnswer.charAt(0) - 'A');
        List<String> shuffled = new ArrayList<>(options);
        Collections.shuffle(shuffled, random);
        return new ShuffledOptions(
                List.copyOf(shuffled),
                String.valueOf((char) ('A' + shuffled.indexOf(correctOption))));
    }
}
