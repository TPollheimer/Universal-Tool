package at.tpollheimer.universaltool.mods;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds settings by what they do: skips filler words, knows words that mean about the same, forgives typos, and puts
 * the settings first that fit most of what was typed. Word lists only, nothing leaves the computer. No Minecraft classes.
 */
final class WordSearch {
	/** What a setting is searched by. */
	record Doc(String title, String place, String description) {
	}

	record Hit(int doc, double score) {
	}

	/** Say nothing about a setting. "Not", "on" and "off" as well: a setting for it does both. */
	private static final Set<String> FILLER = new HashSet<>(List.of(("a an the this that these those it its i im i'm me my you your we he she they them is are was were be been being am do does did doing done "
			+ "to of in on off at by for from with without and or but if so as than then there here what which who how why when while whenever will would can could should may might must "
			+ "not no don't dont doesn't doesnt only just also too very really some any all every each anything everything nothing get gets getting got make makes making made want wants need needs like thing things something smth stuff "
			+ "have has had having let lets go goes going one way setting settings option feature mod turn turns use uses using used able again back always instead into out over about "
			+ "der die das den dem des ein eine einen einem einer ist sind war wird werden ich mir mich mein meine du dein deine es er sie wir man und oder aber wenn dann als wie was wer "
			+ "mit ohne von vom zu zum zur im am an auf aus bei für fur nicht kein keine nur auch sehr alle alles immer wieder mehr soll sollte kann könnte will möchte dass damit mal so einstellung").split(" ")));

	private static final double TITLE = 3, PLACE = 1.6, DESCRIPTION = 1;
	/** How much a similar word counts against the typed one, and a corrected typo. */
	private static final double SIMILAR = 0.6, TYPO = 0.5;

	/** Word (without its ending) to its group of similar words. */
	private final Map<String, Set<String>> similar = new HashMap<>();
	/** Word to the settings it's in, with the best place it was found in. */
	private final Map<String, Map<Integer, Double>> index = new HashMap<>();
	private final int size;

	WordSearch(List<Doc> docs, List<String> groups) {
		for (String line : groups) {
			if (line.isBlank() || line.startsWith("#")) continue;
			Set<String> words = new LinkedHashSet<>();
			for (String w : line.trim().split("\\s+")) words.add(stem(w));
			for (String w : words) similar.computeIfAbsent(w, k -> new LinkedHashSet<>()).addAll(words);
		}
		size = docs.size();
		for (int i = 0; i < size; i++) {
			Doc d = docs.get(i);
			add(i, d.title, TITLE);
			add(i, d.place, PLACE);
			add(i, d.description, DESCRIPTION);
		}
	}

	private void add(int doc, String text, double weight) {
		for (String w : words(text)) if (!FILLER.contains(w)) index.computeIfAbsent(stem(w), k -> new HashMap<>()).merge(doc, weight, Math::max);
	}

	private static List<String> words(String text) {
		List<String> out = new ArrayList<>();
		for (String w : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}']+")) if (!w.isEmpty()) out.add(w);
		return out;
	}

	/** Without its ending, so "jumps", "jumped" and "jumping" are one word. */
	static String stem(String w) {
		String s = w.endsWith("'s") ? w.substring(0, w.length() - 2) : w;
		if (s.length() > 4 && s.endsWith("ies")) return s.substring(0, s.length() - 3) + "y";
		if (s.length() > 5 && s.endsWith("ing")) s = s.substring(0, s.length() - 3);
		else if (s.length() > 4 && s.endsWith("ed")) s = s.substring(0, s.length() - 2);
		else if (s.length() > 4 && (s.endsWith("ches") || s.endsWith("shes") || s.endsWith("sses") || s.endsWith("xes"))) s = s.substring(0, s.length() - 2);
		else if (s.length() > 3 && s.endsWith("s") && !s.endsWith("ss") && !s.endsWith("us")) s = s.substring(0, s.length() - 1);
		// "hidden" / "hide", "stopping" / "stop", "message" / "messaging"
		if (s.length() > 3 && s.charAt(s.length() - 1) == s.charAt(s.length() - 2) && "bdgmnprt".indexOf(s.charAt(s.length() - 1)) >= 0) s = s.substring(0, s.length() - 1);
		if (s.length() > 3 && s.endsWith("e")) s = s.substring(0, s.length() - 1);
		return switch (s) {
			case "hidden", "hid" -> "hid";
			case "shown" -> "show";
			case "dying", "died" -> "die";
			default -> s;
		};
	}

