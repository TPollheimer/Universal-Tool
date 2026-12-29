package nofrills.config;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class Config {
	public static int saves;

	public static void save() {
		saves++;
	}
}
