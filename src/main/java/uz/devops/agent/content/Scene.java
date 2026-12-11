package uz.devops.agent.content;

import java.util.List;

/**
 * Video sahnasi. {@code items}: TITLE uchun subtitle, BULLETS uchun punktlar, FLOW uchun qadamlar.
 * {@code code} faqat CODE sahnasida.
 */
public record Scene(
        SceneType type,
        String title,
        List<String> items,
        String code,
        String narration) {

    public Scene {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
