package de.kiexperten.requirementsmcp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class RequirementFlowService {
	static final int MINIMUM_STEPS = 6;
	private static final List<String> STEP_IDS = List.of("maturity", "timeline", "areas", "infrastructure", "barrier",
			"use_case");
	private static final String NOT_PLANNED = "not_planned";
	private static final String NO_AREA = "no_area";
	private static final List<Option> MATURITY = List.of(
			new Option("none", "Keine: Wir nutzen bisher keine KI-Tools."),
			new Option("experimental",
					"Experimentell: Einzelne Mitarbeiter nutzen öffentliche Tools (z.B. ChatGPT) auf eigene Faust."),
			new Option("selective",
					"Punktuell: Wir setzen KI bereits gezielt in ausgewählten Prozessen ein (z.B. Marketing-Texte, Kundenservice)."),
			new Option("strategic", "Strategisch: KI ist fester Bestandteil unserer IT-/Unternehmensstrategie."));
	private static final List<Option> TIMELINE = List.of(
			new Option("soon",
					"Kurzfristig: Wir suchen aktuell aktiv nach passenden Lösungen (innerhalb der nächsten 3 Monate)."),
			new Option("medium",
					"Mittelfristig: Wir planen eine Einführung in mehr als 3 bis einschließlich 12 Monaten."),
			new Option("long", "Langfristig: Das Thema ist interessant, aber erst in über 12 Monaten realistisch."),
			new Option(NOT_PLANNED, "Derzeit nicht geplant: Wir planen in absehbarer Zeit keine Einführung."));
	private static final List<Option> AREAS = List.of(
			new Option("admin",
					"Verwaltung & Backoffice: Automatisierung von Dokumentenverarbeitung, Rechnungen oder HR-Prozessen."),
			new Option("sales",
					"Vertrieb & Kundenservice: Intelligente Chatbots, CRM-Analysen oder automatisierte Mail-Beantwortung."),
			new Option("marketing", "Marketing & Content: Erstellung von Texten, Bildmaterial oder Marktanalysen."),
			new Option("operations",
					"Produktion, Logistik & IT: Prozessoptimierung, vorausschauende Wartung (Predictive Maintenance) oder Code-Generierung."));
	private static final Option NO_AREA_OPTION = new Option(NO_AREA,
			"Derzeit in keinem Bereich: Wir sehen aktuell keinen Einsatzbereich für KI.");
	private static final List<Option> CRITERIA = List.of(
			new Option("privacy",
					"Datenschutz & Compliance: Absolute Datensouveränität (Daten dürfen das Unternehmen nicht verlassen)."),
			new Option("tailoring",
					"Maßschneiderung: Die KI muss perfekt auf unsere internen Daten und Fachbegriffe trainiert sein."),
			new Option("simplicity", "Einfachheit: Schnelle Integration ohne tiefes technisches Vorwissen unseres Teams."),
			new Option("costs",
					"Kostenstruktur: Planbare Einmalkosten/Lizenzen statt unvorhersehbarer API-Nutzungsgebühren."));
	private static final List<Option> BARRIERS = List.of(
			new Option("know_how", "Fehlendes Know-how: Wir wissen nicht genau, wie und wo wir anfangen sollen."),
			new Option("security", "Sicherheitsbedenken: Unklarheiten bezüglich DSGVO und dem Schutz sensibler Firmendaten."),
			new Option("resources",
					"Ressourcenmangel: Uns fehlen die internen IT-Kapazitäten für die Implementierung und Wartung."),
			new Option("budget", "Budget: Die Befürchtung, dass maßgeschneiderte Lösungen für KMU zu teuer sind."));
	private static final Option NO_NEED_OPTION = new Option("no_need",
			"Kein passender Einsatzbereich: Wir sehen derzeit keinen Bedarf für KI.");
	private static final Option NO_USE_CASE_OPTION = new Option("no_use_case",
			"Ich habe derzeit keinen konkreten Anwendungsfall");

	private final Map<String, Progress> progressByConversation = new ConcurrentHashMap<>();

	/**
	 * Resolves the step as it is asked in this conversation: question and options
	 * depend on the option ids chosen in earlier steps.
	 */
	private RequirementStep stepAt(final int index, final Progress progress) {
		final boolean notPlanned = progress.optionIds.getOrDefault("timeline", Set.of()).contains(NOT_PLANNED);
		final boolean noArea = progress.optionIds.getOrDefault("areas", Set.of()).contains(NO_AREA);
		final boolean hypothetical = notPlanned || noArea;
		return switch (STEP_IDS.get(index)) {
			case "maturity" -> new RequirementStep("maturity", "Reifegrad & aktuelle Nutzung (Wo steht das Unternehmen?)",
					"Welche Rolle spielt Künstliche Intelligenz (KI) aktuell in Deinem Unternehmen?", texts(MATURITY),
					"Die aktuelle KI-Nutzung ist einer der vier Reifegradstufen zugeordnet.", "single", 1, "", List.of());
			case "timeline" -> new RequirementStep("timeline", "Zeitrahmen & Absicht (Wann wird es relevant?)",
					progress.optionIds.getOrDefault("maturity", Set.of()).contains("none")
							? "In welchem Zeitraum planst Du, erstmals KI-Lösungen fest in Deine Geschäftsprozesse zu integrieren?"
							: "In welchem Zeitraum planst Du, weitere KI-Lösungen fest in Deine Geschäftsprozesse zu integrieren?",
					texts(TIMELINE), "Der geplante Zeitraum ist einer der vier Zeitrahmen zugeordnet.", "single", 1, "",
					List.of());
			case "areas" -> notPlanned
					? new RequirementStep("areas", "Einsatzbereiche & Maße (Wo drückt der Schuh?)",
							"Falls KI künftig doch interessant wird: In welchen Unternehmensbereichen könntest Du Dir eine KI-Unterstützung vorstellen?",
							texts(with(AREAS, NO_AREA_OPTION)),
							"Mindestens ein passender Unternehmensbereich oder „Derzeit in keinem Bereich“ wurde ausgewählt.",
							"multiple", 4, "", List.of(NO_AREA_OPTION.text()))
					: new RequirementStep("areas", "Einsatzbereiche & Maße (Wo drückt der Schuh?)",
							"In welchen Unternehmensbereichen siehst Du das größte Potenzial für eine KI-Unterstützung?",
							texts(AREAS), "Mindestens ein passender Unternehmensbereich wurde ausgewählt.", "multiple",
							4, "", List.of());
			case "infrastructure" -> new RequirementStep("infrastructure",
					"Präferenz der Infrastruktur (Das In-House-Argument)",
					hypothetical
							? "Falls eine KI-Lösung künftig für Dein Unternehmen infrage käme: Welche Kriterien wären Dir dabei am wichtigsten?"
							: "Welche Kriterien sind Dir bei der Einführung von KI-Lösungen am wichtigsten?",
					texts(CRITERIA), "Mindestens ein wichtiges Einführungskriterium wurde ausgewählt.", "multiple", 2, "",
					List.of());
			case "barrier" -> new RequirementStep("barrier", "Größte Hürde (Hebel für Dein Vertriebsgespräch)",
					hypothetical
							? "Was ist aktuell der wichtigste Grund, warum KI für Dein Unternehmen nicht oder noch nicht infrage kommt?"
							: "Was hält Dich aktuell noch am meisten von einer KI-Einführung ab?",
					texts(hypothetical ? with(BARRIERS, NO_NEED_OPTION) : BARRIERS),
					"Die größte Hürde wurde einem der Bereiche zugeordnet.", "single", 1, "", List.of());
			default -> new RequirementStep("use_case", "Freitext für den konkreten Use-Case",
					"Falls Dir eine Aufgabe einfällt: Was würdest Du gern mit KI unterstützen oder beschleunigen? Beschreibe dazu kurz einen Prozess oder eine tägliche Aufgabe in Deinem Unternehmen:",
					List.of(NO_USE_CASE_OPTION.text()),
					"Ein konkreter Prozess oder eine tägliche Aufgabe ist beschrieben oder es wurde angegeben, dass es keinen gibt.",
					"text", 1,
					"Wenn Du eine konkrete Vorstellung hast oder eine bestimmte Herausforderung lösen möchtest, beschreibe diese bitte kurz hier...",
					List.of());
		};
	}

	private static List<Option> with(final List<Option> options, final Option extra) {
		final List<Option> result = new ArrayList<>(options);
		result.add(extra);
		return result;
	}

	private static List<String> texts(final List<Option> options) {
		return options.stream().map(Option::text).toList();
	}

	private static List<Option> optionsOf(final RequirementStep step) {
		final List<Option> all = new ArrayList<>();
		for (final List<Option> candidates : List.of(MATURITY, TIMELINE, AREAS, CRITERIA, BARRIERS,
				List.of(NO_AREA_OPTION, NO_NEED_OPTION, NO_USE_CASE_OPTION)))
			candidates.stream().filter(option -> step.options().contains(option.text())).forEach(all::add);
		return all;
	}

	/** Accepts the exact option text or its label before the colon. */
	private static String optionId(final List<Option> options, final String answer) {
		final String value = answer.strip();
		for (final Option option : options)
			if (option.text().equals(value) || option.text().startsWith(value + ":"))
				return option.id();
		return null;
	}

	public Map<String, Object> nextStep(final String conversationId) {
		final Progress progress = this.progressByConversation.computeIfAbsent(this.requireId(conversationId),
				ignored -> new Progress());
		synchronized (progress) {
			progress.lastUpdated = Instant.now();
			if (progress.nextStepIndex == STEP_IDS.size())
				return this.completion(progress);
			return Map.of("completed", false, "stepNumber", progress.nextStepIndex + 1, "totalSteps", STEP_IDS.size(),
					"step", this.stepAt(progress.nextStepIndex, progress));
		}
	}

	public Map<String, Object> rewind(final String conversationId, final int stepNumber) {
		if (stepNumber < 1 || stepNumber > STEP_IDS.size())
			throw new IllegalArgumentException("stepNumber muss zwischen 1 und " + STEP_IDS.size() + " liegen.");
		final Progress progress = this.progressByConversation.computeIfAbsent(this.requireId(conversationId),
				ignored -> new Progress());
		synchronized (progress) {
			progress.lastUpdated = Instant.now();
			final int index = stepNumber - 1;
			if (index < progress.nextStepIndex) {
				STEP_IDS.subList(index, STEP_IDS.size()).forEach(id -> {
					progress.answers.remove(id);
					progress.questions.remove(id);
					progress.optionIds.remove(id);
				});
				progress.nextStepIndex = index;
			}
		}
		return this.nextStep(conversationId);
	}

	public Map<String, Object> recordAnswer(final String conversationId, final String stepId,
			final List<String> answers,
			final boolean sufficient, final String clarificationQuestion) {
		final Progress progress = this.progressByConversation.computeIfAbsent(this.requireId(conversationId),
				ignored -> new Progress());
		synchronized (progress) {
			progress.lastUpdated = Instant.now();
			if (progress.nextStepIndex >= STEP_IDS.size())
				return Map.of("accepted", false, "completed", true, "reason",
						"Der Fragenkatalog ist bereits abgeschlossen.");
			final RequirementStep current = this.stepAt(progress.nextStepIndex, progress);
			if (!current.id().equals(stepId))
				return Map.of("accepted", false, "completed", false, "reason",
						"Nur der aktuelle Schritt darf bewertet werden.",
						"expectedStepId", current.id());
			final List<String> cleanAnswers = answers == null ? List.of()
					: answers.stream().filter(answer -> answer != null && !answer.isBlank()).toList();
			if (cleanAnswers.isEmpty())
				return Map.of("accepted", false, "completed", false, "reason",
						"Eine leere Antwort kann nicht übernommen werden.");
			if ("multiple".equals(current.selectionMode())) {
				if (cleanAnswers.size() > current.maxSelections())
					return Map.of("accepted", false, "completed", false, "reason",
							"Es dürfen höchstens " + current.maxSelections() + " Antworten ausgewählt werden.",
							"maxSelections", current.maxSelections());
				if (cleanAnswers.stream().anyMatch(answer -> !current.options().contains(answer)))
					return Map.of("accepted", false, "completed", false, "reason",
							"Mehrfachauswahl muss aus den vorgegebenen Antwortoptionen bestehen.");
				if (cleanAnswers.size() > 1 && cleanAnswers.stream().anyMatch(current.exclusiveOptions()::contains))
					return Map.of("accepted", false, "completed", false, "reason",
							"Diese Antwort kann nicht mit anderen Antworten kombiniert werden.");
			} else if (cleanAnswers.size() != 1) {
				return Map.of("accepted", false, "completed", false, "reason",
						"Für diesen Schritt wird genau eine Antwort erwartet.");
			}
			if (!sufficient)
				return Map.of("accepted", false, "completed", false, "step", current,
						"clarificationQuestion",
						clarificationQuestion == null ? "Bitte präzisiere Deine Antwort." : clarificationQuestion);
			final List<Option> options = optionsOf(current);
			progress.answers.put(current.id(), cleanAnswers);
			progress.questions.put(current.id(), current.question());
			progress.optionIds.put(current.id(), cleanAnswers.stream().map(answer -> optionId(options, answer))
					.filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet()));
			progress.nextStepIndex++;
			if (progress.nextStepIndex == STEP_IDS.size()) {
				final var completion = new LinkedHashMap<>(this.completion(progress));
				completion.put("accepted", true);
				return completion;
			}
			return Map.of("accepted", true, "completed", false, "answeredSteps", progress.answers.size(),
					"nextStep", this.stepAt(progress.nextStepIndex, progress));
		}
	}

	private Map<String, Object> completion(final Progress progress) {
		final List<Map<String, Object>> answerDetails = STEP_IDS.stream()
				.filter(progress.answers::containsKey)
				.map(id -> Map.<String, Object>of("question", progress.questions.get(id), "answers",
						progress.answers.get(id)))
				.toList();
		return Map.of("completed", true, "minimumSteps", MINIMUM_STEPS, "answeredSteps", progress.answers.size(),
				"answers", Map.copyOf(progress.answers), "answerDetails", answerDetails);
	}

	@Scheduled(fixedDelay = 3_600_000)
	void removeExpiredProgress() {
		final Instant expiry = Instant.now().minusSeconds(86_400);
		this.progressByConversation.entrySet().removeIf(entry -> entry.getValue().lastUpdated.isBefore(expiry));
	}

	private String requireId(final String conversationId) {
		if (conversationId == null || conversationId.isBlank() || conversationId.length() > 100)
			throw new IllegalArgumentException("conversationId muss gesetzt sein.");
		return conversationId;
	}

	public record RequirementStep(String id, String title, String question, List<String> options,
			String acceptanceCriteria, String selectionMode, int maxSelections, String inputPlaceholder,
			List<String> exclusiveOptions) {
	}

	private record Option(String id, String text) {
	}

	private static final class Progress {
		private int nextStepIndex;
		private Instant lastUpdated = Instant.now();
		private final Map<String, List<String>> answers = new LinkedHashMap<>();
		private final Map<String, String> questions = new LinkedHashMap<>();
		private final Map<String, Set<String>> optionIds = new LinkedHashMap<>();
	}
}