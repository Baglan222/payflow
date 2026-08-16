package kz.portfolio.payflow.transfer;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    @EntityGraph(attributePaths = {"sourceAccount", "destinationAccount"})
    Optional<Transfer> findBySourceAccountIdAndSourceAccountOwnerIdAndIdempotencyKey(
            UUID sourceAccountId, UUID ownerId, String idempotencyKey);

    @EntityGraph(attributePaths = {"sourceAccount", "destinationAccount"})
    Page<Transfer> findBySourceAccountOwnerIdOrDestinationAccountOwnerId(
            UUID sourceOwnerId, UUID destinationOwnerId, Pageable pageable);

    @EntityGraph(attributePaths = {"sourceAccount", "destinationAccount"})
    List<Transfer> findAllByStatusOrderByCreatedAtAsc(TransferStatus status);

    @Query("""
            select count(t) from Transfer t
            where t.sourceAccount.owner.id = :ownerId and t.createdAt >= :after
            """)
    long countRecentByOwner(@Param("ownerId") UUID ownerId, @Param("after") Instant after);

    @Query("""
            select t from Transfer t
            join fetch t.sourceAccount s
            join fetch s.owner
            join fetch t.destinationAccount d
            join fetch d.owner
            where t.id = :id
            """)
    Optional<Transfer> findDetailedById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t from Transfer t
            join fetch t.sourceAccount s
            join fetch s.owner
            join fetch t.destinationAccount d
            join fetch d.owner
            where t.id = :id
            """)
    Optional<Transfer> findDetailedForUpdateById(@Param("id") UUID id);
}
