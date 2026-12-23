package com.aedstudio.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SimulationEventRequest {

    @NotBlank(message = "topicId é obrigatório")
    private String topicId;

    @NotBlank(message = "simulatorType é obrigatório")
    private String simulatorType;

    @NotBlank(message = "action é obrigatória")
    private String action;

    private String milestone;

    @Size(max = 4000, message = "stateSnapshot excede o tamanho máximo")
    private String stateSnapshot;

    /** Operações desde o estado inicial ou o último reset; o servidor as refaz para conferir stateSnapshot. */
    @Valid
    @Size(max = 1000, message = "operations excede o tamanho máximo; reinicie o simulador")
    private List<@NotNull SimulationOperation> operations;
}
