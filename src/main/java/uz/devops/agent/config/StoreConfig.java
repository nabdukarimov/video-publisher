package uz.devops.agent.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.devops.agent.draft.DraftRepository;
import uz.devops.agent.draft.DraftStore;
import uz.devops.agent.draft.InMemoryDraftStore;
import uz.devops.agent.draft.JpaDraftStore;

/** DB_URL berilsa PostgreSQL (JPA + Flyway), aks holda xotira. */
@Configuration
public class StoreConfig {

    @Configuration
    @ConditionalOnExpression("'${spring.datasource.url:}'.isBlank()")
    static class Memory {
        @Bean
        DraftStore draftStore() {
            return new InMemoryDraftStore();
        }
    }

    @Configuration
    @ConditionalOnExpression("!'${spring.datasource.url:}'.isBlank()")
    static class Database {
        @Bean
        DraftStore draftStore(DraftRepository repository, ObjectMapper mapper) {
            return new JpaDraftStore(repository, mapper);
        }
    }
}
