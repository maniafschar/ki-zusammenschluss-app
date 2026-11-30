package de.kiexperten.content;

import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class OeffentlicheExpertenService {
	private final ExperteRepository experten;
	private final ExpertenRollenService rollen;

	public OeffentlicheExpertenService(ExperteRepository experten, ExpertenRollenService rollen) {
		this.experten = experten;
		this.rollen = rollen;
	}

	public List<ExpertenProfil> liste() {
		return this.experten.findAllByOrderByPositionAscIdAsc().stream()
				.filter(e -> this.rollen.aktuelle(e.getId()) != ExpertenRolle.AUSGESCHIEDEN)
				.map(ExpertenProfil::from).toList();
	}
}
