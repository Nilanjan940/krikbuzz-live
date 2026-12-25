package com.krikbuzz;

import com.krikbuzz.simulator.BallSimulatorService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class KrikbuzzBackendApplicationTests {

    @MockitoBean
    private BallSimulatorService ballSimulatorService;

    @Test
    void contextLoads() {
    }
}
