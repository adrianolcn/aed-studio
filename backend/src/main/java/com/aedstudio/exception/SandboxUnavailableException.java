package com.aedstudio.exception;

/** O sandbox não pôde executar o código por causa do ambiente, não da solução do aluno. */
public class SandboxUnavailableException extends RuntimeException {
    public SandboxUnavailableException(String message) {
        super(message);
    }
}
