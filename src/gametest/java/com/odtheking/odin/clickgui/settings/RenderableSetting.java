package com.odtheking.odin.clickgui.settings;

/** A stand-in for the in-game test, with the names the real mod uses (from its source). Not the real mod. */
public abstract class RenderableSetting {
	private final String name, description;

	protected RenderableSetting(String name, String description) {
		this.name = name;
		this.description = description;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public boolean getHidden() {
		return false;
	}
}
