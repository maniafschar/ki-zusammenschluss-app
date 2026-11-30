package de.kiexperten.content;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import jakarta.persistence.EntityManager;

@DataJpaTest
class ReferenzRepositoryTest {
	@Autowired
	private ReferenzRepository repository;

	@Autowired
	private EntityManager entityManager;

	@Test
	void persistiertSortiertUndVerbirgtGeloeschteReferenzen() {
		Referenz first = new Referenz();
		first.setTitel("Zuerst");
		first.setKurzbeschreibung("Kurz");
		first.setMarkdown("Ä".repeat(30000));
		first.setPosition(1);
		Referenz second = new Referenz();
		second.setTitel("Danach");
		second.setKurzbeschreibung("Kurz");
		second.setMarkdown("Details");
		second.setPosition(2);
		this.repository.saveAndFlush(second);
		this.repository.saveAndFlush(first);
		this.entityManager.clear();

		var references = this.repository.findAllByOrderByPositionAscIdAsc();
		assertEquals("Zuerst", references.get(0).getTitel());
		assertEquals(30000, references.get(0).getMarkdown().length());
		references.get(0).trash();
		this.repository.saveAndFlush(references.get(0));
		this.entityManager.clear();
		assertEquals("Danach", this.repository.findAllByOrderByPositionAscIdAsc().get(0).getTitel());
		assertEquals(1, this.repository.findAllByOrderByPositionAscIdAsc().size());
	}
}
