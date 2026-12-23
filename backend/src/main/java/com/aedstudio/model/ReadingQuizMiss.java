package com.aedstudio.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** O aluno já errou este quiz de leitura; só o primeiro erro é gravado. */
@Entity
@Table(name = "reading_quiz_misses",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "event_key"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReadingQuizMiss {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "event_key", nullable = false, length = 100)
    private String eventKey;

    @Column(name = "missed_at", nullable = false, updatable = false)
    @Builder.Default
    private LocalDateTime missedAt = LocalDateTime.now();
}
