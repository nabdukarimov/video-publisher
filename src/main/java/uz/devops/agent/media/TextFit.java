package uz.devops.agent.media;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/** Matnni kenglik bo'yicha qatorlarga bo'lish (wrap) va maydonga sig'dirish (auto-fit). */
public final class TextFit {

    private static final String ELLIPSIS = "…";

    private TextFit() {
    }

    /** Sig'dirish natijasi: tanlangan shrift, qatorlar va qator balandligi. */
    public record Result(Font font, List<String> lines, int lineHeight) {
        public int height() {
            return lines.size() * lineHeight;
        }
    }

    /**
     * Matnni so'zlar bo'yicha qatorlarga bo'ladi; {@code \n} majburiy yangi qator.
     * Kenglikka sig'maydigan uzun so'z belgilar bo'yicha bo'linadi.
     */
    public static List<String> wrap(String text, FontMetrics fm, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return lines;
        }
        for (String paragraph : text.split("\\R", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.trim().split("\\s+")) {
                if (word.isEmpty()) {
                    continue;
                }
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (fm.stringWidth(candidate) <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (!line.isEmpty()) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                // so'z o'zi ham sig'masa — belgilar bo'yicha bo'lamiz
                String rest = word;
                while (fm.stringWidth(rest) > maxWidth) {
                    int cut = fitPrefix(rest, fm, maxWidth);
                    lines.add(rest.substring(0, cut));
                    rest = rest.substring(cut);
                }
                line.append(rest);
            }
            lines.add(line.toString());
        }
        return lines;
    }

    /**
     * Shrift o'lchamini {@code maxSize}dan {@code minSize}gacha kamaytirib, matn maydonga
     * ({@code maxWidth} x {@code maxHeight}, ko'pi bilan {@code maxLines} qator) sig'adigan eng katta o'lchamni tanlaydi.
     * Minimal o'lchamda ham sig'masa, ortiqcha qatorlar kesilib, oxiriga "…" qo'yiladi.
     */
    public static Result fit(Graphics2D g, Font base, String text, int maxWidth, int maxHeight,
                             int maxSize, int minSize, int maxLines, float lineSpacing) {
        for (int size = maxSize; size >= minSize; size -= 2) {
            Font font = base.deriveFont((float) size);
            FontMetrics fm = g.getFontMetrics(font);
            List<String> lines = wrap(text, fm, maxWidth);
            int lineHeight = Math.round(fm.getHeight() * lineSpacing);
            // So'zni o'rtasidan bo'lishdan oldin shriftni kichraytirib ko'ramiz
            if (lines.size() <= maxLines && lines.size() * lineHeight <= maxHeight
                    && longestWord(text, fm) <= maxWidth) {
                return new Result(font, lines, lineHeight);
            }
        }
        Font font = base.deriveFont((float) minSize);
        FontMetrics fm = g.getFontMetrics(font);
        int lineHeight = Math.round(fm.getHeight() * lineSpacing);
        int allowed = Math.max(1, Math.min(maxLines, maxHeight / Math.max(1, lineHeight)));
        List<String> lines = wrap(text, fm, maxWidth);
        if (lines.size() > allowed) {
            lines = new ArrayList<>(lines.subList(0, allowed));
            lines.set(allowed - 1, withEllipsis(lines.get(allowed - 1), fm, maxWidth));
        }
        return new Result(font, lines, lineHeight);
    }

    /** Eng uzun satr {@code maxWidth}ga sig'adigan eng katta o'lcham (monospace kod uchun). */
    public static Font fitWidth(Graphics2D g, Font base, List<String> lines, int maxWidth, int maxSize, int minSize) {
        for (int size = maxSize; size > minSize; size--) {
            Font font = base.deriveFont((float) size);
            FontMetrics fm = g.getFontMetrics(font);
            if (lines.stream().allMatch(l -> fm.stringWidth(l) <= maxWidth)) {
                return font;
            }
        }
        return base.deriveFont((float) minSize);
    }

    private static int longestWord(String text, FontMetrics fm) {
        int max = 0;
        for (String w : text.split("\\s+")) {
            max = Math.max(max, fm.stringWidth(w));
        }
        return max;
    }

    private static String withEllipsis(String line, FontMetrics fm, int maxWidth) {
        String s = line;
        while (!s.isEmpty() && fm.stringWidth(s + ELLIPSIS) > maxWidth) {
            s = s.substring(0, s.offsetByCodePoints(s.length(), -1));
        }
        return s.stripTrailing() + ELLIPSIS;
    }

    private static int fitPrefix(String s, FontMetrics fm, int maxWidth) {
        int cut = s.offsetByCodePoints(0, 1);
        while (cut < s.length()) {
            int next = s.offsetByCodePoints(cut, 1);
            if (fm.stringWidth(s.substring(0, next)) > maxWidth) {
                break;
            }
            cut = next;
        }
        return cut;
    }
}
