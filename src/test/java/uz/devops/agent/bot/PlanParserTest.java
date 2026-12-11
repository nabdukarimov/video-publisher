package uz.devops.agent.bot;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import uz.devops.agent.pipeline.PlanItem;

class PlanParserTest {

    private static final ZoneId TASHKENT = ZoneId.of("Asia/Tashkent");
    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    @Test
    void parsesLinesInZone() {
        PlanParser.Result r = PlanParser.parse("""

                2026-12-15 09:00 Docker nima?
                2026-12-16T18:30   Docker volume
                """, TASHKENT, NOW);

        assertThat(r.ok()).isTrue();
        assertThat(r.items()).containsExactly(
                new PlanItem(Instant.parse("2026-12-15T04:00:00Z"), "Docker nima?"),
                new PlanItem(Instant.parse("2026-12-16T13:30:00Z"), "Docker volume"));
    }

    @Test
    void allOrNothingWithLineNumbers() {
        PlanParser.Result r = PlanParser.parse("""
                2026-12-15 09:00 OK
                15.12.2026 09:00 Docker
                2026-02-30 09:00 Fevral
                2026-12-10 09:00 O'tgan
                """, TASHKENT, NOW);

        assertThat(r.ok()).isFalse();
        assertThat(r.items()).isEmpty();
        assertThat(r.errors()).containsExactly(
                "2-qator: \"yyyy-MM-dd HH:mm Mavzu\" ko'rinishida emas",
                "3-qator: sana yoki vaqt noto'g'ri (2026-02-30 09:00)",
                "4-qator: vaqt o'tib ketgan");
    }

    @Test
    void limitsAndEmpty() {
        assertThat(PlanParser.parse("  \n ", TASHKENT, NOW).ok()).isFalse();
        String many = "2026-12-15 09:00 t\n".repeat(51);
        assertThat(PlanParser.parse(many, TASHKENT, NOW).errors()).first().asString().contains("50");
        assertThat(PlanParser.parse("2026-12-15 09:00 " + "x".repeat(201), TASHKENT, NOW).errors())
                .first().asString().contains("200");
    }
}
