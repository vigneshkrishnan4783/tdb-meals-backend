package in.tdb.meals.order;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MealOrderRepository
        extends JpaRepository<MealOrder, Long>, JpaSpecificationExecutor<MealOrder> {

    @Query("SELECT o FROM MealOrder o LEFT JOIN FETCH o.items WHERE o.id = :id")
    Optional<MealOrder> findDetailedById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM MealOrder o WHERE o.id = :id")
    Optional<MealOrder> findByIdForUpdate(@Param("id") Long id);

    long countByCentreIdAndStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            String centreId,
            OrderStatus status,
            Instant startInclusive,
            Instant endExclusive);
}
