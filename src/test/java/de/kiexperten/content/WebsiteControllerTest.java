package de.kiexperten.content;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

import de.kiexperten.config.SecurityConfig;
import de.kiexperten.logging.ZugriffsLogRepository;

@WebMvcTest(value = WebsiteController.class, properties = {
		"app.admin.username=admin", "app.admin.password=test-password"
})
@Import({ SecurityConfig.class, OeffentlicheExpertenService.class })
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
	void expertenErscheinenServerseitigUndStrukturierteDatenSindAktuell() throws Exception {
		Experte active = new Experte("Alex </script> & Team", "KI-Beratung", "Arbeitet mit \"KI\".", 1,
				new byte[] { 1, 2, 3 }, "image/png");
		active.setId(11L);
		Experte former = new Experte("Ausgeschiedenes Profil", "Beratung", "Nicht öffentlich", 2,
				new byte[] { 4 }, "image/png");
		former.setId(12L);
		Experte second = new Experte("Zweites Profil", "Entwicklung", "Beschreibung", 3,
				new byte[] { 5 }, "image/png");
		second.setId(13L);
		when(this.experten.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of(active, former, second));
		when(this.rollen.aktuelle(11L)).thenReturn(ExpertenRolle.BERATER);
		when(this.rollen.aktuelle(12L)).thenReturn(ExpertenRolle.AUSGESCHIEDEN);
		when(this.rollen.aktuelle(13L)).thenReturn(ExpertenRolle.ADMIN);

		String html = this.mvc.perform(get("/ai"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("<h3>Alex &lt;/script&gt; &amp; Team</h3>")))
				.andExpect(content().string(containsString("src=\"data:image/png;base64,AQID\"")))
				.andExpect(content().string(containsString("alt=\"Profilbild von Alex &lt;/script&gt; &amp; Team\"")))
				.andExpect(content().string(not(containsString("Ausgeschiedenes Profil"))))
				.andExpect(content().string(not(containsString("Benjamin Schöck"))))
				.andReturn().getResponse().getContentAsString();
		assertTrue(html.indexOf("class=\"card expert-card\"") < html.lastIndexOf("class=\"card expert-card\""));
		assertTrue(html.indexOf("<h3>Alex &lt;/script&gt; &amp; Team</h3>")
				< html.indexOf("<h3>Zweites Profil</h3>"));
		var scripts = Jsoup.parse(html).select("script[type=application/ld+json]");
		assertEquals(3, scripts.size());
		var json = new ObjectMapper();
		json.readTree(scripts.get(0).data());
		var person = json.readTree(scripts.get(1).data());
		assertEquals("Alex </script> & Team", person.get("name").asText());
		assertEquals("KI-Beratung", person.get("jobTitle").asText());
		assertEquals("Arbeitet mit \"KI\".", person.get("description").asText());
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

	@Test
	void rechtlichesIstOhneJavascriptUndOhneAnmeldungErreichbar() throws Exception {
		this.mvc.perform(get("/ai"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("href=\"/ai/impressum\"")))
				.andExpect(content().string(containsString("href=\"/ai/datenschutz\"")))
				.andExpect(content().string(containsString("id=\"impressum-dialog\"")))
				.andExpect(content().string(containsString("id=\"datenschutz-dialog\"")));
		for (String path : List.of("/impressum", "/ai/impressum")) {
			this.mvc.perform(get(path)).andExpect(status().isOk())
					.andExpect(content().string(containsString("JNet Quality Consulting GmbH")))
					.andExpect(content().string(containsString("HRB 135182")));
		}
		for (String path : List.of("/datenschutz", "/ai/datenschutz")) {
			this.mvc.perform(get(path)).andExpect(status().isOk())
					.andExpect(content().string(containsString("vorläufige Grundlage")))
					.andExpect(content().string(containsString("rechtlich geprüft")));
		}
	}
}
