package in.tdb.meals.meal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MealTypeRepository extends JpaRepository<MealType, Long> {

    List<MealType> findByCentreIdOrderByIdAsc(String centreId);

    List<MealType> findByCentreIdAndActiveTrueOrderByIdAsc(String centreId);

    Optional<MealType> findByIdAndCentreId(Long id, String centreId);

    List<MealType> findByCentreIdAndIdIn(String centreId, Collection<Long> ids);

    boolean existsByCentreIdAndNameIgnoreCase(String centreId, String name);

    boolean existsByCentreIdAndNameIgnoreCaseAndIdNot(String centreId, String name, Long id);
}
