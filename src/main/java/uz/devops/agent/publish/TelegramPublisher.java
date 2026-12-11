package uz.devops.agent.publish;

import uz.devops.agent.bot.TelegramApi;
import uz.devops.agent.draft.Draft;
import uz.devops.agent.media.SlideRenderer;
import uz.devops.agent.pipeline.ErrorMessages;

/** Kanalga avval video (videoCaption bilan), keyin telegramPost. */
public class TelegramPublisher implements Publisher {

    public static final String NAME = "Telegram";

    private final TelegramApi telegram;
    private final String channelId;

    public TelegramPublisher(TelegramApi telegram, String channelId) {
        this.telegram = telegram;
        this.channelId = channelId == null ? "" : channelId.strip();
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public PublishResult publish(Draft d) {
        if (channelId.isEmpty()) {
            return PublishResult.fail(NAME, "TELEGRAM_CHANNEL_ID berilmagan");
        }
        long videoMsg;
        try {
            videoMsg = telegram.sendVideo(channelId, d.video(), d.content().videoCaption(),
                    SlideRenderer.WIDTH, SlideRenderer.HEIGHT, (int) Math.round(d.videoSeconds()), null);
        } catch (Exception e) {
            return PublishResult.fail(NAME, ErrorMessages.oneLine(e));
        }
        try {
            long postMsg = telegram.sendMessage(channelId, d.content().telegramPost());
            return PublishResult.ok(NAME, link(postMsg));
        } catch (Exception e) {
            // video chiqdi, post chiqmadi — qayta urinishda video takrorlanadi, admin bilsin
            return PublishResult.fail(NAME, "video chiqdi (" + link(videoMsg) + "), post chiqmadi: "
                    + ErrorMessages.oneLine(e));
        }
    }

    /** @kanal uchun ochiq havola, aks holda message id. */
    String link(long messageId) {
        return channelId.startsWith("@") ? "https://t.me/" + channelId.substring(1) + "/" + messageId
                : "message_id=" + messageId;
    }
}
