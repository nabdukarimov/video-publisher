package uz.devops.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DevopsContentAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(DevopsContentAgentApplication.class, args);
    }
}
