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
import uz.devops.agent.publish.PublishResult;
import uz.devops.agent.publish.Publisher;

class ContentPipelineTest {

    private static final long ADMIN = 777L;
    private static final ContentPackage PKG = new ContentPackage("Docker", "<b>post</b>", "caption",
            "insta & #docker", List.of(new Scene(SceneType.TITLE, "t", List.of(), null, "n")));

    private final ContentGenerator generator = mock(ContentGenerator.class);
    private final VideoService video = mock(VideoService.class);
    private final TelegramApi telegram = mock(TelegramApi.class);
    private final InMemoryDraftStore store = new InMemoryDraftStore();
    private final Publisher telegramPub = mock(Publisher.class);
    private final Publisher instagramPub = mock(Publisher.class);
    private ContentPipeline pipeline;

    @BeforeEach
    void setUp() {
        // to'g'ridan-to'g'ri executor: testda hammasi sinxron
        pipeline = new ContentPipeline(generator, video, store, telegram, ADMIN, Runnable::run,
                List.of(telegramPub, instagramPub));
        when(telegramPub.name()).thenReturn("Telegram");
        when(instagramPub.name()).thenReturn("Instagram");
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

    private Draft pending() {
        return store.save(Draft.create("ab12", "Docker").withContent(PKG)
                .withVideo(Path.of("/v.mp4"), 60).withStatus(DraftStatus.PENDING_REVIEW));
    }

    @Test
    void publishAllOk() {
        pending();
        when(telegramPub.publish(any())).thenReturn(PublishResult.ok("Telegram", "https://t.me/k/5"));
        when(instagramPub.publish(any())).thenReturn(PublishResult.ok("Instagram", "https://instagram.com/reel/x"));

        assertThat(pipeline.publish("ab12")).isTrue();

        Draft d = store.find("ab12").orElseThrow();
        assertThat(d.status()).isEqualTo(DraftStatus.PUBLISHED);
        verify(telegram).sendMessage(ADMIN,
                "📣 <b>Docker</b>\n✅ Telegram: https://t.me/k/5\n✅ Instagram: https://instagram.com/reel/x", null);
        assertThat(pipeline.publish("ab12")).as("ikkinchi bosish").isFalse();
    }

    @Test
    void oneFailsOtherContinuesAndRetryButtonOnlyForFailed() {
        pending();
        when(telegramPub.publish(any())).thenThrow(new IllegalStateException("kanal topilmadi"));
        when(instagramPub.publish(any())).thenReturn(PublishResult.ok("Instagram", null));

        pipeline.publish("ab12");

        assertThat(store.find("ab12").orElseThrow().status()).isEqualTo(DraftStatus.PARTIALLY_PUBLISHED);
        verify(instagramPub).publish(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> kb = ArgumentCaptor.forClass(Map.class);
        verify(telegram).sendMessage(eq(ADMIN), eq("📣 <b>Docker</b>\n❌ Telegram: kanal topilmadi\n✅ Instagram"),
                kb.capture());
        assertThat(kb.getValue().toString()).contains("retry:ab12:telegram").doesNotContain("instagram");
    }

    @Test
    void allFailMarksFailedAndRetryFixesIt() {
        pending();
        when(telegramPub.publish(any())).thenReturn(PublishResult.fail("Telegram", "x"));
        when(instagramPub.publish(any())).thenReturn(PublishResult.fail("Instagram", "kunlik API post limiti tugagan"));
        pipeline.publish("ab12");
        assertThat(store.find("ab12").orElseThrow().status()).isEqualTo(DraftStatus.FAILED);

        when(telegramPub.publish(any())).thenReturn(PublishResult.ok("Telegram", "ok"));
        assertThat(pipeline.retry("ab12", "telegram")).isTrue();

        Draft d = store.find("ab12").orElseThrow();
        assertThat(d.status()).isEqualTo(DraftStatus.PARTIALLY_PUBLISHED);
        assertThat(d.results().get("Telegram").success()).isTrue();
        verify(instagramPub, times(1)).publish(any());
        assertThat(pipeline.retry("ab12", "telegram")).as("endi yiqilmagan").isFalse();
        assertThat(pipeline.retry("ab12", "tiktok")).isFalse();
    }

    @Test
    void retryNotAllowedForGenerationFailure() {
        store.save(Draft.create("g1", "Docker").withStatus(DraftStatus.FAILED));
        assertThat(pipeline.retry("g1", "telegram")).isFalse();
        verify(telegramPub, never()).publish(any());
    }
}
