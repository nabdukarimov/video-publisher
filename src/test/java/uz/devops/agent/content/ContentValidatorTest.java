package uz.devops.agent.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

class ContentValidatorTest {

    private final ContentValidator validator = new ContentValidator();

    @Test
    void validFixturePasses() {
        assertThat(validator.validate(TestJson.validPackage())).isEmpty();
    }

    @Test
    void sceneCountOutOfRange() {
        ContentPackage p = TestJson.validPackage();
        ContentPackage few = withScenes(p, p.scenes().subList(0, 4));
        assertThat(validator.validate(few)).anyMatch(e -> e.contains("sahnalar soni"));

        List<Scene> many = new ArrayList<>(p.scenes());
        many.addAll(p.scenes().subList(1, 5));
        assertThat(validator.validate(withScenes(p, many))).anyMatch(e -> e.contains("sahnalar soni"));
    }

    @Test
    void firstSceneMustBeTitle() {
        ContentPackage p = TestJson.validPackage();
        List<Scene> s = new ArrayList<>(p.scenes());
        s.set(0, s.get(1));
        assertThat(validator.validate(withScenes(p, s))).contains("birinchi sahna TITLE bo'lishi kerak");
    }

    @Test
    void blankNarration() {
        ContentPackage p = replaceScene(TestJson.validPackage(), 1,
                s -> new Scene(s.type(), s.title(), s.items(), s.code(), "  "));
        assertThat(validator.validate(p)).anyMatch(e -> e.contains("narration bo'sh"));
    }

    @Test
    void bulletsLimits() {
        ContentPackage tooMany = replaceScene(TestJson.validPackage(), 1,
                s -> new Scene(s.type(), s.title(), List.of("a", "b", "c", "d", "e"), null, s.narration()));
        assertThat(validator.validate(tooMany)).anyMatch(e -> e.contains("items soni 1–4"));

        ContentPackage tooLong = replaceScene(TestJson.validPackage(), 1,
                s -> new Scene(s.type(), s.title(), List.of("x".repeat(41)), null, s.narration()));
        assertThat(validator.validate(tooLong)).anyMatch(e -> e.contains("40 belgidan uzun"));

        ContentPackage none = replaceScene(TestJson.validPackage(), 1,
                s -> new Scene(s.type(), s.title(), null, null, s.narration()));
        assertThat(validator.validate(none)).anyMatch(e -> e.contains("items soni"));
    }

    @Test
    void flowLimits() {
        ContentPackage tooMany = replaceScene(TestJson.validPackage(), 2,
                s -> new Scene(s.type(), s.title(), List.of("1", "2", "3", "4", "5", "6", "7"), null, s.narration()));
        assertThat(validator.validate(tooMany)).anyMatch(e -> e.contains("items soni 2–6"));

        ContentPackage tooLong = replaceScene(TestJson.validPackage(), 2,
                s -> new Scene(s.type(), s.title(), List.of("bir", "y".repeat(21)), null, s.narration()));
        assertThat(validator.validate(tooLong)).anyMatch(e -> e.contains("20 belgidan uzun"));
    }

    @Test
    void codeLimits() {
        ContentPackage missing = replaceScene(TestJson.validPackage(), 3,
                s -> new Scene(s.type(), s.title(), List.of(), null, s.narration()));
        assertThat(validator.validate(missing)).anyMatch(e -> e.contains("code bo'sh"));

        ContentPackage wide = replaceScene(TestJson.validPackage(), 3,
                s -> new Scene(s.type(), s.title(), List.of(), "$ " + "a".repeat(31), s.narration()));
        assertThat(validator.validate(wide)).anyMatch(e -> e.contains("32 belgidan uzun"));

        ContentPackage tall = replaceScene(TestJson.validPackage(), 3,
                s -> new Scene(s.type(), s.title(), List.of(), "x\n".repeat(13), s.narration()));
        assertThat(validator.validate(tall)).anyMatch(e -> e.contains("12 qatordan ko'p"));
    }

    @Test
    void uzbekApostropheCountsAsOneChar() {
        // "oʻ" — U+02BB bitta belgi; 32 belgilik qator o'tishi kerak
        String line = "oʻ".repeat(16);
        assertThat(ContentValidator.length(line)).isEqualTo(32);
        ContentPackage p = replaceScene(TestJson.validPackage(), 3,
                s -> new Scene(s.type(), s.title(), List.of(), line, s.narration()));
        assertThat(validator.validate(p)).isEmpty();
    }

    @Test
    void textLimitsAndTags() {
        ContentPackage p = TestJson.validPackage();
        ContentPackage longPost = new ContentPackage(p.topic(), "a".repeat(3501), p.videoCaption(),
                p.instagramCaption(), p.scenes());
        assertThat(validator.validate(longPost)).anyMatch(e -> e.startsWith("telegramPost: 3500"));

        ContentPackage badTag = new ContentPackage(p.topic(), "<h1>Sarlavha</h1> <b>ok</b>", p.videoCaption(),
                p.instagramCaption(), p.scenes());
        assertThat(validator.validate(badTag)).containsExactly("telegramPost: ruxsat etilmagan HTML teg <h1>");

        ContentPackage longCaption = new ContentPackage(p.topic(), p.telegramPost(), "c".repeat(901),
                p.instagramCaption(), p.scenes());
        assertThat(validator.validate(longCaption)).anyMatch(e -> e.startsWith("videoCaption: 900"));
    }

    @Test
    void instagramCaptionRules() {
        ContentPackage p = TestJson.validPackage();
        ContentPackage fewTags = new ContentPackage(p.topic(), p.telegramPost(), p.videoCaption(),
                "Matn #docker #devops", p.scenes());
        assertThat(validator.validate(fewTags)).anyMatch(e -> e.contains("heshteglar soni 5–10"));

        ContentPackage html = new ContentPackage(p.topic(), p.telegramPost(), p.videoCaption(),
                "<b>Matn</b> #a #b #c #d #e", p.scenes());
        assertThat(validator.validate(html)).anyMatch(e -> e.contains("HTML teg bo'lmasligi"));

        ContentPackage tooLong = new ContentPackage(p.topic(), p.telegramPost(), p.videoCaption(),
                "x".repeat(2001), p.scenes());
        assertThat(validator.validate(tooLong)).anyMatch(e -> e.startsWith("instagramCaption: 2000"));
    }

    private static ContentPackage withScenes(ContentPackage p, List<Scene> scenes) {
        return new ContentPackage(p.topic(), p.telegramPost(), p.videoCaption(), p.instagramCaption(), scenes);
    }

    private static ContentPackage replaceScene(ContentPackage p, int index, UnaryOperator<Scene> change) {
        List<Scene> s = new ArrayList<>(p.scenes());
        s.set(index, change.apply(s.get(index)));
        return withScenes(p, s);
    }
}
