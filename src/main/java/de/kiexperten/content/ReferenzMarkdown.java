package de.kiexperten.content;

import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

final class ReferenzMarkdown {
	private static final Parser PARSER = Parser.builder().build();
	private static final HtmlRenderer RENDERER = HtmlRenderer.builder().escapeHtml(true).sanitizeUrls(true).build();
	private static final Safelist SAFE_HTML = Safelist.relaxed();

	private ReferenzMarkdown() {
	}

	static String render(String markdown) {
		return Jsoup.clean(RENDERER.render(PARSER.parse(markdown)), SAFE_HTML);
	}
}
