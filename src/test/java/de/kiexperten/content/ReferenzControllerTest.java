package de.kiexperten.content;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import de.kiexperten.audit.CreateGuard;

class ReferenzControllerTest {
	private ReferenzRepository repository;
	private CreateGuard guard;
	private MockMvc mvc;
	private final Principal admin = () -> "admin";

	@BeforeEach
	void setup() {
		this.repository = mock(ReferenzRepository.class);
		this.guard = mock(CreateGuard.class);
		this.mvc = MockMvcBuilders.standaloneSetup(new ReferenzController(this.repository, this.guard)).build();
	}

	@Test
	void markdownWirdSicherAlsHtmlAusgegeben() throws Exception {
		Referenz referenz = new Referenz();
		referenz.setId(1L);
		referenz.setTitel("Pilot");
		referenz.setKurzbeschreibung("Ein Projekt");
		referenz.setMarkdown("## Ziel\n\n**Wichtig**\n\n- Eins\n- Zwei\n\n"
				+ "<script>alert(1)</script>\n\n[Schädlich](javascript:alert(1))");
		when(this.repository.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of(referenz));

		this.mvc.perform(get("/api/referenzen"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].html", containsString("<h2>Ziel</h2>")))
				.andExpect(jsonPath("$[0].html", containsString("<strong>Wichtig</strong>")))
				.andExpect(jsonPath("$[0].html", containsString("<li>Eins</li>")))
				.andExpect(jsonPath("$[0].html", not(containsString("<script>"))))
				.andExpect(jsonPath("$[0].html", not(containsString("href=\"javascript:"))))
				.andExpect(jsonPath("$[0].markdown").doesNotExist());
	}

	@Test
	void anlegenBearbeitenUndLoeschen() throws Exception {
		Referenz referenz = new Referenz();
		referenz.setId(7L);
		when(this.repository.save(any(Referenz.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.repository.findById(7L)).thenReturn(Optional.of(referenz));
		String json = """
				{"titel":"Pilot","kurzbeschreibung":"Kurz","markdown":"## Details","position":2}
				""";

		this.mvc.perform(post("/api/admin/referenzen").principal(this.admin)
				.contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.markdown").value("## Details"));
		verify(this.guard).require(any());
		this.mvc.perform(put("/api/admin/referenzen/7").contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isOk()).andExpect(jsonPath("$.position").value(2));
		this.mvc.perform(delete("/api/admin/referenzen/7")).andExpect(status().isNoContent());
		org.junit.jupiter.api.Assertions.assertNotNull(referenz.getDeletedAt());
	}

	@Test
	void ungueltigeEingabenUndUnbekannteIdWerdenAbgewiesen() throws Exception {
		this.mvc.perform(post("/api/admin/referenzen").principal(this.admin).contentType(MediaType.APPLICATION_JSON)
				.content("{\"titel\":\" \",\"kurzbeschreibung\":\"Kurz\",\"markdown\":\"Text\",\"position\":-1}"))
				.andExpect(status().isBadRequest());
		this.mvc.perform(delete("/api/admin/referenzen/99")).andExpect(status().isNotFound());
		doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN)).when(this.guard).require(any());
		this.mvc.perform(post("/api/admin/referenzen").principal(this.admin).contentType(MediaType.APPLICATION_JSON)
				.content("{\"titel\":\"Titel\",\"kurzbeschreibung\":\"Kurz\",\"markdown\":\"Text\",\"position\":0}"))
				.andExpect(status().isForbidden());
	}
}
