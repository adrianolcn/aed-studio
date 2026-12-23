package com.aedstudio.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XpAwardResponse {
    private Boolean correct;
    private String feedback;
    private Integer awarded;
    private String xpNotice;
    private String eventKey;
    private Boolean alreadyEarned;
    private ProgressResponse progress;
}
