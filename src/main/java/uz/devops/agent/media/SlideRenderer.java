package uz.devops.agent.media;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import uz.devops.agent.content.Scene;

/**
 * Sahnani 1080x1920 PNG slaydga chizadi (Java2D, qorong'i tema).
 * Kontent Reels UI qoplamaydigan xavfsiz zonada (tepadan ~300, pastdan ~360 px) joylashadi.
 */
public class SlideRenderer {

    public static final int WIDTH = 1080;
    public static final int HEIGHT = 1920;

    private static final int MARGIN_X = 90;
    private static final int CONTENT_W = WIDTH - 2 * MARGIN_X;
    private static final int CONTENT_TOP = 300;
    private static final int CONTENT_BOTTOM = 1560;
    private static final int PROGRESS_Y = 1640;

    private static final Pattern YAML_KEY = Pattern.compile("^(\\s*(?:-\\s+)?)([A-Za-z0-9_.\\-/\"']+:)(\\s.*)?$");

    private final SlideTheme theme;

    public SlideRenderer(SlideTheme theme) {
        this.theme = theme;
    }

    /** Barcha sahnalarni {@code dir/slide_01.png ...} ko'rinishida yozadi. */
    public List<Path> renderAll(List<Scene> scenes, Path dir) {
        List<Path> out = new ArrayList<>();
        for (int i = 0; i < scenes.size(); i++) {
            out.add(render(scenes.get(i), i + 1, scenes.size(), dir.resolve(String.format("slide_%02d.png", i + 1))));
        }
        return out;
    }

    public Path render(Scene scene, int index, int total, Path out) {
        try {
            Files.createDirectories(out.toAbsolutePath().getParent());
            ImageIO.write(render(scene, index, total), "png", out.toFile());
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException("Slayd yozilmadi: " + out, e);
        }
    }

