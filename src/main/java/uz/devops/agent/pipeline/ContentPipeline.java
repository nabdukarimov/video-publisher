package uz.devops.agent.pipeline;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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
import uz.devops.agent.publish.PublishResult;
import uz.devops.agent.publish.Publisher;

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
    private final List<Publisher> publishers;

    public ContentPipeline(ContentGenerator generator, VideoService videoService, DraftStore drafts,
                           TelegramApi telegram, Long adminChatId, Executor executor, List<Publisher> publishers) {
        this.generator = generator;
        this.videoService = videoService;
        this.drafts = drafts;
        this.telegram = telegram;
        this.adminChatId = adminChatId;
        this.executor = executor;
        this.publishers = List.copyOf(publishers);
    }

    /** Yangi draft yaratib, generatsiyani fonda boshlaydi. */
    public Draft generate(String topic) {
        Draft draft = drafts.save(Draft.create(newId(), topic.strip()));
        executor.execute(() -> run(draft.id()));
        return draft;
    }

    /** /plan: mavzularni SCHEDULED draft sifatida saqlaydi. */
    public List<Draft> plan(List<PlanItem> items) {
        return items.stream()
                .map(i -> drafts.save(Draft.scheduled(newId(), i.topic().strip(), i.publishAt())))
                .toList();
    }

    /** Rejadagi (hali boshlanmagan) mavzular, vaqti bo'yicha. */
    public List<Draft> scheduled() {
        return drafts.findByStatus(Set.of(DraftStatus.SCHEDULED)).stream()
                .sorted(java.util.Comparator.comparing(Draft::publishAt))
                .toList();
    }

    /** Vaqti kelgan rejadagi draft generatsiyasini boshlaydi (bir marta). */
    public boolean startScheduled(String id) {
        Optional<Draft> d = drafts.transition(id, Set.of(DraftStatus.SCHEDULED),
                x -> x.withStatus(DraftStatus.GENERATING));
        d.ifPresent(x -> {
            notifyAdmin("⏰ Rejadagi mavzu tayyorlanmoqda: <b>" + Html.escape(x.topic()) + "</b>");
            executor.execute(() -> run(id));
        });
        return d.isPresent();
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

    /** Ko'rib chiqilayotgan draftni barcha platformalarga fonda chiqaradi. */
    public boolean publish(String id) {
        Optional<Draft> d = drafts.transition(id, Set.of(DraftStatus.PENDING_REVIEW),
                x -> x.withStatus(DraftStatus.PUBLISHING));
        d.ifPresent(x -> executor.execute(() -> runPublish(id, publishers)));
        return d.isPresent();
    }

    /** Faqat yiqilgan platforma uchun qayta urinish. */
    public boolean retry(String id, String platform) {
        Optional<Publisher> publisher = publishers.stream()
                .filter(p -> p.name().equalsIgnoreCase(platform)).findFirst();
        boolean failedBefore = drafts.find(id)
                .map(x -> x.results().values().stream()
                        .anyMatch(r -> !r.success() && r.platform().equalsIgnoreCase(platform)))
                .orElse(false);
        if (publisher.isEmpty() || !failedBefore) {
            return false;
        }
        Optional<Draft> d = drafts.transition(id, Set.of(DraftStatus.PARTIALLY_PUBLISHED, DraftStatus.FAILED),
                x -> x.withStatus(DraftStatus.PUBLISHING));
        d.ifPresent(x -> executor.execute(() -> runPublish(id, List.of(publisher.get()))));
        return d.isPresent();
    }

    /** Publisher'lar mustaqil: biri yiqilsa (hatto exception bilan), qolganlari davom etadi. */
    void runPublish(String id, List<Publisher> targets) {
        for (Publisher p : targets) {
            Draft current = drafts.find(id).orElseThrow();
            PublishResult r;
            try {
                r = p.publish(current);
            } catch (Exception e) {
                log.error("{} publisher xatosi (draft {})", p.name(), id, e);
                r = PublishResult.fail(p.name(), ErrorMessages.oneLine(e));
            }
            PublishResult result = r;
            drafts.update(id, x -> x.withResult(result));
        }
        Draft done = drafts.update(id, x -> x.withStatus(x.publishOutcome())).orElseThrow();
        reportPublish(done);
    }

    /** "✅ Telegram / ❌ Instagram: sabab" + faqat yiqilganlar uchun retry tugmalari. */
    void reportPublish(Draft d) {
        StringBuilder text = new StringBuilder("📣 <b>" + Html.escape(d.topic()) + "</b>\n");
        List<Button> retry = new ArrayList<>();
        for (PublishResult r : d.results().values()) {
            if (r.success()) {
                text.append("✅ ").append(r.platform());
                if (r.reference() != null) {
                    text.append(": ").append(Html.escape(r.reference()));
                }
            } else {
                text.append("❌ ").append(r.platform()).append(": ").append(Html.escape(r.error()));
                retry.add(new Button("🔁 " + r.platform(),
                        "retry:" + d.id() + ":" + r.platform().toLowerCase(Locale.ROOT)));
            }
            text.append('\n');
        }
        try {
            telegram.sendMessage(adminChatId, text.toString().strip(),
                    retry.isEmpty() ? null : TelegramApi.keyboard(retry.toArray(Button[]::new)));
        } catch (Exception e) {
            log.warn("Natija admin'ga yuborilmadi: {}", ErrorMessages.oneLine(e));
        }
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
