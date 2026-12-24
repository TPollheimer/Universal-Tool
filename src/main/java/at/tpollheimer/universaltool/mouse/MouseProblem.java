package at.tpollheimer.universaltool.mouse;

import java.io.IOException;

/** Why a mouse can't be used. The screen shows a page for each kind. */
public final class MouseProblem extends IOException {
	public enum Kind {
		NOT_LINUX, NOT_FOUND, NOT_SUPPORTED, NO_PERMISSION, FAILED
	}

	public final Kind kind;

	MouseProblem(Kind kind, String message) {
		super(message);
		this.kind = kind;
	}
}
