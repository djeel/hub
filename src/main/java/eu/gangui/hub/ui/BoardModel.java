package eu.gangui.hub.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Scoreboard lines in the legacy GangUI shape: blank padding, labeled stat
 * lines, blank, gold footer. The Sidebar carries the title; lines never
 * repeat it. Pure MiniMessage strings so the contract stays unit-testable.
 */
public final class BoardModel {

	private static final String BLANK = "";
	private static final String FOOTER = "<yellow>mc.gangui.eu</yellow>";
	/** House separator and gold footer for the hub-shape cards. */
	public static final String SEPARATOR = "<color:#6D7488><st>------------</st></color>";
	public static final String GOLD_FOOTER = "<gold>mc.gangui.eu</gold>";

	private BoardModel() {
	}

	/** Lobby card: name, ping, record, rating, winstreak. */
	public static List<String> lobbyLines(String nameLine, String pingLine,
		String recordLine, String ratingLine, String streakLine) {
		return List.of(
			BLANK,
			nameLine,
			pingLine,
			recordLine,
			ratingLine,
			streakLine,
			BLANK,
			FOOTER);
	}

	/** Hub-shape lobby card: grade, pseudo and online between separators. */
	public static List<String> lobbyLines(String gradeLine, String pseudoStat, String onlineStat) {
		return List.of(SEPARATOR, gradeLine, pseudoStat, onlineStat, SEPARATOR, GOLD_FOOTER);
	}

	/** Hub-shape FFA card: grade, kit, arena and online between separators. */
	public static List<String> ffaLines(String gradeLine, String kitStat,
		String arenaStat, String onlineStat, String footer) {
		return List.of(SEPARATOR, gradeLine, kitStat, arenaStat, onlineStat, SEPARATOR, footer);
	}

	/** Gold house footer for the hub-shape cards. */
	public static String footer() {
		return GOLD_FOOTER;
	}

	/** Duel card: rank, kit, opponent, timer. */
	public static List<String> duelLines(String rankBadge, String kitLabel, String kitName,
		String foeLabel, String foeName, String timerLabel, String timer, String footer) {
		List<String> lines = new ArrayList<>();
		lines.add(SEPARATOR);
		lines.add(rankBadge);
		lines.add(stat(kitLabel, kitName));
		lines.add(stat(foeLabel, foeName));
		lines.add(stat(timerLabel, timer));
		lines.add(SEPARATOR);
		lines.add(footer);
		return List.copyOf(lines);
	}

	/** Minimal lobby card: name + rating only. */
	public static List<String> lobbyMinimal(String nameLine, String ratingLine) {
		return List.of(
			BLANK,
			nameLine,
			ratingLine,
			BLANK,
			FOOTER);
	}

	/** Minimal duel card: kit + foe only. */
	public static List<String> duelMinimal(String kitLabel, String kitName,
		String foeLabel, String foeName, String footer) {
		List<String> lines = new ArrayList<>();
		lines.add(BLANK);
		lines.add(stat(kitLabel, kitName));
		lines.add(stat(foeLabel, foeName));
		lines.add(BLANK);
		lines.add(footer);
		return List.copyOf(lines);
	}

	public static String stat(String label, String value) {
		return "<color:#A6AEC2>" + label + "<color:#6D7488> • </color><color:#F2F4FA>" + value + "</color>";
	}
}
