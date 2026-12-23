package com.aedstudio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Uma operação feita no simulador, na ordem em que aconteceu. */
public record SimulationOperation(
        @NotBlank(message = "action da operação é obrigatória") String action,
        @NotNull(message = "value da operação é obrigatório") Integer value
) {}
