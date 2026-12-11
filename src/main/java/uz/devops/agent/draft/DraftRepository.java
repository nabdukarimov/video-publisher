package uz.devops.agent.draft;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DraftRepository extends JpaRepository<DraftEntity, String> {

    /** SELECT ... FOR UPDATE: holat o'zgarishi atomar bo'lsin (ikki marta bosilgan tugma). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DraftEntity d where d.id = :id")
    Optional<DraftEntity> findForUpdate(@Param("id") String id);

    List<DraftEntity> findByStatusInOrderByCreatedAt(Collection<DraftStatus> statuses);

    List<DraftEntity> findByStatusAndPublishAtLessThanEqualOrderByPublishAt(DraftStatus status, Instant now);
}
