package com.github.noamm9.config;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public final class ConfigManager {
	public static final ConfigManager INSTANCE = new ConfigManager();
	public int saves;

	public void save() {
		saves++;
	}
}