    /** @param index 1 dan boshlanadi */
    public BufferedImage render(Scene scene, int index, int total) {
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            setupHints(g);
            drawBackground(g);
            drawBrand(g);
            switch (scene.type()) {
                case TITLE -> drawTitleScene(g, scene);
                case BULLETS -> drawBulletsScene(g, scene);
                case CODE -> drawCodeScene(g, scene);
                case FLOW -> drawFlowScene(g, scene);
            }
            drawProgress(g, index, total);
        } finally {
            g.dispose();
        }
        return img;
    }

    // ---------- umumiy elementlar ----------

    private static void setupHints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static void drawBackground(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, SlideTheme.BG_TOP, 0, HEIGHT, SlideTheme.BG_BOTTOM));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        glow(g, WIDTH - 80, 260, 520, SlideTheme.ACCENT);
        glow(g, 60, HEIGHT - 420, 460, SlideTheme.ACCENT_2);
    }

    private static void glow(Graphics2D g, int cx, int cy, int r, Color c) {
        Color inner = new Color(c.getRed(), c.getGreen(), c.getBlue(), 46);
        Color outer = new Color(c.getRed(), c.getGreen(), c.getBlue(), 0);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r, new float[]{0f, 1f}, new Color[]{inner, outer}));
        g.fill(new Ellipse2D.Float(cx - r, cy - r, 2f * r, 2f * r));
    }

    private void drawBrand(Graphics2D g) {
        if (theme.brand().isEmpty()) {
            return;
        }
        Font font = theme.sans(Font.BOLD).deriveFont(40f);
        String brand = SlideTheme.displayable(font, theme.brand());
        FontMetrics fm = g.getFontMetrics(font);
        int baseline = 190;
        int dot = 22;
        g.setColor(SlideTheme.ACCENT);
        g.fill(new RoundRectangle2D.Float(MARGIN_X, baseline - fm.getAscent() / 2f - dot / 2f - 4, dot, dot, 8, 8));
        g.setFont(font);
        g.setColor(SlideTheme.TEXT);
        g.drawString(brand, MARGIN_X + dot + 20, baseline);
    }

    private void drawProgress(Graphics2D g, int index, int total) {
        int n = Math.max(1, total);
        int gap = 12;
        int h = 10;
        float segW = (CONTENT_W - gap * (n - 1)) / (float) n;
        for (int i = 0; i < n; i++) {
            g.setColor(i < index ? SlideTheme.ACCENT : SlideTheme.TRACK);
            g.fill(new RoundRectangle2D.Float(MARGIN_X + i * (segW + gap), PROGRESS_Y, segW, h, h, h));
        }
        Font font = theme.sans(Font.BOLD).deriveFont(32f);
        g.setFont(font);
        g.setColor(SlideTheme.MUTED);
        String label = index + " / " + total;
        FontMetrics fm = g.getFontMetrics();
        g.drawString(label, MARGIN_X + CONTENT_W - fm.stringWidth(label), PROGRESS_Y + h + 20 + fm.getAscent());
    }

    /** Sarlavhani yuqoriga chizadi va undan keyingi y ni qaytaradi. */
    private int drawHeading(Graphics2D g, String title) {
        Font base = theme.sans(Font.BOLD);
        TextFit.Result r = TextFit.fit(g, base, clean(base, title), CONTENT_W, 330, 84, 54, 3, 1.1f);
        drawLines(g, r, MARGIN_X, CONTENT_TOP, SlideTheme.TEXT, false);
        int y = CONTENT_TOP + r.height() + 28;
        g.setColor(SlideTheme.ACCENT);
        g.fill(new RoundRectangle2D.Float(MARGIN_X, y, 120, 10, 10, 10));
        return y + 10 + 60;
    }

    private static void drawLines(Graphics2D g, TextFit.Result r, int x, int top, Color color, boolean center) {
        g.setFont(r.font());
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        int lead = (r.lineHeight() - fm.getHeight()) / 2;
        for (int i = 0; i < r.lines().size(); i++) {
            String line = r.lines().get(i);
            int baseline = top + i * r.lineHeight() + lead + fm.getAscent();
            int lx = center ? x - fm.stringWidth(line) / 2 : x;
            g.drawString(line, lx, baseline);
        }
    }

    private static String clean(Font font, String text) {
        return SlideTheme.displayable(font, text == null ? "" : text.strip());
    }

    // ---------- TITLE ----------

    private void drawTitleScene(Graphics2D g, Scene s) {
        Font bold = theme.sans(Font.BOLD);
        Font regular = theme.sans(Font.PLAIN);
        TextFit.Result title = TextFit.fit(g, bold, clean(bold, s.title()), CONTENT_W, 720, 124, 64, 5, 1.08f);
        String subtitleText = String.join("\n", s.items());
        TextFit.Result sub = subtitleText.isBlank() ? null
                : TextFit.fit(g, regular, clean(regular, subtitleText), CONTENT_W, 320, 56, 36, 4, 1.25f);

        int barGap = 56;
        int total = title.height() + (sub == null ? 0 : barGap + 10 + barGap + sub.height());
        int top = CONTENT_TOP + (CONTENT_BOTTOM - CONTENT_TOP - total) / 2;
        int cx = WIDTH / 2;

        drawLines(g, title, cx, top, SlideTheme.TEXT, true);
        if (sub != null) {
            int barY = top + title.height() + barGap;
            g.setPaint(new GradientPaint(cx - 90, 0, SlideTheme.ACCENT, cx + 90, 0, SlideTheme.ACCENT_2));
            g.fill(new RoundRectangle2D.Float(cx - 90, barY, 180, 10, 10, 10));
            drawLines(g, sub, cx, barY + 10 + barGap, SlideTheme.MUTED, true);
        }
    }

    // ---------- BULLETS ----------

    private void drawBulletsScene(Graphics2D g, Scene s) {
        int y = drawHeading(g, s.title());
        List<String> items = s.items();
        if (items.isEmpty()) {
            return;
        }
        int n = items.size();
        int gap = 32;
        int pad = 40;
        int badge = 72;
        int textX = MARGIN_X + pad + badge + 32;
        int textW = MARGIN_X + CONTENT_W - pad - textX;
        int maxCardText = (CONTENT_BOTTOM - y - gap * (n - 1)) / n - 2 * pad;

        Font base = theme.sans(Font.BOLD);
        // Hamma kartochkada bir xil shrift o'lchami bo'lsin: eng kichigini tanlaymiz
        int size = 54;
        for (String item : items) {
            size = Math.min(size, TextFit.fit(g, base, clean(base, item), textW, maxCardText, 54, 34, 3, 1.18f)
                    .font().getSize());
        }
        List<TextFit.Result> fits = new ArrayList<>();
        int total = 0;
        for (String item : items) {
            TextFit.Result r = TextFit.fit(g, base, clean(base, item), textW, maxCardText, size, size, 3, 1.18f);
            fits.add(r);
            total += Math.max(r.height(), badge) + 2 * pad;
        }
        total += gap * (n - 1);
        int top = y + Math.max(0, (CONTENT_BOTTOM - y - total) / 3);

        Font badgeFont = theme.sans(Font.BOLD).deriveFont(38f);
        for (int i = 0; i < n; i++) {
            TextFit.Result r = fits.get(i);
            int inner = Math.max(r.height(), badge);
            int h = inner + 2 * pad;
            card(g, MARGIN_X, top, CONTENT_W, h, SlideTheme.CARD_BORDER);

            int by = top + (h - badge) / 2;
            g.setPaint(new GradientPaint(0, by, SlideTheme.ACCENT, 0, by + badge, SlideTheme.ACCENT_2));
            g.fill(new Ellipse2D.Float(MARGIN_X + pad, by, badge, badge));
            g.setFont(badgeFont);
            g.setColor(SlideTheme.BG_TOP);
            FontMetrics bfm = g.getFontMetrics();
            String num = String.valueOf(i + 1);
            g.drawString(num, MARGIN_X + pad + (badge - bfm.stringWidth(num)) / 2,
                    by + (badge - bfm.getHeight()) / 2 + bfm.getAscent());

            drawLines(g, r, textX, top + (h - r.height()) / 2, SlideTheme.TEXT, false);
            top += h + gap;
        }
    }

    private static void card(Graphics2D g, int x, int y, int w, int h, Color border) {
        RoundRectangle2D shape = new RoundRectangle2D.Float(x, y, w, h, 36, 36);
        g.setColor(SlideTheme.CARD);
        g.fill(shape);
        g.setColor(border);
        g.setStroke(new BasicStroke(3f));
        g.draw(shape);
    }

    // ---------- CODE ----------

    private void drawCodeScene(Graphics2D g, Scene s) {
        int y = drawHeading(g, s.title());
        Font monoBase = theme.mono(Font.PLAIN);
        List<String> lines = new ArrayList<>();
        for (String line : (s.code() == null ? "" : s.code().stripTrailing()).split("\\R", -1)) {
            lines.add(SlideTheme.displayable(monoBase, line.replace("\t", "  ")));
        }
        int pad = 44;
        int bar = 76;
        Font font = TextFit.fitWidth(g, monoBase, lines, CONTENT_W - 2 * pad, 52, 22);
        FontMetrics fm = g.getFontMetrics(font);
        int lh = Math.round(fm.getHeight() * 1.32f);
        int maxLines = Math.max(1, (CONTENT_BOTTOM - y - bar - 2 * pad) / lh);
        if (lines.size() > maxLines) {
            lines = new ArrayList<>(lines.subList(0, maxLines));
        }
        int h = bar + 2 * pad + lines.size() * lh;
        int top = y + Math.max(0, (CONTENT_BOTTOM - y - h) / 3);

        RoundRectangle2D panel = new RoundRectangle2D.Float(MARGIN_X, top, CONTENT_W, h, 36, 36);
        g.setColor(SlideTheme.CODE_BG);
        g.fill(panel);
        g.setColor(SlideTheme.CARD_BORDER);
        g.setStroke(new BasicStroke(3f));
        g.draw(panel);
        g.drawLine(MARGIN_X, top + bar, MARGIN_X + CONTENT_W, top + bar);
        Color[] dots = {new Color(0xF87171), new Color(0xFBBF24), new Color(0x4ADE80)};
        for (int i = 0; i < dots.length; i++) {
            g.setColor(dots[i]);
            g.fill(new Ellipse2D.Float(MARGIN_X + 36 + i * 40, top + bar / 2f - 12, 24, 24));
        }

        g.setFont(font);
        int baseline = top + bar + pad + (lh - fm.getHeight()) / 2 + fm.getAscent();
        for (String line : lines) {
            drawCodeLine(g, fm, line, MARGIN_X + pad, baseline);
            baseline += lh;
        }
    }

    /** Oddiy rang berish: "$ ..." yashil, "# ..." kulrang, YAML "key:" aksent. */
    private static void drawCodeLine(Graphics2D g, FontMetrics fm, String line, int x, int baseline) {
        String trimmed = line.stripLeading();
        if (trimmed.startsWith("#")) {
            segment(g, fm, line, SlideTheme.CODE_COMMENT, x, baseline);
            return;
        }
        if (trimmed.startsWith("$")) {
            segment(g, fm, line, SlideTheme.CODE_PROMPT, x, baseline);
            return;
        }
        Matcher m = YAML_KEY.matcher(line);
        if (m.matches()) {
            x = segment(g, fm, m.group(1), SlideTheme.CODE_TEXT, x, baseline);
            x = segment(g, fm, m.group(2), SlideTheme.CODE_KEY, x, baseline);
            String rest = m.group(3) == null ? "" : m.group(3);
            int comment = rest.indexOf(" #");
            if (comment >= 0) {
                x = segment(g, fm, rest.substring(0, comment), SlideTheme.CODE_TEXT, x, baseline);
                segment(g, fm, rest.substring(comment), SlideTheme.CODE_COMMENT, x, baseline);
            } else {
                segment(g, fm, rest, SlideTheme.CODE_TEXT, x, baseline);
            }
            return;
        }
        segment(g, fm, line, SlideTheme.CODE_TEXT, x, baseline);
    }

    private static int segment(Graphics2D g, FontMetrics fm, String text, Color color, int x, int baseline) {
        g.setColor(color);
        g.drawString(text, x, baseline);
        return x + fm.stringWidth(text);
    }

    // ---------- FLOW ----------

    private void drawFlowScene(Graphics2D g, Scene s) {
        int y = drawHeading(g, s.title());
        List<String> steps = s.items();
        if (steps.isEmpty()) {
            return;
        }
        int n = steps.size();
        int arrow = n > 4 ? 56 : 76;
        int boxH = Math.min(160, (CONTENT_BOTTOM - y - arrow * (n - 1)) / n);
        int boxW = 760;
        int boxX = (WIDTH - boxW) / 2;
        int textW = boxW - 80;
        int textH = boxH - 24;

        Font base = theme.sans(Font.BOLD);
        int size = 52;
        for (String step : steps) {
            size = Math.min(size, TextFit.fit(g, base, clean(base, step), textW, textH, 52, 30, 2, 1.1f)
                    .font().getSize());
        }
        int total = n * boxH + (n - 1) * arrow;
        int top = y + Math.max(0, (CONTENT_BOTTOM - y - total) / 3);

        for (int i = 0; i < n; i++) {
            Color border = i == 0 || i == n - 1 ? SlideTheme.ACCENT : SlideTheme.CARD_BORDER;
            card(g, boxX, top, boxW, boxH, border);
            TextFit.Result r = TextFit.fit(g, base, clean(base, steps.get(i)), textW, textH, size, size, 2, 1.1f);
            drawLines(g, r, WIDTH / 2, top + (boxH - r.height()) / 2, SlideTheme.TEXT, true);
            top += boxH;
            if (i < n - 1) {
                drawArrow(g, WIDTH / 2, top + 10, top + arrow - 10);
                top += arrow;
            }
        }
    }

    private static void drawArrow(Graphics2D g, int x, int y1, int y2) {
        int head = 18;
        g.setColor(SlideTheme.ACCENT);
        g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(x, y1, x, y2 - head);
        Path2D tip = new Path2D.Float();
        tip.moveTo(x - head, y2 - head);
        tip.lineTo(x + head, y2 - head);
        tip.lineTo(x, y2);
        tip.closePath();
        g.fill(tip);
    }
}
