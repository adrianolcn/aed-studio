package com.aedstudio.config;

import com.aedstudio.service.CodeSandboxMode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import javax.tools.ToolProvider;
import java.util.Arrays;

/** Impede a aplicação de subir com o sandbox local fora de desenvolvimento e testes. */
@Slf4j
@Component
public class CodeSandboxPolicy {

    private static final Profiles LOCAL_ALLOWED = Profiles.of("(dev | test | e2e) & !prod");

    public CodeSandboxPolicy(@Value("${code.sandbox.mode}") String configuredMode, Environment environment) {
        CodeSandboxMode mode = CodeSandboxMode.from(configuredMode);
        if (mode == CodeSandboxMode.LOCAL && !environment.acceptsProfiles(LOCAL_ALLOWED)) {
            throw new IllegalStateException(
                    "CODE_SANDBOX_MODE=local só é permitido nos perfis dev, test e e2e (perfis ativos: "
                            + Arrays.toString(environment.getActiveProfiles())
                            + "). Use CODE_SANDBOX_MODE=docker para executar código em container isolado "
                            + "ou CODE_SANDBOX_MODE=disabled para subir sem execução de código.");
        }
        if (mode == CodeSandboxMode.LOCAL && ToolProvider.getSystemJavaCompiler() == null) {
            log.warn("Sandbox local exige um JDK, mas a aplicação roda em um JRE: a execução de código ficará indisponível.");
        }
        log.info("Sandbox de código: modo {}", mode);
    }
}
