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

        boolean generated = simulatorService.generateBall(matchId);

        if (!generated) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of(
                    "error", "Match is not live or simulation is disabled.",
                    "matchId", matchId
                ));
        }

        return ResponseEntity.ok(
            Map.of(
                "message", "Simulation tick completed.",
                "matchId", matchId
            )
        );
    }
}
