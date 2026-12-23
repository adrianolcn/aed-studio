package com.aedstudio.service;

import com.aedstudio.dto.SimulationOperation;
import com.aedstudio.exception.SimulationMismatchException;

import java.util.ArrayList;
import java.util.List;

/**
 * Refaz no servidor as operações do simulador, a partir do estado inicial, para conferir o estado informado.
 *
 * As regras são as mesmas de runSimulatorAction, em frontend/aed-studio.html. Os dois lados são testados com
 * os casos de simulator-replay.json.
 */
final class SimulatorReplay {

    record State(List<Integer> values, List<List<Integer>> edges) {}

    private SimulatorReplay() {}

    static State replay(String simulatorType, List<SimulationOperation> operations) {
        boolean graph = "GRAPH".equals(simulatorType);
        State state = new State(new ArrayList<>(), new ArrayList<>());
        if (graph) {
            state.values().addAll(List.of(1, 2, 3));
            state.edges().addAll(List.of(List.of(1, 2), List.of(2, 3)));
        }
        for (SimulationOperation operation : operations) {
            switch (operation.action()) {
                case "insert" -> insert(simulatorType, state, operation.value());
                case "remove" -> remove(simulatorType, state, operation.value());
                case "search", "traverse" -> { }
                default -> throw new SimulationMismatchException("Operação desconhecida no simulador: " + operation.action());
            }
        }
        return state;
    }

    private static void insert(String simulatorType, State state, Integer value) {
        List<Integer> values = state.values();
        switch (simulatorType) {
            case "ARRAY", "LINKED_LIST", "STACK", "QUEUE" -> values.add(value);
            case "BST", "HASH_TABLE" -> {
                if (!values.contains(value)) values.add(value);
            }
            case "GRAPH" -> {
                if (values.contains(value)) return;
                if (!values.isEmpty()) state.edges().add(List.of(values.get(values.size() - 1), value));
                values.add(value);
            }
            default -> throw unknownSimulator(simulatorType);
        }
    }

    private static void remove(String simulatorType, State state, Integer value) {
        List<Integer> values = state.values();
        switch (simulatorType) {
            case "ARRAY", "LINKED_LIST", "STACK" -> {
                if (!values.isEmpty()) values.remove(values.size() - 1);
            }
            case "QUEUE" -> {
                if (!values.isEmpty()) values.remove(0);
            }
            case "BST", "HASH_TABLE", "GRAPH" -> {
                values.remove(value);
                state.edges().removeIf(edge -> edge.contains(value));
            }
            default -> throw unknownSimulator(simulatorType);
        }
    }

    private static SimulationMismatchException unknownSimulator(String simulatorType) {
        return new SimulationMismatchException("Simulador desconhecido: " + simulatorType);
    }
}
