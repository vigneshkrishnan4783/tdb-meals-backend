package in.tdb.meals.order;

import in.tdb.meals.report.DailyCollectionRow;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderIdInOrderByIdAsc(Collection<Long> orderIds);

    @Query("""
           SELECT COALESCE(SUM(i.quantity), 0)
           FROM OrderItem i
           JOIN i.order o
           WHERE i.mealTypeId = :mealTypeId
             AND o.mealDate = :mealDate
             AND o.status = :status
           """)
    long sumQuantityByMealTypeAndDateAndStatus(
            @Param("mealTypeId") Long mealTypeId,
            @Param("mealDate") LocalDate mealDate,
            @Param("status") OrderStatus status);

    @Query("""
           SELECT new in.tdb.meals.report.DailyCollectionRow(
               i.mealTypeId,
               i.mealTypeName,
               SUM(i.quantity),
               SUM(i.lineTotal)
           )
           FROM OrderItem i
           JOIN i.order o
           WHERE o.centreId = :centreId
             AND o.status = :status
             AND o.createdAt >= :startInclusive
             AND o.createdAt < :endExclusive
           GROUP BY i.mealTypeId, i.mealTypeName
           ORDER BY i.mealTypeName ASC, i.mealTypeId ASC
           """)
    List<DailyCollectionRow> aggregateDailyCollection(
            @Param("centreId") String centreId,
            @Param("status") OrderStatus status,
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive);
}
