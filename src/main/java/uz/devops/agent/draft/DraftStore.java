package uz.devops.agent.draft;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

public interface DraftStore {

    Draft save(Draft draft);

    Optional<Draft> find(String id);

    /** Draftni atomar o'zgartiradi; topilmasa bo'sh. */
    Optional<Draft> update(String id, UnaryOperator<Draft> change);

    /**
     * Draft holati {@code from} ichida bo'lsagina atomar o'zgartiradi (masalan ikki marta bosilgan tugmadan himoya).
     * Topilmasa yoki holat mos kelmasa bo'sh qaytaradi.
     */
    Optional<Draft> transition(String id, Set<DraftStatus> from, UnaryOperator<Draft> change);

    /** Berilgan holatlardagi draftlar, yaratilish vaqti bo'yicha. */
    List<Draft> findByStatus(Set<DraftStatus> statuses);

    /** Vaqti kelgan rejadagi draftlar: SCHEDULED va publish_at ≤ now, publish_at bo'yicha. */
    List<Draft> findDue(Instant now);
}
