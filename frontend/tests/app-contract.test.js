const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const root = path.join(__dirname, '..');
const appHtml = fs.readFileSync(path.join(root, 'aed-studio.html'), 'utf8');
const loginHtml = fs.readFileSync(path.join(root, 'login.html'), 'utf8');
const apiJs = fs.readFileSync(path.join(root, 'api.js'), 'utf8');
const moduleIndexJs = fs.readFileSync(path.join(root, 'js', 'index.js'), 'utf8');

test('tela principal carrega o cliente central e exige autenticação', () => {
  assert.match(appHtml, /<script src="api\.js"><\/script>/);
  assert.match(appHtml, /AedApi\.requireAuth\(\)/);
  assert.match(appHtml, /document\.addEventListener\('DOMContentLoaded', bootstrapApp\)/);
});

test('progresso, visitas e XP da tela principal usam a API', () => {
  assert.match(appHtml, /AedApi\.getProgress\(\)/);
  assert.match(appHtml, /AedApi\.recordVisit\(pageId\)/);
  assert.match(appHtml, /AedApi\.awardXp\(getActivePageId\(\), eventKey, answer\)/);
  assert.match(appHtml, /serverProgress\.topicStates/);
  assert.match(appHtml, /state === 'LOCKED'/);
  assert.doesNotMatch(appHtml, /localStorage\.setItem\('aed_streak'/);
  assert.doesNotMatch(appHtml, /quiz_auto_'\+Date\.now/);
});

test('todo quiz de leitura da tela é corrigido pelo catálogo do servidor', () => {
  const catalog = fs.readFileSync(
    path.join(root, '..', 'backend', 'src', 'main', 'java', 'com', 'aedstudio', 'service', 'TopicCatalog.java'), 'utf8');
  const server = [
    ...[...catalog.matchAll(/quiz\("([\w-]+)", (\d+), "[A-D]",/g)].map(m => `quiz_${m[1]}_q${m[2]}`),
    ...[...catalog.matchAll(/new ReadingActivity\("([\w-]+)", "/g)].map(m => m[1]),
  ];

  const screen = [];
  appHtml.split(/<div class="page(?: active)?" id="page-/).slice(1).forEach(page => {
    const topicId = page.slice(0, page.indexOf('"'));
    page.split('class="qc"').slice(1).forEach((quiz, index) => {
      const options = [...quiz.matchAll(/class="qo" onclick="(quiz\(this\)|quizXP\(this,'([\w-]+)'\))">([A-D])\)/g)];
      assert.equal(options.map(m => m[3]).join(''), 'ABCD', `${topicId} ${index + 1}`);
      screen.push(options[0][2] ? `quiz_${options[0][2]}` : `quiz_${topicId}_q${index + 1}`);
    });
  });

  assert.ok(screen.length >= 20);
  assert.deepEqual(screen.sort(), server.sort());
});

test('a alternativa certa dos quizzes não se destaca pelo tamanho nem traz a explicação', () => {
  const catalog = fs.readFileSync(
    path.join(root, '..', 'backend', 'src', 'main', 'java', 'com', 'aedstudio', 'service', 'TopicCatalog.java'), 'utf8');
  const answers = Object.fromEntries([
    ...[...catalog.matchAll(/quiz\("([\w-]+)", (\d+), "([A-D])",/g)].map(m => [`${m[1]} ${m[2]}`, m[3]]),
    ['tad 1', /"quiz_tad-q1", "tad", "([A-D])"/.exec(catalog)[1]],
  ]);
  let total = 0;
  let longest = 0;
  appHtml.split(/<div class="page(?: active)?" id="page-/).slice(1).forEach(page => {
    const topicId = page.slice(0, page.indexOf('"'));
    page.split('class="qc"').slice(1).forEach((quiz, index) => {
      const id = `${topicId} ${index + 1}`;
      const options = [...quiz.matchAll(/class="qo" onclick="[^"]*">([A-D])\) (.*)<\/div>/g)]
        .map(m => ({ letter: m[1], text: m[2].replace(/<[^>]+>/g, '') }));
      const right = options.find(o => o.letter === answers[id]).text;
      const others = Math.max(...options.filter(o => o.letter !== answers[id]).map(o => o.text.length));
      options.forEach(o => assert.doesNotMatch(o.text, / — /, `${id}: explicação na alternativa ${o.letter}`));
      assert.ok(right.length <= others * 1.25, `${id}: a certa é bem maior que as outras`);
      total += 1;
      if (right.length > others) longest += 1;
    });
  });
  assert.equal(total, 20);
  assert.ok(longest <= total * 0.4, `a certa é a mais longa em ${longest} de ${total}`);
});

test('quiz mostra o resultado do servidor e libera nova tentativa se a correção falhar', async () => {
  const source = name => new RegExp(`^async function ${name}\\([\\s\\S]*?^}`, 'm').exec(appHtml)[0];
  const option = () => {
    const classes = new Set();
    return { style: {}, classes, classList: { add: c => classes.add(c), remove: (...cs) => cs.forEach(c => classes.delete(c)) } };
  };
  const options = [option(), option(), option()];
  options.forEach(o => { o.parentElement = { querySelectorAll: () => options }; });
  const sent = [];
  const feedback = [];
  let response = null;
  const context = vm.createContext({
    AedApi: { awardXp: async (...args) => { sent.push(args); return response; } },
    getActivePageId: () => 'arrays', getQuizEventKey: () => 'quiz_arrays_q1',
    showSyncToast() {}, showXPToast() {}, applyProgress() {},
    showQuizFeedback: (el, result) => feedback.push(result.correct),
  });
  vm.runInContext(['submitReadingAnswer', 'quiz'].map(source).join('\n'), context);

  assert.equal(await context.quiz(options[1]), null);
  assert.deepEqual(sent[0], ['arrays', 'quiz_arrays_q1', 'B']);
  assert.ok(options.every(o => o.style.pointerEvents === '' && o.classes.size === 0));

  response = { correct: false, awarded: 0 };
  await context.quiz(options[2]);
  assert.ok(options[2].classes.has('wrong'));
  assert.equal(options[0].style.pointerEvents, '');

  response = { correct: true, awarded: 5 };
  await context.quiz(options[0]);
  assert.ok(options[0].classes.has('correct'));
  assert.ok(!options[2].classes.has('wrong'));
  assert.equal(options[2].style.pointerEvents, 'none');
  assert.deepEqual(feedback, [false, true]);
});

test('dashboard educacional e exercícios são renderizados a partir da API', () => {
  assert.match(appHtml, /id="student-dashboard"/);
  assert.match(appHtml, /id="next-topic-list"/);
  assert.match(appHtml, /function renderDashboard\(\)/);
  assert.match(appHtml, /async function renderExercisePanel\(pageId\)/);
  assert.match(appHtml, /AedApi\.getExercises\(pageId\)/);
  assert.match(appHtml, /AedApi\.submitExercise\(ex\.id, btn\.dataset\.answer, elapsed\)/);
});

test('prática fica centralizada em Exercícios e navegação volta ao topo', () => {
  assert.match(appHtml, /id="page-exercicios"/);
  assert.match(appHtml, /id="practice-topic-select"/);
  assert.match(appHtml, /id="practice-dynamic-host"/);
  assert.match(appHtml, /id="practice-code-host"/);
  assert.match(appHtml, /\.expedition-grid \{ display: grid; grid-template-columns: 1fr 1fr; gap: 18px; margin: 18px 0 32px;/);
  assert.match(appHtml, /class="home-callout"/);
  assert.match(appHtml, /id="asymptotic-tool"/);
  assert.match(appHtml, /id="sorting-arena-tool"/);
  assert.match(appHtml, /rota pedagógica recomendada/);
  assert.match(appHtml, /modelo mental antes da manipulação/);
  assert.match(appHtml, /async function renderPracticeWorkspace\(preferredTopicId\)/);
  assert.match(appHtml, /function analyzeAsymptoticTool\(\)/);
  assert.match(appHtml, /function startSortingArena\(\)/);
  assert.match(appHtml, /function buildArenaFrames\(base, algo\)/);
  assert.match(appHtml, /function scrollMainToTop\(\)/);
  assert.match(appHtml, /function insertLearningPanel\(page, panel\) \{\s*page\.appendChild\(panel\);\s*\}/);
  assert.match(appHtml, /if\(pageId === 'exercicios'\) renderPracticeWorkspace\(\);[\s\S]*else renderSimulatorPanel\(pageId\);/);
  assert.match(appHtml, /content\.scrollTo\(\{ top: 0, left: 0, behavior: 'auto' \}\)/);
  assert.ok(appHtml.indexOf('id="ni-exercicios"') > appHtml.indexOf('id="grp-paradigmas"'));
  assert.ok(appHtml.indexOf('id="asymptotic-tool"') < appHtml.indexOf('id="practice-required-host"'));
});

test('frontend possui camada modular incremental sem migrar de framework', () => {
  assert.match(appHtml, /<script type="module" src="js\/index.js"><\/script>/);
  assert.match(loginHtml, /<script type="module" src="js\/index.js"><\/script>/);
  assert.match(moduleIndexJs, /window\.AedStudioModules/);
  assert.match(moduleIndexJs, /simulatorTypes/);
  assert.match(moduleIndexJs, /sandboxModes/);
});

test('explicações didáticas cobrem assintótica, ordenação e Dijkstra', () => {
  assert.match(appHtml, /ASYMPTOTIC_EXAMPLES/);
  assert.match(appHtml, /O\(n log n\)/);
  assert.match(appHtml, /O\(\(V \+ E\) log V\)/);
  assert.match(appHtml, /Como chegamos em/);
  assert.match(appHtml, /id="dijk-explain"/);
  assert.match(appHtml, /function dijkExplainHtml\(step\)/);
  assert.match(appHtml, /distância até/);
  assert.match(appHtml, /arenaScore\(run\)/);
});

test('fundamentos têm narrativa comparativa e ganchos pedagógicos', () => {
  assert.match(appHtml, /algoritmo não é só receita/);
  assert.match(appHtml, /Heurística:/);
  assert.match(appHtml, /Programa:/);
  assert.match(appHtml, /qual algoritmo é o melhor\?/);
  assert.match(appHtml, /tad, estrutura concreta e classe não são a mesma coisa/);
  assert.match(appHtml, /O TAD é a promessa pública/);
  assert.match(appHtml, /Use array quando:/);
  assert.match(appHtml, /Cartões comparativos: leia lado a lado, não como etapas/);
  assert.match(appHtml, /<div class="insight-icon">💡<\/div>/);
  assert.match(appHtml, /<div class="insight-title">Próximo passo<\/div>/);
  assert.doesNotMatch(appHtml, /Próxima deixa:/);
  assert.doesNotMatch(appHtml, /Deixa para o próximo tópico:/);
});

test('análise de algoritmos explica critérios, comparações e armadilhas', () => {
  assert.match(appHtml, /Analisar algoritmo é prever comportamento antes de rodar/);
  assert.match(appHtml, /A receita mental/);
  assert.match(appHtml, /Busca linear/);
  assert.match(appHtml, /Busca binária/);
  assert.match(appHtml, /Tabela hash/);
  assert.match(appHtml, /Árvore balanceada/);
  assert.match(appHtml, /Teorema Mestre sem mistério/);
  assert.match(appHtml, /armadilhas comuns/);
  assert.match(appHtml, /Cartões comparativos: escolha pelo contexto do problema/);
  assert.match(appHtml, /Checklist de leitura: use como alertas de projeto/);
});

test('estruturas explicam política de acesso, origem e problema resolvido', () => {
  assert.match(appHtml, /ordered-notes/);
  assert.match(appHtml, /Leitura guiada: origem, acesso, ganho e limite/);
  assert.match(appHtml, /Leitura guiada: problema, política, acesso e uso/);
  assert.match(appHtml, /Por que arrays foram criados\?/);
  assert.match(appHtml, /Política de acesso:<\/strong> acesso aleatório por índice/);
  assert.match(appHtml, /Como o dado é alcançado:<\/strong> por endereço base mais deslocamento/);
  assert.match(appHtml, /Política de acesso:<\/strong> acesso sequencial por nós/);
  assert.match(appHtml, /Por que listas ligadas foram criadas\?/);
  assert.match(appHtml, /Política de acesso:<\/strong> acesso restrito ao topo/);
  assert.match(appHtml, /Política de acesso:<\/strong> insere atrás, remove na frente/);
  assert.match(appHtml, /Política de acesso:<\/strong> comparação hierárquica/);
  assert.match(appHtml, /Política de acesso:<\/strong> acesso prioritário à raiz/);
  assert.match(appHtml, /Política de acesso:<\/strong> acesso por chave/);
  assert.match(appHtml, /Política de acesso:<\/strong> acesso por adjacência/);
});

test('simuladores, recomendações, analytics e exercícios dinâmicos estão integrados à API', () => {
  assert.match(appHtml, /SIMULATOR_CONFIGS/);
  assert.match(appHtml, /type:'ARRAY'/);
  assert.match(appHtml, /type:'STACK'/);
  assert.match(appHtml, /type:'QUEUE'/);
  assert.match(appHtml, /type:'LINKED_LIST'/);
  assert.match(appHtml, /type:'BST'/);
  assert.match(appHtml, /type:'HASH_TABLE'/);
  assert.match(appHtml, /type:'GRAPH'/);
  assert.match(appHtml, /AedApi\.recordSimulationEvent/);
  assert.match(appHtml, /AedApi\.getSimulatorMissions/);
  assert.match(appHtml, /AedApi\.submitSimulatorMission/);
  assert.match(appHtml, /AedApi\.getRecommendations\(\)/);
  assert.match(appHtml, /AedApi\.getAnalyticsOverview\(\)/);
  assert.match(appHtml, /AedApi\.getXpHistory\(\)/);
  assert.match(appHtml, /AedApi\.generateExercise\(pageId, difficulty\)/);
  assert.match(appHtml, /AedApi\.submitGeneratedExercise\(exercise\.id, btn\.dataset\.answer, elapsed\)/);
  assert.match(appHtml, /AedApi\.getCodeChallenges\(pageId\)/);
  assert.match(appHtml, /AedApi\.runCode\(challenge\.id/);
  assert.match(appHtml, /AedApi\.getCodeSubmissions/);
  assert.match(appHtml, /histórico de submissões/);
  assert.match(appHtml, /challenge\.signature/);
  assert.match(appHtml, /result\.submissionId/);
  assert.match(appHtml, /result\.executionTimeMs/);
  assert.match(appHtml, /dica conceitual/);
  assert.match(appHtml, /pseudoSkeleton/);
  assert.match(appHtml, /passedCount/);
  assert.match(appHtml, /riskLevel/);
  assert.match(appHtml, /suggestedActivity/);
  assert.match(appHtml, /didacticFocus/);
  assert.match(appHtml, /id="recommendation-primary"/);
  assert.match(appHtml, /id="analytics-overview"/);
  assert.match(appHtml, /base do explorador/);
  assert.match(appHtml, /mapa de progresso/);
  assert.match(appHtml, /sandbox de código/);
  assert.match(appHtml, /validar missão/);
});

test('retorno da resposta mostra XP, aviso e tarefa pendente', () => {
  const source = name => new RegExp(`^function ${name}\\([\\s\\S]*?^}`, 'm').exec(appHtml)[0];
  const context = vm.createContext({});
  vm.runInContext(source('showAnswerFeedback'), context);
  const show = result => {
    const fb = { style: {} };
    context.showAnswerFeedback(fb, { feedback: 'Texto.', awarded: 0, ...result });
    return [fb.textContent, fb.style.color];
  };

  assert.deepEqual(show({ correct: true, awarded: 10 }), ['Correto. Texto. +10 XP.', 'var(--green)']);
  assert.deepEqual(show({ correct: true, awarded: 5, xpNotice: 'Metade.' }), ['Correto. Texto. +5 XP. Metade.', 'var(--green)']);
  assert.deepEqual(show({ correct: true, xpNotice: 'Limite.' }), ['Correto. Texto. Limite.', 'var(--green)']);
  assert.deepEqual(show({ correct: false }), ['Revise e tente novamente. Texto.', 'var(--coral)']);
  assert.deepEqual(show({ correct: false, pending: true }), ['Texto.', 'var(--amber)']);
  assert.equal(appHtml.match(/showAnswerFeedback\(fb, result\);/g).length, 3);
});

test('simulador chega ao mesmo estado que o servidor recalcula', () => {
  const source = name => new RegExp(`^function ${name}\\([\\s\\S]*?^}`, 'm').exec(appHtml)[0];
  const cases = JSON.parse(fs.readFileSync(
    path.join(root, '..', 'backend', 'src', 'test', 'resources', 'simulator-replay.json'), 'utf8'));
  const context = vm.createContext({ simulatorStates: {} });
  vm.runInContext(['getSimulatorState', 'simulatorValue', 'runSimulatorAction', 'runSequenceAction', 'runStackAction',
    'runQueueAction', 'runBstAction', 'runHashAction', 'runGraphAction', 'simulatorSnapshot'].map(source).join('\n'), context);

  cases.forEach(({ simulatorType, operations, values, edges }, index) => {
    const config = { topicId: 'caso-' + index, type: simulatorType };
    const state = context.getSimulatorState(config);
    operations.forEach(({ action, value }) => context.runSimulatorAction(config, state, action, value));
    assert.deepEqual(JSON.parse(context.simulatorSnapshot(state)), { values, edges }, `${simulatorType} ${index}`);
    assert.equal(JSON.stringify(state.operations), JSON.stringify(operations));

    context.runSimulatorAction(config, state, 'reset', 0);
    assert.equal(state.operations.length, 0);
    const initial = context.getSimulatorState({ topicId: 'inicial-' + index, type: simulatorType });
    assert.equal(context.simulatorSnapshot(state), context.simulatorSnapshot(initial));
  });
  assert.equal(context.simulatorValue('2.7'), 2);
  assert.equal(context.simulatorValue(''), 0);
});

test('judge indisponível avisa o aluno e não oferece execução', () => {
  const source = name => new RegExp(`^function ${name}\\([\\s\\S]*?^}`, 'm').exec(appHtml)[0];
  let lastError = null;
  const context = vm.createContext({ AedApi: { getLastError: () => lastError } });
  vm.runInContext(['escapeHtml', 'renderJudgeNotice', 'codeRunFailureMessage'].map(source).join('\n'), context);

  assert.equal(context.renderJudgeNotice({ executionAvailable: true }), '');
  assert.equal(context.renderJudgeNotice({}), '');
  assert.match(context.renderJudgeNotice({ executionAvailable: false, executionMessage: 'desativada <aqui>' }),
    /Execução indisponível\..*desativada &lt;aqui&gt;/);

  lastError = { status: 503, message: 'O avaliador está indisponível.' };
  assert.equal(context.codeRunFailureMessage(), 'O avaliador está indisponível.');
  lastError = { status: 500, message: 'Ocorreu um erro inesperado.' };
  assert.match(context.codeRunFailureMessage(), /Verifique sua conexão/);

  assert.equal(appHtml.match(/\$\{renderJudgeNotice\(challenge\)\}/g).length, 2);
  assert.equal(appHtml.match(/fb\.textContent = codeRunFailureMessage\(\);/g).length, 2);
});

test('login usa AedApi e não usa fetch manual com credentials', () => {
  assert.match(loginHtml, /<script src="api\.js"><\/script>/);
  assert.match(loginHtml, /AedApi\.login\(email, password\)/);
  assert.match(loginHtml, /AedApi\.register\(username, email, password, fullName\)/);
  assert.doesNotMatch(loginHtml, /const API_BASE =/);
  assert.doesNotMatch(loginHtml, /credentials:\s*'include'/);
});

test('interface não expõe status técnico de API para o aluno', () => {
  assert.match(loginHtml, /Ambiente seguro/);
  assert.match(loginHtml, /v2\.3 · AED Studio/);
  assert.match(appHtml, /v2\.3 · jornada do explorador/);
  assert.doesNotMatch(loginHtml, /API verificando|API online|API offline|JWT \+ Sessão/);
  assert.doesNotMatch(appHtml, /API verificando|API online|API offline|API integrada/);
  assert.doesNotMatch(appHtml, /\.shell\.app-loading\s*\{[^}]*opacity:\s*\.(?:3|35|4)/s);
  assert.doesNotMatch(appHtml, /\.shell\.app-loading\s*\{[^}]*pointer-events:\s*none/s);
});

test('evolução por semana mostra XP, semana sem prática e tabela equivalente', () => {
  assert.match(appHtml, /id="weekly-progress"/);
  assert.match(appHtml, /AedApi\.getWeeklyProgress\(\)/);
  const source = name => new RegExp(`^function ${name}\\([\\s\\S]*?^}`, 'm').exec(appHtml)[0];
  const context = vm.createContext({});
  vm.runInContext(['countLabel', 'renderWeeklyProgress'].map(source).join('\n'), context);
  const week = (weekStart, data = {}) => ({
    weekStart, xp: 0, activeDays: 0, attempts: 0, correctAttempts: 0, accuracyPercent: null,
    codeSubmissions: 0, codeSuccesses: 0, simulatorInteractions: 0, ...data,
  });

  const html = context.renderWeeklyProgress([
    week('2026-11-30', { xp: 80, activeDays: 2, attempts: 4, correctAttempts: 3, accuracyPercent: 75 }),
    week('2026-12-07'),
    week('2026-12-14', { xp: 20, activeDays: 1, codeSubmissions: 2, codeSuccesses: 1 }),
  ]);
  assert.match(html, /Esta semana: 20 XP em 1 dia de estudo\. Semana anterior: 0 XP em 0 dias\./);
  assert.equal(html.match(/class="week-col"/g).length, 3);
  assert.equal(html.match(/<tr><th scope="row">/g).length, 3);
  assert.match(html, /Semana de 30\/11: 80 XP, 2 dias de estudo, 4 respostas · 75% de acerto/);
  assert.match(html, /Semana de 07\/12: 0 XP, 0 dias de estudo, 0 respostas · sem exercícios/);
  assert.doesNotMatch(html, /null|undefined|NaN/);

  assert.match(context.renderWeeklyProgress([week('2026-12-14')]), /Nenhuma atividade/);
});

test('versão é a mesma no backend, no pacote e no changelog', () => {
  const read = (...file) => fs.readFileSync(path.join(root, '..', ...file), 'utf8');
  const { version } = JSON.parse(read('package.json'));
  const lock = JSON.parse(read('package-lock.json'));
  assert.equal(lock.version, version);
  assert.equal(lock.packages[''].version, version);
  assert.equal(/<artifactId>aed-studio[\w-]*<\/artifactId>\s*<version>([^<]+)</.exec(read('backend', 'pom.xml'))[1], version);
  assert.equal(/^## (\S+) - /m.exec(read('CHANGELOG.md'))[1], version);
});

test('editor de código tem o mesmo estilo no tópico e em Exercícios', () => {
  assert.match(appHtml, /\.code-sandbox-panel textarea, #practice-code-host textarea \{ width: 100%; min-height: 150px;/);
});

test('health público e base configurável existem no cliente central', () => {
  assert.match(apiJs, /function resolveInitialBase\(\)/);
  assert.match(apiJs, /localStorage\.getItem\(API_BASE_KEY\)/);
  assert.match(apiJs, /async function health\(\)/);
  assert.match(apiJs, /\/api\/health/);
  assert.match(apiJs, /async function getTopicCatalog\(\)/);
  assert.match(apiJs, /\/api\/catalog\/topics/);
  assert.match(apiJs, /async function getExercises\(topicId\)/);
  assert.match(apiJs, /async function submitExercise\(exerciseId, answer/);
  assert.match(apiJs, /async function generateExercise\(topicId, difficulty/);
  assert.match(apiJs, /async function recordSimulationEvent\(topicId, simulatorType/);
  assert.match(apiJs, /async function getRecommendations\(\)/);
  assert.match(apiJs, /async function getAnalyticsOverview\(\)/);
  assert.match(apiJs, /async function getSimulatorMissions\(topicId\)/);
  assert.match(apiJs, /async function submitSimulatorMission\(missionId, stateSnapshot, operations = \[\]\)/);
  assert.match(apiJs, /async function getXpHistory\(\)/);
  assert.match(apiJs, /async function getCodeChallenges\(topicId\)/);
  assert.match(apiJs, /async function runCode\(challengeId, code\)/);
  assert.match(apiJs, /async function getCodeSubmissions/);
  assert.match(apiJs, /async function getLatestCodeSubmission\(exerciseId\)/);
  assert.match(apiJs, /async function getBestCodeSubmission\(exerciseId\)/);
});
