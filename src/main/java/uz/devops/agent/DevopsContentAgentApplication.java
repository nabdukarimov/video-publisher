package uz.devops.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class DevopsContentAgentApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext ctx = SpringApplication.run(DevopsContentAgentApplication.class, args);
        // Sample rejimi: SampleRunner ishini tugatdi — scheduler/bot thread'larini kutmasdan chiqamiz
        String sample = ctx.getEnvironment().getProperty("agent.sample-file", "");
        if (!sample.isBlank()) {
            System.exit(SpringApplication.exit(ctx));
        }
    }
}
