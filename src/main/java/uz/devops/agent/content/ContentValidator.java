package uz.devops.agent.content;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ContentPackage'ni limitlar bo'yicha tekshiradi. Limitlar platformalarnikidan ataylab kichik
 * (Telegram xabar 4096 / caption 1024, Instagram caption 2200).
 */
public class ContentValidator {

    public static final int MIN_SCENES = 5;
    public static final int MAX_SCENES = 8;
    public static final int TELEGRAM_POST_MAX = 3500;
    public static final int VIDEO_CAPTION_MAX = 900;
    public static final int INSTAGRAM_CAPTION_MAX = 2000;
    public static final int HASHTAGS_MIN = 5;
    public static final int HASHTAGS_MAX = 10;
    public static final int BULLETS_MAX = 4;
    public static final int BULLET_LEN_MAX = 40;
    public static final int CODE_LINES_MAX = 12;
    public static final int CODE_LINE_LEN_MAX = 32;
    public static final int FLOW_STEPS_MIN = 2;
    public static final int FLOW_STEPS_MAX = 6;
    public static final int FLOW_STEP_LEN_MAX = 20;

    private static final Set<String> TELEGRAM_TAGS = Set.of("b", "i", "code", "pre", "a");
    private static final Pattern HTML_TAG = Pattern.compile("</?([a-zA-Z][a-zA-Z0-9-]*)[^>]*>");
    private static final Pattern HASHTAG = Pattern.compile("#[\\p{L}\\p{N}_]+");

    /** Xatolar ro'yxati; bo'sh bo'lsa paket yaroqli. */
    public List<String> validate(ContentPackage p) {
        List<String> errors = new ArrayList<>();
        if (p == null) {
            errors.add("paket bo'sh");
            return errors;
        }

        checkText(errors, "telegramPost", p.telegramPost(), TELEGRAM_POST_MAX);
        checkText(errors, "videoCaption", p.videoCaption(), VIDEO_CAPTION_MAX);
        checkText(errors, "instagramCaption", p.instagramCaption(), INSTAGRAM_CAPTION_MAX);

        // telegramPost va videoCaption Telegram'ga parse_mode=HTML bilan ketadi
        checkTelegramTags(errors, "telegramPost", p.telegramPost());
        checkTelegramTags(errors, "videoCaption", p.videoCaption());
        if (p.instagramCaption() != null) {
            if (HTML_TAG.matcher(p.instagramCaption()).find()) {
                errors.add("instagramCaption: HTML teg bo'lmasligi kerak");
            }
            long tags = HASHTAG.matcher(p.instagramCaption()).results().count();
            if (tags < HASHTAGS_MIN || tags > HASHTAGS_MAX) {
                errors.add("instagramCaption: heshteglar soni " + HASHTAGS_MIN + "–" + HASHTAGS_MAX
                        + " bo'lishi kerak, hozir " + tags);
            }
        }

        List<Scene> scenes = p.scenes();
        if (scenes.size() < MIN_SCENES || scenes.size() > MAX_SCENES) {
            errors.add("sahnalar soni " + MIN_SCENES + "–" + MAX_SCENES + " bo'lishi kerak, hozir " + scenes.size());
        }
        if (!scenes.isEmpty() && (scenes.get(0) == null || scenes.get(0).type() != SceneType.TITLE)) {
            errors.add("birinchi sahna TITLE bo'lishi kerak");
        }
        for (int i = 0; i < scenes.size(); i++) {
            validateScene(errors, i + 1, scenes.get(i));
        }
        return errors;
    }

    private void validateScene(List<String> errors, int n, Scene s) {
        String at = "scenes[" + n + "]";
        if (s == null) {
            errors.add(at + ": bo'sh");
            return;
        }
        if (s.type() == null) {
            errors.add(at + ": type yo'q (TITLE, BULLETS, CODE, FLOW)");
            return;
        }
        at = at + " " + s.type();
        if (isBlank(s.title())) {
            errors.add(at + ": title bo'sh");
        }
        if (isBlank(s.narration())) {
            errors.add(at + ": narration bo'sh");
        }
        switch (s.type()) {
            case TITLE -> { /* items ixtiyoriy: subtitle */ }
            case BULLETS -> checkItems(errors, at, s.items(), 1, BULLETS_MAX, BULLET_LEN_MAX);
            case FLOW -> checkItems(errors, at, s.items(), FLOW_STEPS_MIN, FLOW_STEPS_MAX, FLOW_STEP_LEN_MAX);
            case CODE -> checkCode(errors, at, s.code());
        }
    }

    private void checkItems(List<String> errors, String at, List<String> items, int min, int max, int len) {
        if (items.size() < min || items.size() > max) {
            errors.add(at + ": items soni " + min + "–" + max + " bo'lishi kerak, hozir " + items.size());
        }
        for (String item : items) {
            if (isBlank(item)) {
                errors.add(at + ": bo'sh item");
            } else if (length(item) > len) {
                errors.add(at + ": item " + len + " belgidan uzun (" + length(item) + "): \"" + item + "\"");
            }
        }
    }

    private void checkCode(List<String> errors, String at, String code) {
        if (isBlank(code)) {
            errors.add(at + ": code bo'sh");
            return;
        }
        String[] lines = code.stripTrailing().split("\\R", -1);
        if (lines.length > CODE_LINES_MAX) {
            errors.add(at + ": code " + CODE_LINES_MAX + " qatordan ko'p (" + lines.length + ")");
        }
        for (String line : lines) {
            if (length(line) > CODE_LINE_LEN_MAX) {
                errors.add(at + ": code qatori " + CODE_LINE_LEN_MAX + " belgidan uzun (" + length(line)
                        + "): \"" + line + "\"");
            }
        }
    }

    private static void checkTelegramTags(List<String> errors, String field, String value) {
        if (value == null) {
            return;
        }
        Matcher m = HTML_TAG.matcher(value);
        while (m.find()) {
            String tag = m.group(1).toLowerCase(Locale.ROOT);
            String error = field + ": ruxsat etilmagan HTML teg <" + tag + ">";
            if (!TELEGRAM_TAGS.contains(tag) && !errors.contains(error)) {
                errors.add(error);
            }
        }
    }

    private static void checkText(List<String> errors, String field, String value, int max) {
        if (isBlank(value)) {
            errors.add(field + ": bo'sh");
        } else if (length(value) > max) {
            errors.add(field + ": " + max + " belgidan uzun (" + length(value) + ")");
        }
    }

    /** Belgilar soni Unicode code point bo'yicha (emoji va oʻ bitta belgi). */
    static int length(String s) {
        return s.codePointCount(0, s.length());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
