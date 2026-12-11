package uz.devops.agent.media;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextFitTest {

    private final Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB).createGraphics();
    private final Font font = new Font("DejaVu Sans", Font.PLAIN, 40);

    @Test
    void wrapsByWordsWithinWidth() {
        FontMetrics fm = g.getFontMetrics(font);
        List<String> lines = TextFit.wrap("bir ikki uch toʻrt besh olti yetti sakkiz", fm, 300);
        assertThat(lines).hasSizeGreaterThan(1);
        assertThat(lines).allMatch(l -> fm.stringWidth(l) <= 300);
        assertThat(String.join(" ", lines)).isEqualTo("bir ikki uch toʻrt besh olti yetti sakkiz");
    }

    @Test
    void honoursExplicitNewlinesAndBreaksLongWords() {
        FontMetrics fm = g.getFontMetrics(font);
        assertThat(TextFit.wrap("a\nb", fm, 500)).containsExactly("a", "b");
        List<String> parts = TextFit.wrap("x".repeat(100), fm, 200);
        assertThat(parts).hasSizeGreaterThan(1).allMatch(l -> fm.stringWidth(l) <= 200);
        assertThat(String.join("", parts)).isEqualTo("x".repeat(100));
    }

    @Test
    void fitShrinksUntilItFits() {
        TextFit.Result big = TextFit.fit(g, font, "Qisqa", 900, 400, 100, 40, 3, 1.1f);
        assertThat(big.font().getSize()).isEqualTo(100);

        TextFit.Result shrunk = TextFit.fit(g, font, "uzun matn ".repeat(8), 900, 400, 100, 30, 3, 1.1f);
        assertThat(shrunk.font().getSize()).isLessThan(100).isGreaterThanOrEqualTo(30);
        assertThat(shrunk.lines()).hasSizeLessThanOrEqualTo(3);
    }

    @Test
    void minimumSizeTruncatesWithEllipsis() {
        TextFit.Result r = TextFit.fit(g, font, "soʻz ".repeat(200), 400, 200, 60, 40, 2, 1.1f);
        assertThat(r.font().getSize()).isEqualTo(40);
        assertThat(r.lines()).hasSize(2);
        assertThat(r.lines().get(1)).endsWith("…");
    }

    @Test
    void shrinksBeforeBreakingAWord() {
        FontMetrics fm100 = g.getFontMetrics(font.deriveFont(100f));
        String word = "docker-compose.yml";
        int width = fm100.stringWidth(word) - 10; // 100 da sig'maydi, kichikroqda sig'adi
        TextFit.Result r = TextFit.fit(g, font, word, width, 1000, 100, 40, 3, 1.1f);
        assertThat(r.lines()).containsExactly(word);
        assertThat(r.font().getSize()).isLessThan(100);
    }
}
