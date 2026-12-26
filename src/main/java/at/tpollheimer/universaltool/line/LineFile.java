package at.tpollheimer.universaltool.line;

import java.util.ArrayList;
import java.util.List;

/** Reads the cutting lines: spots to stand on, each with points to aim at in order. No Minecraft classes. */
public final class LineFile {
	/** You count as standing at a spot up to this far to the side, */
	private static final double SIDE = 5;
	/** this far below it, and this far above it (you jump up the trunk). */
	private static final double BELOW = 2, ABOVE = 7.5;

	public record Point(double x, double y, double z) {
	}

	public record Spot(Point at, String name, List<Point> aims) {
	}

	/** @param problems lines that couldn't be read, for the player */
	public record Result(List<Spot> spots, List<String> problems) {
	}

	private LineFile() {
	}

	public static Result read(String text) {
		List<Spot> spots = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		int number = 0;
		for (String line : text.split("\n", -1)) {
			number++;
			String s = line.strip();
			if (s.isEmpty() || s.startsWith("#")) continue;
			String[] w = s.split("\\s+", 5);
			try {
				Point p = new Point(coordinate(w[1]), coordinate(w[2]), coordinate(w[3]));
				if (w[0].equals("spot")) spots.add(new Spot(p, w.length > 4 ? w[4] : "", new ArrayList<>()));
				else if (w[0].equals("aim") && !spots.isEmpty()) spots.getLast().aims().add(p);
				else problems.add("line " + number);
			} catch (RuntimeException e) {
				problems.add("line " + number);
			}
		}
		return new Result(spots, problems);
	}

	private static double coordinate(String s) {
		double v = Double.parseDouble(s);
		if (!Double.isFinite(v)) throw new NumberFormatException(s);
		return v;
	}

	/** The spot you're standing at, or null. */
	public static Spot at(List<Spot> spots, double x, double y, double z) {
		Spot best = null;
		double bestDistance = 0;
		for (Spot s : spots) {
			double dx = x - s.at().x(), dy = y - s.at().y(), dz = z - s.at().z(), side = dx * dx + dz * dz;
			if (side > SIDE * SIDE || dy < -BELOW || dy > ABOVE) continue;
			double d = side + dy * dy;
			if (best == null || d < bestDistance) {
				best = s;
				bestDistance = d;
			}
		}
		return best;
	}

	/**
	 * Cuts off the part of a line that's behind you. Both ends are x, y, z, w as the camera sees them (w = how far in
	 * front). Returns false when nothing is left.
	 */
	public static boolean cutBehind(float[] a, float[] b) {
		float near = 0.05f;
		if (a[3] < near && b[3] < near) return false;
		if (a[3] < near) move(a, b, near);
		else if (b[3] < near) move(b, a, near);
		return true;
	}

	private static void move(float[] behind, float[] front, float near) {
		float t = (near - behind[3]) / (front[3] - behind[3]);
		for (int i = 0; i < 4; i++) behind[i] += (front[i] - behind[i]) * t;
	}
}
