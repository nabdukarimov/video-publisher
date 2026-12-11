package uz.devops.agent.config;

import java.util.List;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * {@code spring.datasource.url} (DB_URL) bo'sh bo'lsa, DataSource/JPA/Flyway auto-konfiguratsiyasini o'chiradi:
 * ilova DB'siz ishga tushadi va draftlar xotirada saqlanadi.
 * <p>URL environment tayyorlanayotganda ma'lum bo'lishi kerak (env, application.yml, --arg, test {@code properties});
 * keyinroq qo'shiladigan manbalar (masalan {@code @DynamicPropertySource}) bu yerda ko'rinmaydi.
 */
public class DatabaseModeEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final List<String> DB_AUTO_CONFIGS = List.of(
            "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration",
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration",
            "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration",
            "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration",
            "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        if (env.getProperty("spring.datasource.url", "").isBlank()) {
            env.getPropertySources().addLast(new MapPropertySource("agentNoDatabase",
                    Map.of("spring.autoconfigure.exclude", String.join(",", DB_AUTO_CONFIGS))));
        }
    }
}
