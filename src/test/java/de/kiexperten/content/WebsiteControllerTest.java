package de.kiexperten.content;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import de.kiexperten.config.SecurityConfig;
import de.kiexperten.logging.ZugriffsLogRepository;

@WebMvcTest(value = WebsiteController.class, properties = {
		"app.admin.username=admin", "app.admin.password=test-password"
})
@Import(SecurityConfig.class)
class WebsiteControllerTest {
	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private LeistungRepository leistungen;
	@MockitoBean
	private ReferenzRepository referenzen;
	@MockitoBean
	private ExperteRepository experten;
	@MockitoBean
	private ExpertenRollenService rollen;
	@MockitoBean
	private ZugriffsLogRepository logs;

	@BeforeEach
	void setup() {
		Leistung leistung = new Leistung("KI & Beratung", "Beschreibung <sicher>", 1);
		Referenz referenz = new Referenz();
		referenz.setId(42L);
		referenz.setTitel("Pilot & Projekt");
		referenz.setKurzbeschreibung("Ein Projekt");
		referenz.setMarkdown("## Ziel\n\n**Ergebnis**\n\n<script>alert(1)</script>\n\n[x](javascript:alert(1))");
		when(this.leistungen.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of(leistung));
		when(this.referenzen.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of(referenz));
		when(this.referenzen.findById(42L)).thenReturn(Optional.of(referenz));
	}

	@Test
	void startseiteEnthaeltDatenUndCrawlbarenLinkOhneJavascript() throws Exception {
		for (String path : List.of("/", "/index.html", "/ai", "/ai/", "/ai/index.html")) {
			this.mvc.perform(get(path))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("KI &amp; Beratung")))
					.andExpect(content().string(containsString("Beschreibung &lt;sicher&gt;")))
					.andExpect(content().string(containsString("Pilot &amp; Projekt")))
					.andExpect(content().string(containsString("href=\"/ai/referenzen/42\"")))
					.andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
		}
	}

	@Test
	void detailseiteIstOeffentlichSicherUndZeigtAktuellenInhalt() throws Exception {
		for (String path : List.of("/referenzen/42", "/ai/referenzen/42")) {
			this.mvc.perform(get(path))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("<title>Pilot &amp; Projekt | KI-Experten</title>")))
					.andExpect(content().string(containsString("<h2>Ziel</h2>")))
					.andExpect(content().string(containsString("<strong>Ergebnis</strong>")))
					.andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
					.andExpect(content().string(not(containsString("href=\"javascript:"))));
		}
		this.mvc.perform(get("/referenzen/999")).andExpect(status().isNotFound());
	}

	@Test
	void leereReferenzenWerdenNichtAngezeigt() throws Exception {
		when(this.referenzen.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of());
		when(this.leistungen.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of());
		this.mvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString("id=\"referenzen\""))))
				.andExpect(content().string(containsString("Aktuell sind keine Leistungen hinterlegt.")));
	}
}
