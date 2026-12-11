package uz.devops.agent.draft;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class InMemoryDraftStoreTest {

    private final InMemoryDraftStore store = new InMemoryDraftStore();

    @Test
    void transitionOnlyFromAllowedStatus() {
        store.save(Draft.create("a", "t"));

        assertThat(store.transition("a", Set.of(DraftStatus.PENDING_REVIEW), d -> d.withStatus(DraftStatus.CANCELLED)))
                .isEmpty();
        assertThat(store.transition("a", Set.of(DraftStatus.GENERATING), d -> d.withStatus(DraftStatus.FAILED)))
                .map(Draft::status).contains(DraftStatus.FAILED);
        assertThat(store.transition("yoq", Set.of(DraftStatus.FAILED), d -> d)).isEmpty();
    }

    @Test
    void updateAndFind() {
        store.save(Draft.create("a", "t"));
        store.update("a", d -> d.withError("x"));
        assertThat(store.find("a")).map(Draft::error).contains("x");
        assertThat(store.find(null)).isEmpty();
        assertThat(store.update("yoq", d -> d)).isEmpty();
    }
}
