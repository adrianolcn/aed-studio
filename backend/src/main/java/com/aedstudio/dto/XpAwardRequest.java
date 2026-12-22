package com.aedstudio.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class XpAwardRequest {

    @NotBlank(message = "topicId é obrigatório")
    private String topicId;

    @NotBlank(message = "reason é obrigatório")
    private String reason;

    @NotBlank(message = "answer é obrigatório")
    private String answer;
}
