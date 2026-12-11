package uz.devops.agent.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import uz.devops.agent.bot.TelegramApi;
import uz.devops.agent.content.ContentGenerator;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.draft.Draft;
import uz.devops.agent.draft.DraftStatus;
import uz.devops.agent.draft.InMemoryDraftStore;
import uz.devops.agent.media.VideoResult;
import uz.devops.agent.media.VideoService;

class PlanSchedulingTest {

    private final ContentGenerator generator = mock(ContentGenerator.class);
    private final VideoService video = mock(VideoService.class);
    private final TelegramApi telegram = mock(TelegramApi.class);
    private final InMemoryDraftStore store = new InMemoryDraftStore();
    private final ContentPipeline pipeline = new ContentPipeline(generator, video, store, telegram, 7L,
            Runnable::run, List.of());

    @Test
    void planCreatesScheduledDraftsSortedByTime() {
        Instant t1 = Instant.now().plusSeconds(7200);
        Instant t2 = Instant.now().plusSeconds(3600);
        pipeline.plan(List.of(new PlanItem(t1, " B "), new PlanItem(t2, "A")));

        assertThat(pipeline.scheduled()).extracting(Draft::topic).containsExactly("A", "B");
        assertThat(pipeline.scheduled()).allMatch(d -> d.status() == DraftStatus.SCHEDULED);
    }

    @Test
    void schedulerStartsOnlyDueDraftsOnce() {
        when(generator.generate(anyString())).thenReturn(new ContentPackage("A", "p", "c", "i", List.of()));
        when(video.render(any(), anyString())).thenReturn(new VideoResult(Path.of("/v.mp4"), 50, 1, Path.of("/")));
        store.save(Draft.scheduled("due", "A", Instant.now().minusSeconds(5)));
        store.save(Draft.scheduled("later", "B", Instant.now().plusSeconds(3600)));
        PlanScheduler scheduler = new PlanScheduler(store, pipeline);

        scheduler.tick();
        scheduler.tick();

        verify(generator, times(1)).generate("A");
        assertThat(store.find("due").orElseThrow().status()).isEqualTo(DraftStatus.PENDING_REVIEW);
        assertThat(store.find("later").orElseThrow().status()).isEqualTo(DraftStatus.SCHEDULED);
        verify(telegram).sendMessage(7L, "⏰ Rejadagi mavzu tayyorlanmoqda: <b>A</b>");
    }

    @Test
    void recoveryFailsInterruptedDrafts() {
        store.save(Draft.create("g", "G"));
        store.save(Draft.create("p", "P").withStatus(DraftStatus.PUBLISHING));
        store.save(Draft.create("r", "R").withStatus(DraftStatus.PENDING_REVIEW));

        new DraftRecovery(store).run(null);

        assertThat(store.find("g").orElseThrow().status()).isEqualTo(DraftStatus.FAILED);
        assertThat(store.find("p").orElseThrow().error()).isEqualTo(DraftRecovery.REASON);
        assertThat(store.find("r").orElseThrow().status()).isEqualTo(DraftStatus.PENDING_REVIEW);
    }
}
