package at.tpollheimer.universaltool.mods;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The search by what a setting does. */
class WordSearchTest {
	private static final List<WordSearch.Doc> DOCS = List.of(
			new WordSearch.Doc("Fire Overlay", "SkyA Camera", "Hides the fire on your screen."),
			new WordSearch.Doc("Low HP Alert", "SkyB Combat", "Shows a title when you are about to die."),
			new WordSearch.Doc("Item Lock", "SkyA Inventory", "Stops you from dropping important items."),
			new WordSearch.Doc("Compact Messages", "SkyC Chat", "Puts repeated lines together."),
			new WordSearch.Doc("Scoreboard", "SkyB HUD", "Draws its own scoreboard."),
			new WordSearch.Doc("Chest Value", "SkyA Dungeons", "The profit of each reward chest."),
			new WordSearch.Doc("Pet Display", "SkyC HUD", "Your current pet on the screen."));
	private WordSearch search;

	@BeforeEach
	void words() throws IOException {
		try (InputStream in = WordSearchTest.class.getResourceAsStream("/assets/universal-tool/search-words.txt")) {
			search = new WordSearch(DOCS, new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
		}
	}

	private String best(String query) {
		List<WordSearch.Hit> hits = search.search(query, 10);
		return hits.isEmpty() ? "nothing" : DOCS.get(hits.getFirst().doc()).title();
	}

	@Test
	void findsWhatItShouldDo() {
		assertEquals("Item Lock", best("stop me from dropping my important stuff"));
		assertEquals("Low HP Alert", best("warn me when my health is low"));
		assertEquals("Chest Value", best("how much money is in the chests?"));
		assertEquals("Compact Messages", best("join the same chat lines"));
	}

	@Test
	void understandsSomeGerman() {
		assertEquals("Fire Overlay", best("Feuer ausblenden"));
		assertEquals("Low HP Alert", best("Warnung bei wenig Leben"));
		assertEquals("Pet Display", best("mein Haustier anzeigen"));
	}

	@Test
	void forgivesTyposAndUnfinishedWords() {
		assertEquals("Scoreboard", best("scorebord"));
		assertEquals("Scoreboard", best("scoreb"));
		assertEquals("Low HP Alert", best("helth alrt"));
	}

	@Test
	void findsNothingForNonsenseOrFillerWords() {
		assertTrue(search.search("xyzzy qwrtz", 10).isEmpty());
		assertTrue(search.search("what is it with the", 10).isEmpty());
		assertTrue(search.search("  ", 10).isEmpty());
	}

	@Test
	void endingsDontMatter() {
		for (String w : List.of("jump", "jumps", "jumped", "jumping")) assertEquals("jump", WordSearch.stem(w));
		assertEquals(WordSearch.stem("hide"), WordSearch.stem("hidden"));
		assertEquals(WordSearch.stem("drop"), WordSearch.stem("dropping"));
		assertEquals("boss", WordSearch.stem("bosses"));
	}
}
