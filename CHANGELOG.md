# Changelog

## 2.3.1 - XP Preservado e Simulador Conferido

### Alterado

- O servidor refaz as operações do simulador antes de conceder XP, validar missões ou concluir tarefas. `POST /api/simulations/events` e `/api/simulations/missions/{missionId}/submit` passam a exigir `operations` e respondem `422` quando o estado não confere.
- As alternativas dos quizzes de leitura têm tamanho parecido e não trazem mais a explicação, que aparece depois do acerto.
- Depois de um erro no quiz, dá para tentar de novo sem recarregar a página.

### Corrigido

- XP ganho em outra tela durante a execução de código ou o login não se perde mais do total.
- A execução de código não segura mais uma conexão com o banco.
- Textos de quizzes: propriedade gulosa em sistemas de moedas, uso do Timsort no Java, forma simplificada da notação O e o exemplo de procedimento que não termina.

### Ao atualizar

- Publique front-end e back-end juntos. Não há migration, e o histórico e o XP já gravados não mudam.

## 2.3.0 - Correção no Servidor e Judge Mais Seguro

### Adicionado

- Resultado do judge por cenário, com casos aprovados e reprovados (#4).
- Evolução por semana no dashboard e `GET /api/analytics/weekly` (#10).
- Limite de tentativas de login por conta e por endereço, em memória e por instância.
- Parâmetro `?apiBase=` para apontar o front-end a outra API (#3).
- Limite diário de XP em exercícios dinâmicos, 100 por padrão e ajustável com `GENERATED_DAILY_XP_LIMIT`. Depois dele, o resultado é gravado sem XP.
- `docker-compose.judge-local.yml` para usar o judge local em desenvolvimento (#8).

### Alterado

- O servidor define o XP das atividades de leitura (#7) e corrige os quizzes. `POST /api/progress/xp` agora exige `answer`.
- As alternativas dos exercícios são embaralhadas. Tentativas e conclusões já gravadas continuam válidas.
- Quizzes de leitura e exercícios com alternativas dão XP cheio na primeira resposta e metade, arredondada para cima, depois de um erro. As tentativas continuam ilimitadas, e a conclusão dos tópicos não muda.
- A tarefa de simulador só é concluída depois de usar o simulador do tópico, e só aparece em tópicos que têm um. Sem o uso, a resposta não conta como erro.
- O código inicial dos desafios é um esqueleto, não mais a solução.
- O treino `ContaBancaria` do tópico TAD, conferido só na tela, deixa de valer XP. O XP já recebido permanece.
- O judge local só roda em `dev`, `test` e `e2e`. Nos demais perfis é preciso usar `docker` ou `disabled`; sem avaliador, a API responde `503` e a tela avisa (#8).
- O Docker Compose sobe com o judge desativado (#8).
- `JWT_SECRET` próprio passa a ser obrigatório fora de `dev`, `test` e `e2e`. Nesses perfis, sem chave definida, é usada uma aleatória por execução.
- O E2E roda sem esperar a matriz do CI (#5, #6).
- Versão alinhada entre back-end, front-end e changelog.

### Corrigido

- O judge local não herda as variáveis de ambiente do servidor (#1).
- O container do judge é encerrado quando o tempo limite estoura (#2).
- JSON inválido e parâmetro ausente respondem `400`, e os tópicos fortes vêm na ordem certa (#9).
- Conflito de integridade responde `409` sem a mensagem interna do banco.
- O editor de código da tela Exercícios usa o mesmo estilo do editor dos tópicos.

### Ao atualizar

- A migration `V8` cria a tabela `reading_quiz_misses` e não altera dados existentes. O XP já recebido permanece.
- Defina `JWT_SECRET` com uma chave própria, gerada com `openssl rand -base64 64`. Trocar a chave encerra as sessões abertas.
- Em produção, escolha `CODE_SANDBOX_MODE=docker` ou `disabled`.
- Atrás de um proxy reverso, ajuste `LOGIN_MAX_ATTEMPTS_PER_ADDRESS` (veja `SECURITY.md`).

## 2.2.0 - Maturidade de Repositório e Operação

### Adicionado

- Templates de issue e pull request em `.github/`.
- Workflow de CI com jobs de back-end, front-end e Playwright.
- `docker-compose.yml` para subir banco, API e front-end.
- Dockerfiles para back-end e front-end.
- `backend/pom.xml` com dependências Spring Boot/Java 17.
- Camada modular incremental em `frontend/js/`.
- Documentação de operação, sandbox e modularização do front-end.
- `ROADMAP.md` na raiz para leitura rápida no GitHub.

### Alterado

- README e manual passam a documentar caminho rápido com Docker Compose.
- Documentação passa a usar Maven direto (`mvn`) como comando padrão.
- Testes contratuais validam a presença da camada modular do front-end.

## 2.1.0 - Code Judge, Submissões e E2E

### Adicionado

- Judge Java com múltiplas assinaturas controladas.
- Persistência de submissões de código.
- Histórico de submissões por desafio.
- Métricas de código em analytics.
- Recomendações considerando desempenho em código.
- Playwright E2E real com backend e frontend.
- Perfil `e2e` com H2 em memória.
- Documentação de arquitetura, API, testes, CI, segurança e roadmap.

### Alterado

- Painéis de aprendizagem no front agora usam inserção segura no DOM.
- Renderização assíncrona de painéis evita duplicação.
- Feedback do sandbox permanece visível após atualização de progresso.
- CI valida Linux, Windows e macOS para backend/front e E2E no Linux.

### Corrigido

- Painéis de simulador/código não apareciam em páginas com conteúdo interno.
- Resultado do judge era apagado por rerender imediato.
- E2E navegava para um ID de página inexistente.

## 2.0.0 - Plataforma Educacional Integrada

### Adicionado

- Trilhas educacionais.
- Pré-requisitos.
- Progresso persistido.
- Exercícios fixos e dinâmicos.
- Simuladores interativos.
- XP, níveis, streak e badges.
- Recomendações.
- Analytics educacional.
- Swagger/OpenAPI.

## 1.0.0 - Base JWT e Integração

### Adicionado

- Cadastro, login, refresh token e logout.
- Cliente HTTP central no front.
- Health check público.
- Progresso inicial persistido.
