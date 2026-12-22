package com.aedstudio.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeeklyProgressDto {
    /** Segunda-feira da semana. */
    private LocalDate weekStart;
    private Integer xp;
    private Integer activeDays;
    private Integer attempts;
    private Integer correctAttempts;
    /** Nulo quando não houve tentativa: ausência de prática não é 0% de acerto. */
    private Integer accuracyPercent;
    private Integer codeSubmissions;
    private Integer codeSuccesses;
    private Integer simulatorInteractions;
}
