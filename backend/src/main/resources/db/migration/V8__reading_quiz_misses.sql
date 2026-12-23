-- Marca que o aluno já errou um quiz de leitura: o acerto seguinte vale metade do XP.
-- Fica fora de exercise_attempts para não alterar taxa de acerto, domínio e conclusão do tópico.
CREATE TABLE reading_quiz_misses (
    id          BIGSERIAL       PRIMARY KEY,
    user_id     BIGINT          NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_key   VARCHAR(100)    NOT NULL,
    missed_at   TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_reading_quiz_miss UNIQUE (user_id, event_key)
);
