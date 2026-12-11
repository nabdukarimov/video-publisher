package uz.devops.agent.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import uz.devops.agent.bot.TelegramApi;
import uz.devops.agent.content.ContentGenerationException;
import uz.devops.agent.content.ContentGenerator;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.content.Scene;
import uz.devops.agent.content.SceneType;
import uz.devops.agent.draft.Draft;
import uz.devops.agent.draft.DraftStatus;
import uz.devops.agent.draft.InMemoryDraftStore;
import uz.devops.agent.media.VideoResult;
import uz.devops.agent.media.VideoService;

class ContentPipelineTest {

    private static final long ADMIN = 777L;
    private static final ContentPackage PKG = new ContentPackage("Docker", "<b>post</b>", "caption",
            "insta & #docker", List.of(new Scene(SceneType.TITLE, "t", List.of(), null, "n")));

    private final ContentGenerator generator = mock(ContentGenerator.class);
    private final VideoService video = mock(VideoService.class);
    private final TelegramApi telegram = mock(TelegramApi.class);
    private final InMemoryDraftStore store = new InMemoryDraftStore();
    private ContentPipeline pipeline;

    @BeforeEach
    void setUp() {
        // to'g'ridan-to'g'ri executor: testda hammasi sinxron
        pipeline = new ContentPipeline(generator, video, store, telegram, ADMIN, Runnable::run);
        when(telegram.sendMessage(any(), anyString(), any())).thenReturn(321L);
    }

    @Test
    void generateSendsPreviewInOrderAndMarksPendingReview() {
        when(generator.generate("Docker")).thenReturn(PKG);
        when(video.render(eq(PKG), anyString()))
                .thenAnswer(inv -> new VideoResult(Path.of("/w/final.mp4"), 61.4, 1000, Path.of("/w")));

        Draft d = pipeline.generate("  Docker ");

        Draft saved = store.find(d.id()).orElseThrow();
        assertThat(saved.status()).isEqualTo(DraftStatus.PENDING_REVIEW);
        assertThat(saved.content()).isEqualTo(PKG);
        assertThat(saved.reviewMessageId()).isEqualTo(321L);

        InOrder order = inOrder(telegram);
        order.verify(telegram).sendVideo(ADMIN, Path.of("/w/final.mp4"), "caption", 1080, 1920, 61, null);
        order.verify(telegram).sendMessage(ADMIN, "<b>post</b>");
        order.verify(telegram).sendMessage(ADMIN, "📸 <b>Instagram caption:</b>\n<pre>insta &amp; #docker</pre>");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> kb = ArgumentCaptor.forClass(Map.class);
        order.verify(telegram).sendMessage(eq(ADMIN), contains("Draft <code>" + d.id()), kb.capture());
        assertThat(kb.getValue().toString())
                .contains("pub:" + d.id(), "regen:" + d.id(), "cancel:" + d.id());
    }

    @Test
    void failureIsReportedAndDraftMarkedFailed() {
        when(generator.generate(anyString())).thenThrow(new ContentGenerationException("Claude API xatosi 529: Overloaded"));

        Draft d = pipeline.generate("Docker");

        Draft saved = store.find(d.id()).orElseThrow();
        assertThat(saved.status()).isEqualTo(DraftStatus.FAILED);
        assertThat(saved.error()).isEqualTo("Claude API xatosi 529: Overloaded");
        verify(telegram).sendMessage(ADMIN, "❌ Tayyorlab bo'lmadi (Docker): Claude API xatosi 529: Overloaded");
        verify(telegram, never()).sendVideo(any(), any(), any(), anyInt(), anyInt(), anyInt(), any());
    }

    @Test
    void cancelOnlyOnce() {
        Draft d = store.save(Draft.create("ab12", "Docker").withStatus(DraftStatus.PENDING_REVIEW));

        assertThat(pipeline.cancel(d.id())).isTrue();
        assertThat(pipeline.cancel(d.id())).isFalse();
        assertThat(store.find("ab12").orElseThrow().status()).isEqualTo(DraftStatus.CANCELLED);
        verify(telegram, times(1)).sendMessage(ADMIN, "❌ Bekor qilindi: Docker");
    }

    @Test
    void regenerateCancelsOldAndStartsNewDraftWithSameTopic() {
        when(generator.generate("Docker")).thenReturn(PKG);
        when(video.render(any(), anyString())).thenReturn(new VideoResult(Path.of("/v.mp4"), 50, 1, Path.of("/")));
        store.save(Draft.create("old1", "Docker").withStatus(DraftStatus.PENDING_REVIEW));

        assertThat(pipeline.regenerate("old1")).isTrue();

        assertThat(store.find("old1").orElseThrow().status()).isEqualTo(DraftStatus.CANCELLED);
        verify(generator).generate("Docker");
        assertThat(pipeline.regenerate("old1")).isFalse();
        assertThat(pipeline.regenerate("yoq")).isFalse();
    }
}
