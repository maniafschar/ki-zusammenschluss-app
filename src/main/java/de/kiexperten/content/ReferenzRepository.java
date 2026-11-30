package de.kiexperten.content;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReferenzRepository extends JpaRepository<Referenz, Long> {
	List<Referenz> findAllByOrderByPositionAscIdAsc();
}
