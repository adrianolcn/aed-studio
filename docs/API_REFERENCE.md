# API Reference

Base local padrão:

```text
http://localhost:8080
```

Swagger:

```text
http://localhost:8080/swagger-ui/index.html
```

## Health

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `GET` | `/api/health` | Não | Verifica disponibilidade pública da API |

## Auth

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `POST` | `/api/auth/register` | Não | Cadastra usuário e retorna tokens |
| `POST` | `/api/auth/login` | Não | Autentica usuário; `429` com `Retry-After` após muitas tentativas sem sucesso |
| `POST` | `/api/auth/refresh` | Não | Renova access token |
| `POST` | `/api/auth/logout` | Sim | Revoga refresh token |
| `GET` | `/api/auth/me` | Sim | Retorna usuário autenticado |

## Catálogo

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `GET` | `/api/catalog/topics` | Não | Retorna trilhas, tópicos, pré-requisitos e total oficial |

## Progresso

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `GET` | `/api/progress` | Sim | Estado consolidado de progresso |
| `POST` | `/api/progress/visit` | Sim | Registra visita a tópico |
| `POST` | `/api/progress/xp` | Sim | Corrige a resposta de um quiz de leitura e, no acerto, concede o XP definido pelo servidor, uma única vez |

`POST /api/progress/xp` recebe `topicId`, `reason` e a letra escolhida em `answer`:

```json
{ "topicId": "arrays", "reason": "quiz_arrays_q1", "answer": "B" }
```

A correção e o valor vêm do catálogo do servidor (`TopicCatalog`) e voltam em `correct` e `awarded`; `feedback` traz a explicação depois do acerto e, quando há uma, a dica da alternativa errada. Uma atividade já premiada responde `awarded: 0` e `alreadyEarned: true`. Um `reason` que não pertence ao tópico responde `422`.

| `reason` | XP |
|---|---|
| `quiz_{topicId}_q{n}` | 5 |
| `quiz_tad-q1` | 10 |

Depois de um erro no mesmo quiz, o acerto vale metade (veja [Regras de XP](#regras-de-xp)).

O XP de exercícios, missões, simuladores e desafios de código é concedido pelos próprios endpoints dessas atividades.

## Aprendizagem

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `GET` | `/api/learning/topics/{topicId}/exercises` | Sim | Lista exercícios obrigatórios do tópico |
| `POST` | `/api/learning/attempts` | Sim | Corrige exercício obrigatório |
| `POST` | `/api/learning/generated-exercises` | Sim | Gera e persiste exercício dinâmico |
| `GET` | `/api/learning/generated-exercises/history` | Sim | Histórico dos exercícios gerados |
| `POST` | `/api/learning/generated-exercises/{id}/attempts` | Sim | Corrige exercício gerado persistido |

### Regras de XP

- **Primeira resposta:** quizzes de leitura e exercícios com alternativas dão o XP cheio. Se houve erro antes do acerto, dão metade, arredondada para cima. As tentativas são ilimitadas, e a conclusão do tópico não depende do XP.
- **Exercícios dinâmicos:** valem `8 + 4 × dificuldade`, até 100 XP por aluno por dia (`GENERATED_DAILY_XP_LIMIT`). O acerto que cruza o limite recebe só o que falta. Depois disso, o resultado é gravado sem XP. O bônus de conclusão do tópico não entra na conta. O dia segue o fuso da aplicação, como a sequência de estudo.
- **Tarefa de simulador (`SIMULATOR_TASK`):** exige uma operação no simulador do tópico, registrada depois de o exercício ser gerado. Sem ela, a resposta vem com `pending: true`, `feedback` diz o que falta e nada é gravado.

`xpNotice` explica quando o XP veio reduzido ou não veio, tanto aqui quanto em `/api/progress/xp`.

## Simuladores

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `POST` | `/api/simulations/events` | Sim | Registra evento educacional do simulador; só os simuladores do próprio tópico concedem XP |
| `GET` | `/api/simulations/topics/{topicId}/missions` | Sim | Lista missões do simulador |
| `POST` | `/api/simulations/missions/{missionId}/submit` | Sim | Valida missão e concede XP idempotente |

Eventos e missões enviam `operations`, com as operações desde o estado inicial ou o último reset, e `stateSnapshot`, com o estado resultante:

```json
{
  "topicId": "arrays",
  "simulatorType": "ARRAY",
  "action": "insert",
  "milestone": "FIRST_RUN",
  "stateSnapshot": "{\"values\":[3],\"edges\":[]}",
  "operations": [{ "action": "insert", "value": 3 }]
}
```

O servidor refaz as operações e responde `422`, sem gravar nada, se o estado for outro ou se faltarem operações: uma para `FIRST_RUN`, três para `CHALLENGE_COMPLETED`. Eventos de um simulador que não é do tópico entram só no histórico, sem conferência e sem XP.

Essa conferência garante que a sequência é possível, não que uma pessoa a fez na tela.

## Code Judge

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `GET` | `/api/code/topics/{topicId}/challenges` | Sim | Lista desafios de código do tópico; `executionAvailable` e `executionMessage` dizem se o judge está ativo |
| `POST` | `/api/code/run` | Sim | Executa solução no judge e persiste submissão; `503` se o judge estiver indisponível |
| `GET` | `/api/code/submissions?topicId=&exerciseId=` | Sim | Lista histórico filtrável de submissões |
| `GET` | `/api/code/submissions/latest?exerciseId=` | Sim | Última submissão do desafio |
| `GET` | `/api/code/submissions/best?exerciseId=` | Sim | Melhor submissão do desafio |

Assinaturas suportadas:

- `solve(int[] values)`
- `solve(String input)`
- `solve(int n)`
- `solve(int[] values, int target)`
- `solve(String[] values)`

Exemplo de submissão:

```http
POST /api/code/run
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "challengeId": "arrays-code-search",
  "code": "for (int i = 0; i < values.length; i++) { if (values[i] == target) return i; } return -1;"
}
```

Resposta resumida:

```json
{
  "accepted": true,
  "status": "SUCCESS",
  "submissionId": 42,
  "passedCount": 3,
  "totalChecks": 3,
  "executionTimeMs": 211,
  "feedback": "Todos os 3 cenários passaram."
}
```

## Recomendações

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `GET` | `/api/recommendations` | Sim | Próximo passo, revisões e justificativas |

## Analytics

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| `GET` | `/api/analytics/overview` | Sim | Visão geral do aluno |
| `GET` | `/api/analytics/topics` | Sim | Métricas por tópico |
| `GET` | `/api/analytics/trails` | Sim | Métricas por trilha |
| `GET` | `/api/analytics/xp-history` | Sim | Série temporal de XP |
| `GET` | `/api/analytics/weekly?weeks=8` | Sim | Evolução por semana (1 a 26), da mais antiga para a atual; `accuracyPercent` é nulo sem tentativas |
