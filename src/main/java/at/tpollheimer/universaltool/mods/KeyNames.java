// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;


import at.tpollheimer.universaltool.compat.Platform;

/** A readable name for a stored key code, for showing keybinds the search can't edit. */
final class KeyNames {
	private KeyNames() {}

	static String of(int code) {
		if (code <= 0) return "None";
		try {
			return Platform.keyName(code);
		} catch (Throwable t) {
			return "Key " + code;
		}
	}
}
