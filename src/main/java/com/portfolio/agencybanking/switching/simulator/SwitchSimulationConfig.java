package com.portfolio.agencybanking.switching.simulator;

import org.springframework.stereotype.Component;

@Component
public class SwitchSimulationConfig {

    private SimulationScenario scenario = SimulationScenario.APPROVED;
    private long timeoutDelayMillis = 0;

    public SimulationScenario getScenario() {
        return scenario;
    }

    public void setScenario(SimulationScenario scenario) {
        this.scenario = scenario == null ? SimulationScenario.APPROVED : scenario;
    }

    public long getTimeoutDelayMillis() {
        return timeoutDelayMillis;
    }

    public void setTimeoutDelayMillis(long timeoutDelayMillis) {
        this.timeoutDelayMillis = Math.max(0, timeoutDelayMillis);
    }
}
