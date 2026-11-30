package de.kiexperten.content;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import de.kiexperten.audit.CreateGuard;
import de.kiexperten.config.SecurityConfig;
import de.kiexperten.logging.ZugriffsLogRepository;

@WebMvcTest(value = ReferenzController.class, properties = {
		"app.admin.username=admin", "app.admin.password=test-password"
})
@Import(SecurityConfig.class)
class ReferenzSecurityTest {
	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private ReferenzRepository referenzen;
	@MockitoBean
	private CreateGuard guard;
	@MockitoBean
	private ExperteRepository experten;
	@MockitoBean
	private ExpertenRollenService rollen;
	@MockitoBean
	private ZugriffsLogRepository logs;

	@Test
	void publicIstLesbarUndAdminSchreibzugriffIstGeschuetzt() throws Exception {
		when(this.referenzen.findAllByOrderByPositionAscIdAsc()).thenReturn(List.of());
		when(this.referenzen.save(any(Referenz.class))).thenAnswer(i -> i.getArgument(0));
		this.mvc.perform(get("/api/referenzen")).andExpect(status().isOk());
		this.mvc.perform(get("/api/admin/referenzen")).andExpect(status().isUnauthorized());
		String body = "{\"titel\":\"Pilot\",\"kurzbeschreibung\":\"Kurz\",\"markdown\":\"Details\",\"position\":0}";
		HttpHeaders auth = new HttpHeaders();
		auth.setBasicAuth("admin", "test-password");
		this.mvc.perform(post("/api/admin/referenzen").headers(auth)
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
		this.mvc.perform(post("/api/admin/referenzen").headers(auth).header("X-API-Client", "test")
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
	}
}
