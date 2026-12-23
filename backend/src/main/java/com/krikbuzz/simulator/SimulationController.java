package com.krikbuzz.simulator;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class SimulationController {

    private final BallSimulatorService simulatorService;

    public SimulationController(BallSimulatorService simulatorService) {
        this.simulatorService = simulatorService;
    }

    @PostMapping("/{matchId}/simulate")
    public ResponseEntity<?> simulate(@PathVariable String matchId) {

        if (!"demo".equals(matchId)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Match not found."));
        }

        simulatorService.generateBall();

        return ResponseEntity.ok(
            Map.of("message", "Simulation tick completed.", "matchId", matchId)
        );
    }
}
