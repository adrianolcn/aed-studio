# Sandbox e Code Judge

O AED Studio possui um judge Java para exercícios de código com assinatura controlada. O objetivo é oferecer feedback pedagógico sem transformar o projeto em uma plataforma pública de execução arbitrária.

## Fluxo

```mermaid
sequenceDiagram
  participant U as Aluno
  participant F as Front-end
  participant A as API
  participant J as CodeExecutionService
  participant S as Sandbox
  participant D as Banco

  U->>F: envia solução
  F->>A: POST /api/code/run
  A->>J: valida desafio e usuário
  J->>J: bloqueia APIs proibidas
  J->>S: compila/executa com timeout
  S-->>J: resultado dos casos de teste
  J->>D: persiste CodeSubmission
  J->>A: feedback + progresso
  A-->>F: resposta padronizada
```

## Modos

| Modo | Uso recomendado | Observação |
|---|---|---|
| `docker` (padrão) | produção/demonstração pública | container efêmero com `--network none`, CPU/memória/PIDs limitados e timeout |
| `disabled` | ambiente sem Docker | nenhum código é executado; desafios e dicas continuam disponíveis para leitura |
| `local` | desenvolvimento e testes | usa execução local controlada e exige JDK; aceito só nos perfis `dev`, `test` e `e2e` |

A aplicação não sobe com `local` em outro perfil (nem sem perfil), nem com um valor desconhecido. A mensagem de erro diz quais modos usar.

### Judge indisponível

Com o modo `disabled`, `GET /api/code/topics/{topicId}/challenges` devolve `executionAvailable: false` e o aluno vê um aviso no lugar da execução. Se o Docker não estiver instalado, estiver parado ou sem a imagem, `POST /api/code/run` responde `503`, a causa vai para o log do servidor e nenhuma submissão é registrada.

### Docker Compose

O container do back-end não tem acesso ao Docker do host, e montar `/var/run/docker.sock` nele daria ao back-end controle sobre a máquina inteira. Por isso o `docker-compose.yml` sobe com `disabled`.

Para demonstrar o judge na sua própria máquina:

```bash
docker compose -f docker-compose.yml -f docker-compose.judge-local.yml up --build
```

Com esse arquivo, o código dos desafios roda dentro do container do back-end, sem isolamento próprio. Não use em endereço público.

### Produção

Rode o back-end em um host com o cliente Docker e acesso ao daemon, com `CODE_SANDBOX_MODE=docker` e a imagem já baixada (`docker pull eclipse-temurin:17-jdk`). O tempo limite inclui iniciar o container e compilar: o padrão é 5 segundos (2 no perfil `dev`); em servidor lento, aumente `CODE_SANDBOX_TIMEOUT_SECONDS`.

Variáveis:

- `CODE_SANDBOX_MODE`
- `CODE_SANDBOX_TIMEOUT_SECONDS`
- `CODE_SANDBOX_DOCKER_IMAGE`
- `CODE_SANDBOX_DOCKER_CPUS`
- `CODE_SANDBOX_DOCKER_MEMORY`
- `CODE_SANDBOX_DOCKER_PIDS_LIMIT`

## Medidas de Segurança Atuais

- assinatura esperada controlada por desafio;
- bloqueio preventivo de APIs perigosas;
- timeout de execução;
- processo local iniciado sem as variáveis de ambiente do servidor (`JWT_SECRET`, `DATABASE_PASSWORD` etc.);
- rejeição de escapes Unicode (`\uXXXX`), que esconderiam APIs proibidas da validação;
- persistência de submissão sem expor stacktrace sensível ao aluno;
- suporte a Docker como caminho recomendado para uso público;
- container sem rede quando executado em modo Docker;
- limite de tempo também dentro do container, que termina sozinho 1s após `CODE_SANDBOX_TIMEOUT_SECONDS`.

## Riscos Conhecidos

- validação por substring não substitui sandbox forte;
- modo `local` deve ser usado somente em desenvolvimento: o código do aluno roda com o usuário do servidor;
- desafios multi-linguagem exigirão isolamento por linguagem;
- logs devem evitar código sensível em produção.

## Evolução Recomendada

1. separar judge em worker/processo isolado;
2. limitar tamanho de código e entrada;
3. adicionar fila de execução;
4. persistir métricas de timeout/compilação por desafio;
5. criar testes E2E específicos para erro de compilação, timeout e runtime error.
