package com.aedstudio.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Component
public class DockerSandboxCommandFactory {

    private final String image;
    private final String cpus;
    private final String memory;
    private final String pidsLimit;
    private final long timeoutSeconds;

    public DockerSandboxCommandFactory(
            @Value("${code.sandbox.docker-image:eclipse-temurin:17-jdk}") String image,
            @Value("${code.sandbox.docker-cpus:0.5}") String cpus,
            @Value("${code.sandbox.docker-memory:128m}") String memory,
            @Value("${code.sandbox.docker-pids-limit:64}") String pidsLimit,
            @Value("${code.sandbox.timeout-seconds:2}") long timeoutSeconds) {
        this.image = image;
        this.cpus = cpus;
        this.memory = memory;
        this.pidsLimit = pidsLimit;
        this.timeoutSeconds = timeoutSeconds;
    }

    public List<String> build(Path workspace) {
        List<String> command = new ArrayList<>();
        command.add("docker");
        command.add("run");
        command.add("--rm");
        // Com um init como PID 1, o SIGKILL do timeout abaixo alcança o processo do aluno em qualquer imagem.
        command.add("--init");
        command.add("--network");
        command.add("none");
        command.add("--cpus");
        command.add(cpus);
        command.add("--memory");
        command.add(memory);
        command.add("--pids-limit");
        command.add(pidsLimit);
        command.add("--read-only");
        command.add("--tmpfs");
        command.add("/tmp:rw,noexec,nosuid,size=64m");
        command.add("--security-opt");
        command.add("no-new-privileges");
        command.add("-v");
        command.add(workspace.toAbsolutePath() + ":/workspace:ro");
        command.add("-w");
        command.add("/workspace");
        command.add(image);
        // Matar o cliente "docker run" não para o container; o limite interno garante que ele termine sozinho.
        // A folga de 1s mantém o tempo limite do CodeExecutionService como o primeiro a disparar.
        command.add("timeout");
        command.add("-s");
        command.add("KILL");
        command.add(String.valueOf(timeoutSeconds + 1));
        command.add("sh");
        command.add("-c");
        command.add("javac /workspace/UserSolution.java -d /tmp/aed-out && java -cp /tmp/aed-out UserSolution");
        return command;
    }

    /** Falha quando o daemon não responde ou a imagem não foi baixada. */
    public List<String> buildReadinessCheck() {
        return List.of("docker", "image", "inspect", "--format", "{{.Id}}", image);
    }
}
