package uz.devops.agent.media;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Qorong'i tema ranglari va shriftlar. Shrift oila nomi yoki .ttf/.otf fayl yo'li bo'lishi mumkin. */
public final class SlideTheme {

    private static final Logger log = LoggerFactory.getLogger(SlideTheme.class);

    public static final Color BG_TOP = new Color(0x0B1220);
    public static final Color BG_BOTTOM = new Color(0x111C33);
    public static final Color CARD = new Color(0x1B2740);
    public static final Color CARD_BORDER = new Color(0x2A3A5C);
    public static final Color TEXT = new Color(0xF1F5F9);
    public static final Color MUTED = new Color(0x94A3B8);
    public static final Color ACCENT = new Color(0x38BDF8);
    public static final Color ACCENT_2 = new Color(0xA78BFA);
    public static final Color CODE_BG = new Color(0x0A0F1A);
    public static final Color CODE_TEXT = new Color(0xE2E8F0);
    public static final Color CODE_PROMPT = new Color(0x4ADE80);
    public static final Color CODE_COMMENT = new Color(0x64748B);
    public static final Color CODE_KEY = ACCENT;
    public static final Color TRACK = new Color(0x1E293B);

    private final String brand;
    private final Font sans;
    private final Font mono;

    public SlideTheme(String brand, String fontSans, String fontMono) {
        this.brand = brand == null ? "" : brand.strip();
        this.sans = resolve(fontSans, Font.SANS_SERIF);
        this.mono = resolve(fontMono, Font.MONOSPACED);
    }

    public String brand() {
        return brand;
    }

    public Font sans(int style) {
        return sans.deriveFont(style);
    }

    public Font mono(int style) {
        return mono.deriveFont(style);
    }

    static Font resolve(String name, String fallbackFamily) {
        if (name != null && !name.isBlank()) {
            String n = name.strip();
            String lower = n.toLowerCase(Locale.ROOT);
            if ((lower.endsWith(".ttf") || lower.endsWith(".otf")) && Files.isRegularFile(Path.of(n))) {
                try {
                    Font f = Font.createFont(Font.TRUETYPE_FONT, Path.of(n).toFile());
                    GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(f);
                    return f.deriveFont(Font.PLAIN, 12f);
                } catch (FontFormatException | IOException e) {
                    log.warn("Shrift fayli o'qilmadi: {} ({}), {} ishlatiladi", n, e.getMessage(), fallbackFamily);
                }
            } else if (installedFamilies().contains(lower)) {
                return new Font(n, Font.PLAIN, 12);
            } else {
                log.warn("Shrift topilmadi: {}, {} ishlatiladi", n, fallbackFamily);
            }
        }
        return new Font(fallbackFamily, Font.PLAIN, 12);
    }

    private static Set<String> installedFamilies() {
        return Arrays.stream(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames())
                .map(f -> f.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    /**
     * Shrift chiza olmaydigan belgilarni almashtiradi: ʻ (U+02BB) → ‘ (U+2018) yoki ', qolganlari tashlab yuboriladi
     * (masalan shriftda yo'q emoji) — aks holda kvadratcha chiqadi.
     */
    public static String displayable(Font font, String text) {
        if (text == null) {
            return "";
        }
        if (font.canDisplayUpTo(text) == -1) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text.length());
        text.codePoints().forEach(cp -> {
            if (font.canDisplay(cp) || Character.isWhitespace(cp)) {
                sb.appendCodePoint(cp);
            } else if (cp == 0x02BB || cp == 0x02BC) {
                sb.append(font.canDisplay('‘') ? '‘' : '\'');
            }
        });
        return sb.toString();
    }
}
