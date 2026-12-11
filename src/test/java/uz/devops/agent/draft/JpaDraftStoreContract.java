package uz.devops.agent.draft;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.content.Scene;
import uz.devops.agent.content.SceneType;
import uz.devops.agent.publish.PublishResult;

/** JpaDraftStore uchun umumiy testlar; subklasslar DB'ni beradi (H2 yoki haqiqiy PostgreSQL). */
abstract class JpaDraftStoreContract {

    @Autowired
    DraftStore store;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("delete from drafts");
    }

    @Test
    void usesJpaStoreWithFlywaySchema() {
        assertThat(store).isInstanceOf(JpaDraftStore.class);
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where version = '1' and success", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void roundTripsAllFields() {
        ContentPackage pkg = new ContentPackage("Docker", "<b>post</b>", "cap", "ig #a",
                List.of(new Scene(SceneType.CODE, "Kod", List.of(), "$ docker ps", "oʻqiymiz")));
        Draft d = Draft.create("ab12", "Docker oʻrganamiz").withContent(pkg).withVideo(Path.of("/w/final.mp4"), 61.5)
                .withReviewMessageId(99L).withResult(PublishResult.ok("Telegram", "https://t.me/k/1"))
                .withResult(PublishResult.fail("Instagram", "limit")).withStatus(DraftStatus.PARTIALLY_PUBLISHED);

        store.save(d);
        Draft back = store.find("ab12").orElseThrow();

        assertThat(back.content()).isEqualTo(pkg);
        assertThat(back.topic()).isEqualTo("Docker oʻrganamiz");
        assertThat(back.video()).isEqualTo(Path.of("/w/final.mp4"));
        assertThat(back.videoSeconds()).isEqualTo(61.5);
        assertThat(back.reviewMessageId()).isEqualTo(99L);
        assertThat(back.status()).isEqualTo(DraftStatus.PARTIALLY_PUBLISHED);
        assertThat(back.results().keySet()).containsExactly("Telegram", "Instagram");
        assertThat(back.results().get("Instagram").error()).isEqualTo("limit");
        assertThat(back.createdAt().truncatedTo(ChronoUnit.MILLIS)).isEqualTo(d.createdAt().truncatedTo(ChronoUnit.MILLIS));
    }

    @Test
    void transitionIsGuardedByStatus() {
        store.save(Draft.create("a", "t").withStatus(DraftStatus.PENDING_REVIEW));

        assertThat(store.transition("a", Set.of(DraftStatus.PENDING_REVIEW), x -> x.withStatus(DraftStatus.PUBLISHING)))
                .isPresent();
        assertThat(store.transition("a", Set.of(DraftStatus.PENDING_REVIEW), x -> x.withStatus(DraftStatus.CANCELLED)))
                .isEmpty();
        assertThat(store.find("a").orElseThrow().status()).isEqualTo(DraftStatus.PUBLISHING);
        assertThat(store.update("a", x -> x.withError("e"))).map(Draft::error).contains("e");
        assertThat(store.update("yoq", x -> x)).isEmpty();
    }

    @Test
    void findDueAndByStatus() {
        Instant now = Instant.parse("2026-12-15T04:00:00Z");
        store.save(Draft.scheduled("late", "B", now.plusSeconds(60)));
        store.save(Draft.scheduled("due2", "A2", now));
        store.save(Draft.scheduled("due1", "A1", now.minusSeconds(3600)));
        store.save(Draft.create("gen", "G"));

        assertThat(store.findDue(now)).extracting(Draft::id).containsExactly("due1", "due2");
        assertThat(store.findByStatus(Set.of(DraftStatus.GENERATING))).extracting(Draft::id).containsExactly("gen");
    }
}
