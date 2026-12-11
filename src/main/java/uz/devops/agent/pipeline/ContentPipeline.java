package uz.devops.agent.pipeline;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.devops.agent.bot.Html;
import uz.devops.agent.bot.TelegramApi;
import uz.devops.agent.bot.TelegramApi.Button;
import uz.devops.agent.content.ContentGenerator;
import uz.devops.agent.content.ContentPackage;
import uz.devops.agent.draft.Draft;
import uz.devops.agent.draft.DraftStatus;
import uz.devops.agent.draft.DraftStore;
import uz.devops.agent.media.SlideRenderer;
import uz.devops.agent.media.VideoResult;
import uz.devops.agent.media.VideoService;

/**
 * Mavzu → kontent → video → draft → admin'ga preview. Og'ir ish {@code pipelineExecutor}da fonda bajariladi.
 */
public class ContentPipeline {

    private static final Logger log = LoggerFactory.getLogger(ContentPipeline.class);

    private final ContentGenerator generator;
    private final VideoService videoService;
    private final DraftStore drafts;
    private final TelegramApi telegram;
    private final Long adminChatId;
    private final Executor executor;

    public ContentPipeline(ContentGenerator generator, VideoService videoService, DraftStore drafts,
                           TelegramApi telegram, Long adminChatId, Executor executor) {
        this.generator = generator;
        this.videoService = videoService;
        this.drafts = drafts;
        this.telegram = telegram;
        this.adminChatId = adminChatId;
        this.executor = executor;
    }

    /** Yangi draft yaratib, generatsiyani fonda boshlaydi. */
    public Draft generate(String topic) {
        Draft draft = drafts.save(Draft.create(newId(), topic.strip()));
        executor.execute(() -> run(draft.id()));
        return draft;
    }

    /** Ko'rib chiqilayotgan yoki yiqilgan draftni bekor qilib, shu mavzuda qaytadan tayyorlaydi. */
    public boolean regenerate(String id) {
        return drafts.transition(id, Set.of(DraftStatus.PENDING_REVIEW, DraftStatus.FAILED),
                        d -> d.withStatus(DraftStatus.CANCELLED))
                .map(old -> {
                    generate(old.topic());
                    return true;
                })
                .orElse(false);
    }

    public boolean cancel(String id) {
        return drafts.transition(id, Set.of(DraftStatus.PENDING_REVIEW, DraftStatus.FAILED),
                        d -> d.withStatus(DraftStatus.CANCELLED))
                .map(d -> {
                    notifyAdmin("❌ Bekor qilindi: " + Html.escape(d.topic()));
                    return true;
                })
                .orElse(false);
    }

    /** Bosqich 6'da publisher'lar ulanadi. */
    public boolean publish(String id) {
        notifyAdmin("ℹ️ Chiqarish (Telegram/Instagram publisher'lari) keyingi bosqichda ulanadi.");
        return false;
    }

    void run(String id) {
        Draft draft = drafts.find(id).orElseThrow();
        try {
            ContentPackage pkg = generator.generate(draft.topic());
            drafts.update(id, d -> d.withContent(pkg));
            VideoResult video = videoService.render(pkg, id);
            Draft ready = drafts.update(id, d -> d.withVideo(video.video(), video.durationSeconds())
                    .withStatus(DraftStatus.PENDING_REVIEW)).orElseThrow();
            sendPreview(ready);
        } catch (Exception e) {
            log.error("Draft {} ({}) tayyorlanmadi", id, draft.topic(), e);
            String reason = ErrorMessages.oneLine(e);
            drafts.update(id, d -> d.withStatus(DraftStatus.FAILED).withError(reason));
            notifyAdmin("❌ Tayyorlab bo'lmadi (" + Html.escape(draft.topic()) + "): " + Html.escape(reason));
        }
    }

    /** Preview tartibi: video + videoCaption → telegramPost → instagramCaption (pre) → tugmalar. */
    void sendPreview(Draft d) {
        ContentPackage c = d.content();
        telegram.sendVideo(adminChatId, d.video(), c.videoCaption(), SlideRenderer.WIDTH, SlideRenderer.HEIGHT,
                (int) Math.round(d.videoSeconds()), null);
        telegram.sendMessage(adminChatId, c.telegramPost());
        telegram.sendMessage(adminChatId, "📸 <b>Instagram caption:</b>\n<pre>" + Html.escape(c.instagramCaption())
                + "</pre>");
        long msgId = telegram.sendMessage(adminChatId,
                "📝 Draft <code>" + d.id() + "</code>: <b>" + Html.escape(d.topic()) + "</b>\n"
                        + "Video: " + Math.round(d.videoSeconds()) + " s. Nima qilamiz?",
                TelegramApi.keyboard(
                        new Button("✅ Chiqarish", "pub:" + d.id()),
                        new Button("🔄 Qayta", "regen:" + d.id()),
                        new Button("❌ Bekor", "cancel:" + d.id())));
        drafts.update(d.id(), x -> x.withReviewMessageId(msgId));
    }

    private void notifyAdmin(String html) {
        try {
            telegram.sendMessage(adminChatId, html);
        } catch (Exception e) {
            log.warn("Admin'ga xabar yuborilmadi: {}", ErrorMessages.oneLine(e));
        }
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
