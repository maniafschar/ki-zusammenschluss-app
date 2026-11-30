package de.kiexperten.content;

import java.security.Principal;
import java.util.List;

import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.kiexperten.audit.CreateGuard;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@RestController
public class ReferenzController {
	private static final Parser PARSER = Parser.builder().build();
	private static final HtmlRenderer RENDERER = HtmlRenderer.builder().escapeHtml(true).sanitizeUrls(true).build();
	private static final Safelist SAFE_HTML = Safelist.relaxed();
	private final ReferenzRepository referenzen;
	private final CreateGuard guard;

	public ReferenzController(ReferenzRepository referenzen, CreateGuard guard) {
		this.referenzen = referenzen;
		this.guard = guard;
	}

	public record ReferenzRequest(@NotBlank @Size(max = 120) String titel,
			@NotBlank @Size(max = 1000) String kurzbeschreibung,
			@NotBlank @Size(max = 30000) String markdown, @PositiveOrZero int position) {
	}

	public record PublicReferenz(Long id, String titel, String kurzbeschreibung, String html) {
	}

	@GetMapping("/api/referenzen")
	List<PublicReferenz> publicList() {
		return this.referenzen.findAllByOrderByPositionAscIdAsc().stream()
				.map(r -> new PublicReferenz(r.getId(), r.getTitel(), r.getKurzbeschreibung(),
						Jsoup.clean(RENDERER.render(PARSER.parse(r.getMarkdown())), SAFE_HTML)))
				.toList();
	}

	@GetMapping("/api/admin/referenzen")
	List<Referenz> adminList() {
		return this.referenzen.findAllByOrderByPositionAscIdAsc();
	}

	@PostMapping("/api/admin/referenzen")
	ResponseEntity<Referenz> create(@Valid @RequestBody ReferenzRequest request, Principal principal) {
		this.guard.require(principal);
		Referenz referenz = new Referenz();
		updateFields(referenz, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(this.referenzen.save(referenz));
	}

	@PutMapping("/api/admin/referenzen/{id}")
	Referenz update(@PathVariable Long id, @Valid @RequestBody ReferenzRequest request) {
		Referenz referenz = this.referenzen.findById(id).orElseThrow(ReferenzController::notFound);
		updateFields(referenz, request);
		return this.referenzen.save(referenz);
	}

	@DeleteMapping("/api/admin/referenzen/{id}")
	ResponseEntity<Void> delete(@PathVariable Long id) {
		Referenz referenz = this.referenzen.findById(id).orElseThrow(ReferenzController::notFound);
		referenz.trash();
		this.referenzen.save(referenz);
		return ResponseEntity.noContent().build();
	}

	private static void updateFields(Referenz referenz, ReferenzRequest request) {
		referenz.setTitel(request.titel());
		referenz.setKurzbeschreibung(request.kurzbeschreibung());
		referenz.setMarkdown(request.markdown());
		referenz.setPosition(request.position());
	}

	private static ResponseStatusException notFound() {
		return new ResponseStatusException(HttpStatus.NOT_FOUND);
	}
}
