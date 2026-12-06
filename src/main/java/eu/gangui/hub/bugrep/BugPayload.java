package eu.gangui.hub.bugrep;

import java.util.List;

/**
 * Pure report payload: title/details bounds, GitHub title/body and
 * issue JSON. No server, no network, fully unit tested.
 */
public final class BugPayload {

	/** Report title bounds: required, 5..80 chars. */
	public static final int TITLE_MIN = 5;
	public static final int TITLE_MAX = 80;
	/** Details bound: optional, 2000 chars max (multi-line chat capture). */
	public static final int DETAILS_MAX = 2000;

	/** Automatic context attached to every report. */
	public record Context(String reporter, String kit, String map,
		String mode, String version, String date) {
	}

	private BugPayload() {
	}

	/**
	 * I18n key of the title refusal, null when it passes. Blank, too
	 * short and too long all report {@code bug.title.range}.
	 */
	public static String checkTitle(String title) {
		String trimmed = title == null ? "" : title.trim();
		if (trimmed.length() < TITLE_MIN || trimmed.length() > TITLE_MAX) return "bug.title.range";
		return null;
	}

	/** I18n key of the details refusal, null when it passes. */
	public static String checkDetails(String details) {
		String trimmed = details == null ? "" : details.trim();
		if (trimmed.length() > DETAILS_MAX) return "bug.details.range";
		return null;
	}

	/**
	 * True when automatic gameplay context applies to a kind: Bug,
	 * Exploit and Map only, never Idea. Null reads as Bug.
	 */
	public static boolean wantsContext(BugCategory category) {
		BugCategory safe = category == null ? BugCategory.BUG : category;
		return safe == BugCategory.BUG || safe == BugCategory.EXPLOIT || safe == BugCategory.MAP;
	}

	/**
	 * GitHub issue title: {@code [PREFIX-TAG] title}, the tag routing
	 * the report to its perimeter repo.
	 */
	public static String githubTitle(BugCategory category, BugScope scope, String title) {
		BugCategory safe = category == null ? BugCategory.BUG : category;
		BugScope area = scope == null ? BugScope.HUB : scope;
		return "[" + safe.prefix() + "-" + area.tag() + "] " + (title == null ? "" : title.trim());
	}

	/** Legacy shape: hub perimeter. */
	public static String githubTitle(BugCategory category, String title) {
		return githubTitle(category, BugScope.HUB, title);
	}

	/** Suggested GitHub labels: player report plus kind plus perimeter. */
	public static List<String> labelsFor(BugCategory category, BugScope scope) {
		BugCategory safe = category == null ? BugCategory.BUG : category;
		BugScope area = scope == null ? BugScope.HUB : scope;
		return List.of("player-report", safe.langKey(), area.label());
	}

	/** Legacy shape: hub perimeter. */
	public static List<String> labelsFor(BugCategory category) {
		return labelsFor(category, BugScope.HUB);
	}

	/**
	 * GitHub issue body: free description first, then the automatic
	 * context. Gameplay context (kit, map, mode) only applies to
	 * Bug/Exploit/Map reports on game perimeters; the version only
	 * to Bug/Exploit/Map; an Idea never carries gameplay context.
	 * Reporter, perimeter, kind and date always apply.
	 */
	public static String githubBody(BugCategory category, BugScope scope, String details, Context ctx) {
		BugCategory safe = category == null ? BugCategory.BUG : category;
		BugScope area = scope == null ? BugScope.HUB : scope;
		String desc = details == null || details.isBlank() ? "(no details)" : details.strip();
		String reporter = ctx == null ? "?" : ctx.reporter();
		String version = ctx == null ? "?" : ctx.version();
		String date = ctx == null ? "?" : ctx.date();
		StringBuilder body = new StringBuilder(desc + "\n\n---\n"
			+ "Contexte\n"
			+ "- Joueur : " + reporter + "\n"
			+ "- Perimetre : " + area.repo() + "\n"
			+ "- Categorie : " + safe.prefix() + "\n");
		if (wantsContext(safe) && area.game()) {
			String kit = ctx == null ? "?" : ctx.kit();
			String map = ctx == null ? "?" : ctx.map();
			String mode = ctx == null ? "?" : ctx.mode();
			body.append("- Kit : ").append(kit).append("\n");
			body.append("- Map : ").append(map).append("\n");
			body.append("- Mode : ").append(mode).append("\n");
		}
		if (wantsContext(safe)) body.append("- Version : ").append(version).append("\n");
		body.append("- Date : ").append(date).append("\n");
		body.append("Labels suggerees : ").append(String.join(", ", labelsFor(safe, area)));
		return body.toString();
	}

	/** Legacy shape: hub perimeter. */
	public static String githubBody(BugCategory category, String details, Context ctx) {
		return githubBody(category, BugScope.HUB, details, ctx);
	}

	/** Minimal GitHub create-issue JSON (title, body, labels). */
	public static String issueJson(String title, String body, List<String> labels) {
		StringBuilder json = new StringBuilder("{\"title\":\"");
		json.append(escape(title == null ? "" : title));
		json.append("\",\"body\":\"");
		json.append(escape(body == null ? "" : body));
		json.append("\",\"labels\":[");
		boolean first = true;
		if (labels != null) {
			for (String label : labels) {
				if (label == null) continue;
				if (!first) json.append(',');
				first = false;
				json.append('"').append(escape(label)).append('"');
			}
		}
		json.append("]}");
		return json.toString();
	}

	/** JSON string escape (quotes, backslashes, control chars). */
	public static String escape(String text) {
		StringBuilder out = new StringBuilder(text.length() + 16);
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			switch (c) {
				case '"' -> out.append("\\\"");
				case '\\' -> out.append("\\\\");
				case '\n' -> out.append("\\n");
				case '\r' -> out.append("\\r");
				case '\t' -> out.append("\\t");
				default -> {
					if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
					else out.append(c);
				}
			}
		}
		return out.toString();
	}
}
