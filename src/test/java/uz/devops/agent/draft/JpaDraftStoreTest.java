package uz.devops.agent.draft;

import org.springframework.boot.test.context.SpringBootTest;

/** H2 (PostgreSQL rejimi) + Flyway migratsiyasi — har doim ishlaydi. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:drafts;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa"
})
class JpaDraftStoreTest extends JpaDraftStoreContract {
}
