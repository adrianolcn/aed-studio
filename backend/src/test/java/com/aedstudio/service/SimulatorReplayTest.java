package com.aedstudio.service;

import com.aedstudio.dto.SimulationOperation;
import com.aedstudio.exception.SimulationMismatchException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("SimulatorReplay")
class SimulatorReplayTest {

    @Test
    @DisplayName("refaz os casos compartilhados com o front-end")
    void replaysSharedCases() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream json = getClass().getResourceAsStream("/simulator-replay.json")) {
            for (JsonNode example : mapper.readTree(json)) {
                List<SimulationOperation> operations = Arrays.asList(
                        mapper.treeToValue(example.get("operations"), SimulationOperation[].class));
                JsonNode state = mapper.valueToTree(
                        SimulatorReplay.replay(example.get("simulatorType").asText(), operations));
                assertEquals(example.get("values"), state.get("values"), example.toString());
                assertEquals(example.get("edges"), state.get("edges"), example.toString());
            }
        }
    }

    @Test
    @DisplayName("recusa operação e simulador desconhecidos")
    void rejectsUnknown() {
        assertThrows(SimulationMismatchException.class,
                () -> SimulatorReplay.replay("ARRAY", List.of(new SimulationOperation("fill", 1))));
        assertThrows(SimulationMismatchException.class,
                () -> SimulatorReplay.replay("OUTRO", List.of(new SimulationOperation("insert", 1))));
    }
}
