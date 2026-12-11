package uz.devops.agent.draft;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Haqiqiy PostgreSQL bilan: {@code TEST_PG_URL} (va ixtiyoriy TEST_PG_USER / TEST_PG_PASSWORD) berilganda ishlaydi.
 * Masalan: TEST_PG_URL=jdbc:postgresql://localhost:5432/agent_test mvn test
 * (URL oddiy property sifatida beriladi: DB rejimi environment tayyorlanayotganda aniqlanadi.)
 */
@SpringBootTest(properties = {
        "spring.datasource.url=${TEST_PG_URL:}",
        "spring.datasource.username=${TEST_PG_USER:}",
        "spring.datasource.password=${TEST_PG_PASSWORD:}"
})
@EnabledIfEnvironmentVariable(named = "TEST_PG_URL", matches = ".+")
class PostgresJpaDraftStoreTest extends JpaDraftStoreContract {
}
