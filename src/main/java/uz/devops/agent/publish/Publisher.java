package uz.devops.agent.publish;

import uz.devops.agent.draft.Draft;

public interface Publisher {

    /** Platforma nomi, masalan "Telegram"; retry tugmasida kichik harf bilan ishlatiladi. */
    String name();

    /** Draftni chiqaradi. Kutilgan xatolarni exception emas, {@link PublishResult#fail} bilan qaytaradi. */
    PublishResult publish(Draft draft);
}
