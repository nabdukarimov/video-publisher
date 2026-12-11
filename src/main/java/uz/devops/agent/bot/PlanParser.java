package uz.devops.agent.bot;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import uz.devops.agent.pipeline.PlanItem;

/**
 * /plan matnini o'qiydi: har qatorda {@code yyyy-MM-dd HH:mm Mavzu}. Vaqt berilgan zonada talqin qilinadi.
 * Bitta qator ham xato bo'lsa, hech narsa saqlanmaydi (hammasi yoki hech biri).
 */
public final class PlanParser {

    public static final int MAX_ITEMS = 50;
    public static final String FORMAT_HELP = """
            Format (har qatorda bitta mavzu):
            <code>/plan
            2026-12-15 09:00 Docker nima?
            2026-12-16 18:30 Docker volume</code>""";

    private static final Pattern LINE = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})[ T](\\d{1,2}:\\d{2})\\s+(.+)$");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H:mm");

    private PlanParser() {
    }

    public record Result(List<PlanItem> items, List<String> errors) {
        public boolean ok() {
            return errors.isEmpty() && !items.isEmpty();
        }
    }

    public static Result parse(String body, ZoneId zone, Instant now) {
        List<PlanItem> items = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        String[] lines = body == null ? new String[0] : body.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty()) {
                continue;
            }
            String at = (i + 1) + "-qator: ";
            Matcher m = LINE.matcher(line);
            if (!m.matches()) {
                errors.add(at + "\"yyyy-MM-dd HH:mm Mavzu\" ko'rinishida emas");
                continue;
            }
            Instant when;
            try {
                when = LocalDateTime.of(LocalDate.parse(m.group(1)), LocalTime.parse(m.group(2), TIME))
                        .atZone(zone).toInstant();
            } catch (DateTimeParseException e) {
                errors.add(at + "sana yoki vaqt noto'g'ri (" + m.group(1) + " " + m.group(2) + ")");
                continue;
            }
            String topic = m.group(3).strip();
            if (!when.isAfter(now)) {
                errors.add(at + "vaqt o'tib ketgan");
            } else if (topic.length() > UpdateHandler.MAX_TOPIC_LENGTH) {
                errors.add(at + "mavzu " + UpdateHandler.MAX_TOPIC_LENGTH + " belgidan uzun");
            } else {
                items.add(new PlanItem(when, topic));
            }
        }
        if (items.size() + errors.size() > MAX_ITEMS) {
            errors.add(0, "bir martada ko'pi bilan " + MAX_ITEMS + " ta mavzu");
        }
        return new Result(errors.isEmpty() ? items : List.of(), errors);
    }
}
