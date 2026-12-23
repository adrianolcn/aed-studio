package com.aedstudio.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExerciseSubmitResponse {
    private String exerciseId;
    private String topicId;
    private Boolean correct;
    /** Falta uma etapa: a resposta não foi avaliada nem gravada, e feedback diz o que fazer. */
    private boolean pending;
    private String feedback;
    private Integer awarded;
    /** Explica por que o XP veio reduzido ou não veio; nulo quando foi integral. */
    private String xpNotice;
    private Boolean topicCompleted;
    private ProgressResponse progress;
}
