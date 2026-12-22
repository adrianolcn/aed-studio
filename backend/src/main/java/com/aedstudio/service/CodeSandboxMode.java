package com.aedstudio.service;

import java.util.Locale;

/** Onde o código enviado pelo aluno é executado. */
public enum CodeSandboxMode {
    /** Processo na própria máquina do back-end: só para desenvolvimento e testes. */
    LOCAL,
    /** Container efêmero e isolado: único modo de execução aceito fora de desenvolvimento e testes. */
    DOCKER,
    /** Nenhum código é executado; desafios e dicas continuam disponíveis para leitura. */
    DISABLED;

    public static CodeSandboxMode from(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalStateException(
                    "CODE_SANDBOX_MODE inválido: '" + value + "'. Use docker, disabled ou, em desenvolvimento, local.");
        }
    }
}