	/** The settings that fit a good part of what was typed, best first. */
	List<Hit> search(String query, int limit) {
		List<Map<Integer, Double>> found = new ArrayList<>();
		List<Double> weights = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		List<String> meanings = new ArrayList<>();
		List<String> typed = words(query);
		for (int i = 0; i < typed.size(); i++) {
			String w = typed.get(i), s = stem(w);
			if (FILLER.contains(w) || w.length() < 2 || !seen.add(s)) continue;
			Map<Integer, Double> hits = lookup(s, i == typed.size() - 1);
			// "Sound volume" is one thing said twice
			int same = -1, n = 0;
			for (String before : meanings) {
				if (similar.getOrDefault(before, Set.of()).contains(s)) same = n;
				n++;
			}
			if (same >= 0) {
				Map<Integer, Double> first = found.get(same);
				hits.forEach((doc, how) -> first.merge(doc, how, Math::max));
				continue;
			}
			meanings.add(s);
			found.add(hits);
			// A rare word says more than one that's everywhere. An unknown one counts a little: something is missing
			weights.add(hits.isEmpty() ? 1.5 : Math.log(1 + (double) size / hits.size()));
		}
		if (found.isEmpty()) return List.of();
		double all = weights.stream().mapToDouble(Double::doubleValue).sum();
		Map<Integer, double[]> sums = new HashMap<>();
		for (int i = 0; i < found.size(); i++) {
			double weight = weights.get(i);
			found.get(i).forEach((doc, how) -> {
				double[] sum = sums.computeIfAbsent(doc, k -> new double[2]);
				sum[0] += weight * how;
				sum[1] += weight * Math.min(1, how);
			});
		}
		List<Hit> out = new ArrayList<>();
		sums.forEach((doc, sum) -> {
			double fits = sum[1] / all;
			if (fits >= 0.3) out.add(new Hit(doc, sum[0] * fits));
		});
		out.sort(Comparator.comparingDouble(Hit::score).reversed().thenComparingInt(Hit::doc));
		// Far worse than the best one: not what you meant
		if (!out.isEmpty()) {
			double least = out.getFirst().score * 0.3;
			out.removeIf(h -> h.score < least);
		}
		return out.size() > limit ? List.copyOf(out.subList(0, limit)) : out;
	}

	/** Where a word or a similar one is, and how good that is. {@code open}: it may not be typed to its end yet. */
	private Map<Integer, Double> lookup(String word, boolean open) {
		Map<Integer, Double> out = new HashMap<>();
		take(out, word, 1);
		for (String other : similar.getOrDefault(word, Set.of())) if (!other.equals(word)) take(out, other, SIMILAR);
		if (open && word.length() >= 3) for (String known : index.keySet()) if (known.length() > word.length() && known.startsWith(word)) take(out, known, 0.8);
		if (out.isEmpty() && word.length() >= 4) {
			for (String known : index.keySet()) if (close(word, known)) take(out, known, TYPO);
			for (Map.Entry<String, Set<String>> e : similar.entrySet()) if (close(word, e.getKey())) for (String other : e.getValue()) take(out, other, TYPO * SIMILAR);
		}
		return out;
	}

	private void take(Map<Integer, Double> out, String word, double times) {
		index.getOrDefault(word, Map.of()).forEach((doc, how) -> out.merge(doc, how * times, Math::max));
	}

	/** One letter wrong, missing, extra or swapped; two in long words. */
	static boolean close(String a, String b) {
		int max = Math.min(a.length(), b.length()) >= 8 ? 2 : 1;
		if (Math.abs(a.length() - b.length()) > max || a.charAt(0) != b.charAt(0)) return false;
		int[][] d = new int[a.length() + 1][b.length() + 1];
		for (int i = 0; i <= a.length(); i++) d[i][0] = i;
		for (int j = 0; j <= b.length(); j++) d[0][j] = j;
		for (int i = 1; i <= a.length(); i++) {
			for (int j = 1; j <= b.length(); j++) {
				boolean same = a.charAt(i - 1) == b.charAt(j - 1);
				d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + (same ? 0 : 1));
				if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
			}
		}
		return d[a.length()][b.length()] <= max;
	}
}
