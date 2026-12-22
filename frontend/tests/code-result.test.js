const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const appHtml = fs.readFileSync(path.join(__dirname, '..', 'aed-studio.html'), 'utf8');

function extractFunction(name) {
  const match = new RegExp(`^function ${name}\\([\\s\\S]*?^}`, 'm').exec(appHtml);
  assert.ok(match, `função ${name} não encontrada em aed-studio.html`);
  return match[0];
}

const context = vm.createContext({});
vm.runInContext(['escapeHtml', 'parseFailedScenario', 'renderCodeResult'].map(extractFunction).join('\n'), context);
const render = result => context.renderCodeResult(result);

test('mostra cada cenário com esperado e obtido', () => {
  const html = render({
    status: 'FAILURE',
    feedback: 'A solução executou, mas ainda não passou em todos os cenários.',
    passedChecks: ['vetor vazio'],
    failedChecks: ['casos públicos esperado=6 obtido=0', 'casos com negativos esperado=10 obtido=-2'],
    passedCount: 1,
    totalChecks: 3,
  });

  assert.equal(html.match(/scenario-row pass/g).length, 1);
  assert.equal(html.match(/scenario-row fail/g).length, 2);
  assert.match(html, /casos com negativos · esperado <b>10<\/b>, obtido <b>-2<\/b>/);
  assert.match(html, /1\/3 cenários passaram/);
  assert.doesNotMatch(html, /não foi executado|não foram executados|scenario-output/);
});

test('informa cenários não executados quando o programa é interrompido', () => {
  const html = render({
    status: 'ERROR',
    feedback: 'Execução interrompida por exceder o tempo limite.',
    passedChecks: [],
    failedChecks: ['tempo limite'],
    passedCount: 0,
    totalChecks: 3,
  });

  assert.match(html, /3 cenários não foram executados\./);
  assert.match(html, /<pre class="scenario-output">tempo limite<\/pre>/);
  assert.doesNotMatch(html, /scenario-list/);
});

test('escapa a saída do programa do aluno', () => {
  const payload = '<img src=x onerror=alert(1)>';
  const html = render({
    status: 'FAILURE',
    feedback: payload,
    passedChecks: [payload],
    failedChecks: [payload, `${payload} esperado=1 obtido=2`],
    hint: payload,
    totalChecks: 3,
  });

  assert.doesNotMatch(html, /<img/);
  assert.equal(html.match(/&lt;img/g).length, 5);
});

test('os dois painéis de código usam o mesmo renderizador', () => {
  assert.equal(appHtml.match(/fb\.innerHTML = renderCodeResult\(result\);/g).length, 2);
});
