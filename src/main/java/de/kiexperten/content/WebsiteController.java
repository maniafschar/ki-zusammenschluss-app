package de.kiexperten.content;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class WebsiteController {
	private final LeistungRepository leistungen;
	private final ReferenzRepository referenzen;

	public WebsiteController(LeistungRepository leistungen, ReferenzRepository referenzen) {
		this.leistungen = leistungen;
		this.referenzen = referenzen;
	}

	@GetMapping({ "/", "/index.html", "/ai", "/ai/", "/ai/index.html" })
	String index(Model model) {
		model.addAttribute("leistungen", this.leistungen.findAllByOrderByPositionAscIdAsc());
		model.addAttribute("referenzen", this.referenzen.findAllByOrderByPositionAscIdAsc().stream()
				.map(WebsiteController::toView).toList());
		return "index";
	}

	@GetMapping({ "/referenzen/{id}", "/ai/referenzen/{id}" })
	String referenz(@PathVariable Long id, Model model) {
		Referenz referenz = this.referenzen.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("referenz", toView(referenz));
		return "referenz";
	}

	private static ReferenzView toView(Referenz referenz) {
		return new ReferenzView(referenz.getId(), referenz.getTitel(), referenz.getKurzbeschreibung(),
				ReferenzMarkdown.render(referenz.getMarkdown()));
	}

	public record ReferenzView(Long id, String titel, String kurzbeschreibung, String html) {
	}
}
