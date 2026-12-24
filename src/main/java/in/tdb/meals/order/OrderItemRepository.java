package in.tdb.meals.order;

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
}
