package com.aedstudio.service;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class TopicCatalog {

    public static final int COMPLETION_THRESHOLD_PERCENT = 70;

    public record TrackDefinition(
            String id,
            String name,
            String description,
            int orderIndex
    ) {}

    public record TopicDefinition(
            String id,
            String title,
            String description,
            String trackId,
            String path,
            int orderIndex,
            List<String> prerequisites
    ) {}

    public record ExerciseDefinition(
            String id,
            String topicId,
            String type,
            String prompt,
            List<String> options,
            String correctAnswer,
            String correctFeedback,
            String wrongFeedback,
            boolean required,
            int xp
    ) {}

    /**
     * Quiz da página do tópico, corrigido aqui, com XP fixo e concedido uma única vez.
     * A explicação só é enviada depois do acerto; as alternativas da página não a antecipam.
     */
    public record ReadingActivity(
            String eventKey,
            String topicId,
            String correctAnswer,
            String explanation,
            Map<String, String> wrongFeedback,
            int xp
    ) {}

    private static final int READING_QUIZ_XP = 5;

    private static final List<TrackDefinition> TRACKS = List.of(
            new TrackDefinition("fundamentos", "Fundamentos", "Base conceitual para raciocinar sobre algoritmos, abstração e análise.", 1),
            new TrackDefinition("lineares", "Estruturas Lineares", "Estruturas sequenciais, acesso, memória e operações fundamentais.", 2),
            new TrackDefinition("nao-lineares", "Estruturas Não-Lineares", "Árvores, heaps e tabelas para organizar relações mais complexas.", 3),
            new TrackDefinition("ordenacao", "Algoritmos de Ordenação", "Estratégias de ordenação e comparação de custos.", 4),
            new TrackDefinition("grafos", "Algoritmos em Grafos", "Modelagem de relações, travessias e caminhos mínimos.", 5),
            new TrackDefinition("paradigmas", "Paradigmas", "Padrões de projeto algorítmico para problemas avançados.", 6)
    );

    private static final List<TopicDefinition> TOPICS = List.of(
            topic("algoritmos", "O que é um Algoritmo?", "Entenda algoritmo como procedimento finito, correto e analisável.", "fundamentos", "fundamentos/o-que-e-algoritmo", 1),
            topic("tad", "Tipo Abstrato de Dado", "Separe contrato de implementação e entenda interfaces de dados.", "fundamentos", "fundamentos/tad", 2, "algoritmos"),
            topic("notacao", "Notação Assintótica", "Compare crescimento de funções e custos de execução.", "fundamentos", "fundamentos/notacao", 3, "algoritmos"),
            topic("analise", "Análise de Algoritmos", "Estime custo temporal e espacial em cenários reais.", "fundamentos", "fundamentos/analise", 4, "notacao"),
            topic("arrays", "Arrays e Listas", "Use memória contígua e listas dinâmicas com consciência de custo.", "lineares", "lineares/arrays", 5, "tad"),
            topic("pilhas", "Pilhas e Filas", "Modele ordem de processamento LIFO e FIFO.", "lineares", "lineares/pilhas-filas", 6, "arrays"),
            topic("ll", "Listas Ligadas", "Entenda ponteiros, nós e custo de inserção/remoção.", "lineares", "lineares/listas-ligadas", 7, "pilhas"),
            topic("bst", "Árvores BST", "Organize chaves em hierarquias ordenadas.", "nao-lineares", "nao-lineares/bst", 8, "ll"),
            topic("avl", "Árvores AVL", "Mantenha árvores balanceadas para preservar O(log n).", "nao-lineares", "nao-lineares/avl", 9, "bst"),
            topic("heap", "Heaps", "Priorize elementos com invariantes locais.", "nao-lineares", "nao-lineares/heap", 10, "arrays"),
            topic("hash", "Tabelas Hash", "Mapeie chaves para posições com tratamento de colisões.", "nao-lineares", "nao-lineares/hash-tables", 11, "arrays"),
            topic("sortbase", "Algoritmos O(n²)", "Compare ordenações quadráticas como base conceitual.", "ordenacao", "ordenacao/quadraticos", 12, "analise", "arrays"),
            topic("sort", "Comparativo visual", "Compare estratégias de ordenação na prática.", "ordenacao", "ordenacao/comparativo", 13, "sortbase"),
            topic("mergesort", "Merge Sort", "Use divisão e conquista para ordenar de forma estável.", "ordenacao", "ordenacao/merge-sort", 14, "sort"),
            topic("quicksort", "Quick Sort", "Explore particionamento, pivôs e caso médio eficiente.", "ordenacao", "ordenacao/quick-sort", 15, "sort"),
            topic("grafos", "BFS e DFS", "Modele relações e percorra grafos em largura/profundidade.", "grafos", "grafos/bfs-dfs", 16, "pilhas", "ll"),
            topic("dijkstra", "Dijkstra", "Resolva caminhos mínimos com fila de prioridade.", "grafos", "grafos/dijkstra", 17, "grafos", "heap"),
            topic("dc", "Divisão e Conquista", "Quebre problemas em subproblemas independentes.", "paradigmas", "paradigmas/divisao-conquista", 18, "mergesort", "quicksort"),
            topic("pd", "Programação Dinâmica", "Reaproveite subproblemas sobrepostos com memória.", "paradigmas", "paradigmas/prog-dinamica", 19, "dc"),
            topic("guloso", "Algoritmos Gulosos", "Escolha localmente com prova de propriedade gulosa.", "paradigmas", "paradigmas/guloso", 20, "dijkstra")
    );

    private static final List<String> TOPIC_IDS = TOPICS.stream().map(TopicDefinition::id).toList();
    private static final Set<String> TOPIC_ID_SET = Set.copyOf(TOPIC_IDS);
    private static final Map<String, TopicDefinition> TOPIC_BY_ID = TOPICS.stream()
            .collect(Collectors.toUnmodifiableMap(TopicDefinition::id, Function.identity()));

    // Semente fixa: a consulta e a correção, em qualquer instância, precisam ver a mesma ordem.
    private static final long OPTION_ORDER_SEED = 127L;

    private static final List<ExerciseDefinition> EXERCISES = buildExercises();

    private static List<ExerciseDefinition> buildExercises() {
        Random random = new Random(OPTION_ORDER_SEED);
        return TOPICS.stream().map(topic -> {
            ShuffledOptions options = ShuffledOptions.of(List.of(
                    "Memorizar nomes de classes sem analisar custo.",
                    topic.description(),
                    "Ignorar invariantes e focar somente em sintaxe.",
                    "Escolher sempre a estrutura mais complexa disponível."
            ), "B", random);
            return new ExerciseDefinition(
                    topic.id() + "-check",
                    topic.id(),
                    "MULTIPLE_CHOICE",
                    "Qual afirmação melhor representa o objetivo deste tópico: " + topic.title() + "?",
                    options.options(),
                    options.correctAnswer(),
                    "Correto: você identificou o foco conceitual do tópico.",
                    "Revise a ideia central: " + topic.description(),
                    true,
                    10);
        }).toList();
    }

    private static final Map<String, ExerciseDefinition> EXERCISE_BY_ID = EXERCISES.stream()
            .collect(Collectors.toUnmodifiableMap(ExerciseDefinition::id, Function.identity()));

    // Cada entrada corresponde a um quiz de frontend/aed-studio.html, com as alternativas na mesma ordem.
    private static final Map<String, ReadingActivity> READING_ACTIVITIES = List.of(
            quiz("algoritmos", 1, "D",
                    "Viola a finitude: como o teorema foi provado, o contraexemplo não existe e a busca nunca termina."),
            quiz("algoritmos", 2, "A",
                    "A tese iguala o que é efetivamente computável ao que uma Máquina de Turing calcula. Por isso, problemas bem definidos que ela não resolve, como o da Parada, também não têm algoritmo em nenhum computador."),
            quiz("algoritmos", 3, "C",
                    "A lógica pode ser a mesma e o custo mudar: Dijkstra com array simples é O(V²); com heap binário, O((V + E) log V)."),
            new ReadingActivity("quiz_tad-q1", "tad", "B",
                    "O TAD esconde os detalhes internos atrás de um contrato: quem usa depende das operações, não da implementação.",
                    Map.of(
                    "A", "Não exatamente. Performance é uma preocupação da implementação, não do TAD. Lembre-se da caixa preta: o objetivo do TAD é organização e isolamento, não velocidade bruta.",
                    "C", "Incorreto. O TAD não elimina a necessidade de algoritmos de ordenação — ele é um conceito de encapsulamento. A ordenação de dados dentro da estrutura ainda é necessária quando aplicável.",
                    "D", "Não é isso. O TAD não gerencia memória automaticamente. O uso de memória depende da implementação concreta escolhida — um detalhe interno que o TAD deliberadamente esconde."
            ), 10),
            quiz("notacao", 1, "C",
                    "Na forma simplificada, saem a constante multiplicativa (3) e os termos de ordem menor (7n + 42). O(3n²) e O(n² + n) descrevem a mesma classe, mas não estão simplificadas."),
            quiz("analise", 1, "D",
                    "É o caso 2: log₄ 2 = 1/2, então n^(log₄ 2) = √n tem a mesma ordem de f(n), e o resultado ganha um fator log n."),
            quiz("arrays", 1, "A",
                    "Os elementos ficam contíguos, então todos os que vêm depois da posição andam uma casa. O número de deslocamentos cresce com n."),
            quiz("pilhas", 1, "C",
                    "Desfazer tira a ação do topo da primeira pilha e a põe na segunda; refazer faz o caminho inverso. Uma ação nova esvazia a pilha de refazer."),
            quiz("ll", 1, "B",
                    "Com referência ao último nó, a lista dupla acha o penúltimo por prev em O(1). Na simples, só se chega a ele a partir do início, para então atualizar next."),
            quiz("bst", 1, "D",
                    "Cada chave é maior que a anterior e vira filha direita dela. A árvore fica com 7 níveis e se comporta como uma lista."),
            quiz("avl", 1, "A",
                    "Depois do 30, o nó 10 tem fator de balanceamento −2, e o peso está no filho direito do filho direito. Uma rotação à esquerda em 10 põe o 20 na raiz."),
            quiz("heap", 1, "C",
                    "Consultar o máximo (ou o mínimo) é O(1). Como não há ordem total, procurar um valor qualquer pode exigir varrer o array inteiro: O(n)."),
            quiz("hash", 1, "D",
                    "É o Princípio da Casa dos Pombos: com n chaves em m posições e n > m, alguma posição recebe pelo menos duas chaves, seja qual for a função de hash."),
            quiz("sortbase", 1, "B",
                    "Em trechos curtos, o Insertion Sort evita chamadas e cópias, usa bem o cache e aproveita partes já ordenadas. No Java, o Timsort completa assim trechos de até 32 elementos."),
            quiz("sort", 1, "A",
                    "A partição percorre o array em sequência e não copia os dados para um array auxiliar, como o Merge Sort costuma fazer. No caso médio, os dois são O(n log n)."),
            quiz("grafos", 1, "C",
                    "BFS visita por níveis, então o primeiro caminho até um vértice tem o menor número de arestas. DFS pode chegar antes por um caminho mais longo."),
            quiz("dijkstra", 1, "D",
                    "Dijkstra trata como definitiva a distância do vértice que sai da fila. Isso só vale se seguir adiante nunca diminuir o custo, e uma aresta negativa pode diminuir."),
            quiz("dc", 1, "B",
                    "Nenhum subproblema se repete entre as metades, então não há resultado a reaproveitar. A falta de memoização é consequência disso, não a causa."),
            quiz("pd", 1, "A",
                    "W = 2³⁰ ocupa só 31 bits na entrada, mas gera cerca de 10⁹ colunas na tabela. O custo é polinomial no valor de W e exponencial no tamanho da entrada."),
            quiz("guloso", 1, "B",
                    "Para 6, o guloso devolve 4 + 1 + 1, e o ótimo é 3 + 3. Em {1, 5, 10, 25}, a escolha gulosa é ótima para qualquer troco. Isso precisa ser provado para cada sistema: a razão entre as moedas não basta.")
    ).stream().collect(Collectors.toUnmodifiableMap(ReadingActivity::eventKey, Function.identity()));

    private static ReadingActivity quiz(String topicId, int number, String correctAnswer, String explanation) {
        return new ReadingActivity("quiz_" + topicId + "_q" + number, topicId, correctAnswer, explanation, Map.of(), READING_QUIZ_XP);
    }

    private static TopicDefinition topic(String id, String title, String description, String trackId,
                                         String path, int orderIndex, String... prerequisites) {
        return new TopicDefinition(id, title, description, trackId, path, orderIndex, List.of(prerequisites));
    }

    public boolean contains(String topicId) {
        return topicId != null && TOPIC_ID_SET.contains(topicId);
    }

    public int totalTopics() {
        return TOPIC_IDS.size();
    }

    public List<String> topicIds() {
        return TOPIC_IDS;
    }

    public List<TrackDefinition> tracks() {
        return TRACKS;
    }

    public List<TopicDefinition> topics() {
        return TOPICS;
    }

    public Optional<TopicDefinition> topic(String topicId) {
        return Optional.ofNullable(TOPIC_BY_ID.get(topicId));
    }

    public List<ExerciseDefinition> exercisesForTopic(String topicId) {
        return EXERCISES.stream()
                .filter(ex -> ex.topicId().equals(topicId))
                .toList();
    }

    public Optional<ExerciseDefinition> exercise(String exerciseId) {
        return Optional.ofNullable(EXERCISE_BY_ID.get(exerciseId));
    }

    public Optional<ReadingActivity> readingActivity(String topicId, String eventKey) {
        return Optional.ofNullable(eventKey)
                .map(READING_ACTIVITIES::get)
                .filter(activity -> activity.topicId().equals(topicId));
    }

    public int requiredExercisesForTopic(String topicId) {
        return (int) exercisesForTopic(topicId).stream()
                .filter(ExerciseDefinition::required)
                .count();
    }
}
