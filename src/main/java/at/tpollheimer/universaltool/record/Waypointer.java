package at.tpollheimer.universaltool.record;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the routes that are shown right now from the Waypointer mod, if it's installed. Waypointer hands over its public
 * API through the "waypointer:api" entrypoint; it's called by name, so this mod neither needs nor contains Waypointer.
 */
public final class Waypointer {
	private static Object api;

	public record Route(String name, List<Point> points) {
	}

	public record Point(int x, int y, int z, String name) {
	}

	private Waypointer() {
	}

	/** Called by Waypointer once its API is ready (see fabric.mod.json). */
	public static void ready(Object waypointerApi) {
		api = waypointerApi;
	}

	public static boolean available() {
		return api != null;
	}

	/** The routes shown right now, empty without Waypointer. Only reads. */
	public static List<Route> routes() throws ReflectiveOperationException {
		List<Route> out = new ArrayList<>();
		if (api == null) return out;
		for (Object group : (List<?>) get(api, "activeGroups")) {
			List<Point> points = new ArrayList<>();
			for (Object p : (List<?>) get(group, "waypoints")) points.add(new Point((int) get(p, "x"), (int) get(p, "y"), (int) get(p, "z"), (String) get(p, "name")));
			out.add(new Route((String) get(group, "name"), points));
		}
		return out;
	}

	private static Object get(Object from, String method) throws ReflectiveOperationException {
		// The API's own class may be hidden, its interface isn't
		for (Class<?> i : from.getClass().getInterfaces()) {
			for (Method m : i.getMethods()) if (m.getName().equals(method) && m.getParameterCount() == 0) return m.invoke(from);
		}
		return from.getClass().getMethod(method).invoke(from);
	}
}
