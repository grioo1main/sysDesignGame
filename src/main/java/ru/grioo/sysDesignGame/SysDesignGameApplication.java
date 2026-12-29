package ru.grioo.sysDesignGame;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import ru.grioo.sysDesignGame.simulation.SimulationEngine;

@SpringBootApplication
public class SysDesignGameApplication {

    public static void main(String[] args) {
        SpringApplication.run(SysDesignGameApplication.class, args);
    }

    /**
     * Движок не хранит состояния между запусками, поэтому один бин на приложение.
     */
    @Bean
    public SimulationEngine simulationEngine() {
        return new SimulationEngine();
    }
}
