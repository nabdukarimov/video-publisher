package uz.devops.agent.bot;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import uz.devops.agent.draft.Draft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.devops.agent.pipeline.ContentPipeline;
import uz.devops.agent.pipeline.ErrorMessages;

/** Faqat admin chat'dan kelgan xabar va tugma bosishlarini qayta ishlaydi. */
public class UpdateHandler {

    private static final Logger log = LoggerFactory.getLogger(UpdateHandler.class);

    static final int MAX_TOPIC_LENGTH = 200;
    static final String HELP = """
            👋 Salom! Men DevOps kontent agentiman.

            Menga <b>mavzu</b> yozing, masalan: <i>Docker volume nima?</i>
            Men Telegram post, Instagram caption va vertikal video tayyorlab, sizga ko'rib chiqish uchun yuboraman.

            Tugmalar: ✅ chiqarish, 🔄 qayta tayyorlash, ❌ bekor qilish.

            /plan — mavzularni oldindan rejalashtirish (yozing: /plan, format ko'rsatiladi).""";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TelegramApi telegram;
    private final ContentPipeline pipeline;
    private final Long adminChatId;
    private final ZoneId zone;

    public UpdateHandler(TelegramApi telegram, ContentPipeline pipeline, Long adminChatId, ZoneId zone) {
        this.telegram = telegram;
        this.pipeline = pipeline;
        this.adminChatId = adminChatId;
        this.zone = zone;
    }

    public void handle(JsonNode update) {
        if (update.has("message")) {
            onMessage(update.get("message"));
        } else if (update.has("callback_query")) {
            onCallback(update.get("callback_query"));
        }
    }

    private void onMessage(JsonNode message) {
        long chatId = message.path("chat").path("id").asLong();
        if (!isAdmin(chatId)) {
            log.info("Admin bo'lmagan chat'dan xabar e'tiborsiz qoldirildi: {}", chatId);
            return;
        }
        String text = message.path("text").asText("").strip();
        if (text.isEmpty()) {
            reply("Mavzuni matn ko'rinishida yozing.");
            return;
        }
        String command = text.split("\\s", 2)[0];
        if (command.equals("/plan") || command.startsWith("/plan@")) {
            // "/plan" qatorining qolgani bo'sh bo'lsa, keyingi qator 1-qator hisoblanadi
            onPlan(text.substring(command.length()).replaceFirst("^[ \\t]*\\R", ""));
            return;
        }
        if (text.startsWith("/")) {
            reply(HELP);
            return;
        }
        if (text.length() > MAX_TOPIC_LENGTH) {
            reply("Mavzu juda uzun (" + text.length() + " belgi). " + MAX_TOPIC_LENGTH + " belgigacha yozing.");
            return;
        }
        reply("⏳ Tayyorlanmoqda: <b>" + Html.escape(text) + "</b>\nBir necha daqiqa vaqt oladi.");
        try {
            pipeline.generate(text);
        } catch (Exception e) {
            reply("❌ Boshlab bo'lmadi: " + Html.escape(ErrorMessages.oneLine(e)));
        }
    }

    private void onPlan(String body) {
        if (body.isBlank()) {
            List<Draft> planned = pipeline.scheduled();
            StringBuilder sb = new StringBuilder();
            if (planned.isEmpty()) {
                sb.append("🗓 Reja bo'sh.\n\n");
            } else {
                sb.append("🗓 <b>Reja</b> (").append(zone.getId()).append("):\n");
                planned.forEach(d -> sb.append(line(d)).append('\n'));
                sb.append('\n');
            }
            reply(sb.append(PlanParser.FORMAT_HELP).toString());
            return;
        }
        PlanParser.Result result = PlanParser.parse(body, zone, Instant.now());
        if (!result.ok()) {
            StringBuilder sb = new StringBuilder("❌ Reja saqlanmadi:\n");
            result.errors().forEach(e -> sb.append("• ").append(Html.escape(e)).append('\n'));
            reply(sb.append('\n').append(PlanParser.FORMAT_HELP).toString());
            return;
        }
        List<Draft> saved = pipeline.plan(result.items());
        StringBuilder sb = new StringBuilder("✅ " + saved.size() + " ta mavzu rejalashtirildi (" + zone.getId() + "):\n");
        saved.forEach(d -> sb.append(line(d)).append('\n'));
        reply(sb.toString().strip());
    }

    private String line(Draft d) {
        return "• " + WHEN.format(d.publishAt().atZone(zone)) + " — " + Html.escape(d.topic())
                + " <code>" + d.id() + "</code>";
    }

    private void onCallback(JsonNode cb) {
        String callbackId = cb.path("id").asText();
        JsonNode message = cb.path("message");
        long chatId = message.path("chat").path("id").asLong();
        if (!isAdmin(chatId)) {
            telegram.answerCallbackQuery(callbackId, "Ruxsat yo'q");
            return;
        }
        String[] parts = cb.path("data").asText("").split(":");
        String action = parts[0];
        String id = parts.length > 1 ? parts[1] : "";
        String platform = parts.length > 2 ? parts[2] : "";

        boolean accepted;
        String answer;
        try {
            switch (action) {
                case "pub" -> {
                    accepted = pipeline.publish(id);
                    answer = accepted ? "Chiqarilmoqda…" : "Bu draft allaqachon yopilgan";
                }
                case "retry" -> {
                    accepted = pipeline.retry(id, platform);
                    answer = accepted ? "Qayta urinilmoqda…" : "Qayta urinib bo'lmaydi";
                }
                case "regen" -> {
                    accepted = pipeline.regenerate(id);
                    answer = accepted ? "Qayta tayyorlanmoqda…" : "Bu draft allaqachon yopilgan";
                }
                case "cancel" -> {
                    accepted = pipeline.cancel(id);
                    answer = accepted ? "Bekor qilindi" : "Bu draft allaqachon yopilgan";
                }
                default -> {
                    accepted = false;
                    answer = "Noma'lum amal";
                }
            }
        } catch (Exception e) {
            log.error("Callback {} bajarilmadi", cb.path("data").asText(), e);
            accepted = false;
            answer = "Xato: " + ErrorMessages.oneLine(e);
        }

        String finalAnswer = answer;
        safely(() -> telegram.answerCallbackQuery(callbackId, finalAnswer));
        if (accepted && message.has("message_id")) {
            // ikki marta bosilmasin
            safely(() -> telegram.editMessageReplyMarkup(chatId, message.get("message_id").asLong(), null));
        }
    }

    private boolean isAdmin(long chatId) {
        return adminChatId != null && adminChatId == chatId;
    }

    private void reply(String html) {
        safely(() -> telegram.sendMessage(adminChatId, html));
    }

    private static void safely(Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            log.warn("Telegram chaqiruvi bajarilmadi: {}", ErrorMessages.oneLine(e));
        }
    }
}
