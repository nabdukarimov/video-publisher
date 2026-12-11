package uz.devops.agent.draft;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** DB_URL berilmasa: DataSource yo'q, draftlar xotirada. */
@SpringBootTest
class StoreModeTest {

    @Autowired
    DraftStore store;

    @Autowired
    ObjectProvider<DataSource> dataSource;

    @Test
    void inMemoryWithoutDatabase() {
        assertThat(store).isInstanceOf(InMemoryDraftStore.class);
        assertThat(dataSource.getIfAvailable()).isNull();
    }
}
