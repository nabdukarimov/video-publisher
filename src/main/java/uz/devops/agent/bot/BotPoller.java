package uz.devops.agent.bot;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uz.devops.agent.pipeline.ErrorMessages;

/** Alohida thread'da long polling ({@code getUpdates}, timeout=25). */
public class BotPoller {

    private static final Logger log = LoggerFactory.getLogger(BotPoller.class);

    static final int POLL_TIMEOUT_SECONDS = 25;
    static final long ERROR_BACKOFF_MS = 5_000;

    private final TelegramApi telegram;
    private final UpdateHandler handler;

    private volatile boolean running;
    private Thread thread;
    private long offset;

    public BotPoller(TelegramApi telegram, UpdateHandler handler) {
        this.telegram = telegram;
        this.handler = handler;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        try {
            telegram.deleteWebhook(); // webhook o'rnatilgan bo'lsa getUpdates 409 qaytaradi
        } catch (Exception e) {
            log.warn("deleteWebhook bajarilmadi: {}", ErrorMessages.oneLine(e));
        }
        running = true;
        thread = new Thread(this::loop, "bot-poller");
        thread.setDaemon(false); // ilovani tirik ushlab turadi; SIGTERM'da Spring stop() ni chaqiradi
        thread.start();
        log.info("Bot polling boshlandi");
    }

    public synchronized void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(5_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            thread = null;
            log.info("Bot polling to'xtatildi");
        }
    }

    public boolean isRunning() {
        return running;
    }

    private void loop() {
        while (running) {
            try {
                pollOnce();
            } catch (Exception e) {
                if (!running) {
                    break;
                }
                log.warn("getUpdates xatosi: {}", ErrorMessages.oneLine(e));
                sleep(ERROR_BACKOFF_MS);
            }
        }
    }

    /** Bitta getUpdates sikli; offset har update'dan oldin suriladi (buzuq update qayta-qayta kelmasin). */
    void pollOnce() {
        JsonNode updates = telegram.getUpdates(offset, POLL_TIMEOUT_SECONDS);
        for (JsonNode update : updates) {
            offset = Math.max(offset, update.path("update_id").asLong() + 1);
            try {
                handler.handle(update);
            } catch (Exception e) {
                log.error("Update {} qayta ishlanmadi", update.path("update_id").asLong(), e);
            }
        }
    }

    long offset() {
        return offset;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
