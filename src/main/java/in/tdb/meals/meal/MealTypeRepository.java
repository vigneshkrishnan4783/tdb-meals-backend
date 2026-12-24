package in.tdb.meals.meal;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MealTypeRepository extends JpaRepository<MealType, Long> {

    List<MealType> findByCentreIdOrderByIdAsc(String centreId);

    List<MealType> findByCentreIdAndActiveTrueOrderByIdAsc(String centreId);

    Optional<MealType> findByIdAndCentreId(Long id, String centreId);

    List<MealType> findByCentreIdAndIdIn(String centreId, Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MealType m WHERE m.centreId = :centreId AND m.id IN :ids ORDER BY m.id ASC")
    List<MealType> findByCentreIdAndIdInForUpdate(
            @Param("centreId") String centreId,
            @Param("ids") Collection<Long> ids);

    boolean existsByCentreIdAndNameIgnoreCase(String centreId, String name);

    boolean existsByCentreIdAndNameIgnoreCaseAndIdNot(String centreId, String name, Long id);
}
