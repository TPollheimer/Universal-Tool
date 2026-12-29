// From One For All, https://github.com/OFASkyblock/one-for-all (559a939), Copyright (c) 2026 OFASkyblock, MIT license:
// see licenses/one-for-all-MIT.txt. Changed for Universal Tool.
package at.tpollheimer.universaltool.mods;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Small reflection helpers. Every Skyblock mod and config library is reached through here,
 * never compiled against: SkyHanni renames its copy of MoulConfig, and the others change their
 * classes between versions, so a hard link would crash the game instead of just greying out
 * one mod in the search.
 */
final class Reflect {
	private Reflect() {}

	/** Thrown when something an adapter expects is not there, so the message says what was missing. */
	public static final class Missing extends RuntimeException {
		public Missing(String message) {
			super(message);
		}

		public Missing(String message, Throwable cause) {
			super(message, cause);
		}
	}

	private static ClassLoader loader() {
		return Reflect.class.getClassLoader();
	}

	/** The first of the names that can be loaded, or null if none can. */
	public static Class<?> findClass(String... names) {
		for (String name : names) {
			try {
				return Class.forName(name, false, loader());
			} catch (ClassNotFoundException | LinkageError ignored) {
				// try the next name
			}
		}
		return null;
	}

	public static Class<?> requireClass(String... names) {
		Class<?> found = findClass(names);
		if (found == null) throw new Missing("class " + String.join(" or ", names) + " not found");
		return found;
	}

	/** Whether the object's class is, extends or implements a class or interface with this exact name. */
	public static boolean isA(Object object, String className) {
		if (object == null) return false;
		return hasSupertype(object.getClass(), className);
	}

	/** Like {@link #isA} but compares simple names, for libraries whose package may be relocated. */
	public static boolean isASimple(Object object, String simpleName) {
		if (object == null) return false;
		for (Class<?> type : allSupertypes(object.getClass())) {
			if (type.getSimpleName().equals(simpleName)) return true;
		}
		return false;
	}

	public static boolean hasSupertype(Class<?> type, String className) {
		for (Class<?> each : allSupertypes(type)) {
			if (each.getName().equals(className)) return true;
		}
		return false;
	}

	private static Set<Class<?>> allSupertypes(Class<?> type) {
		Set<Class<?>> seen = new HashSet<>();
		Deque<Class<?>> todo = new ArrayDeque<>();
		todo.add(type);
		while (!todo.isEmpty()) {
			Class<?> each = todo.poll();
			if (!seen.add(each)) continue;
			// ArrayDeque refuses null, and Object and interfaces have no superclass
			if (each.getSuperclass() != null) todo.add(each.getSuperclass());
			for (Class<?> iface : each.getInterfaces()) todo.add(iface);
		}
		return seen;
	}

	/** Calls a method by name on an object, matching on argument count and types. */
	public static Object call(Object target, String name, Object... args) {
		if (target == null) throw new Missing("tried to call " + name + "() on null");
		Method method = findMethod(target.getClass(), name, args);
		if (method == null) throw new Missing(target.getClass().getName() + "." + name + "() with " + args.length + " argument(s) not found");
		return invoke(method, target, args);
	}

	/** Like {@link #call}, but null when the method does not exist. */
	public static Object callIfPresent(Object target, String name, Object... args) {
		if (target == null) return null;
		Method method = findMethod(target.getClass(), name, args);
		return method == null ? null : invoke(method, target, args);
	}

	private static final java.util.Map<String, Boolean> HAS_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

	public static boolean hasMethod(Object target, String name, int argCount) {
		if (target == null) return false;
		Class<?> start = target.getClass();
		return HAS_CACHE.computeIfAbsent(start.getName() + "#" + name + "/" + argCount, k -> {
			for (Class<?> type : allSupertypes(start)) {
				for (Method method : type.getDeclaredMethods()) {
					if (method.getName().equals(name) && method.getParameterCount() == argCount) return true;
				}
			}
			return false;
		});
	}

	public static boolean hasMethodStatic(Class<?> type, String name, int argCount) {
		for (Method method : type.getDeclaredMethods()) {
			if (method.getName().equals(name) && method.getParameterCount() == argCount && Modifier.isStatic(method.getModifiers())) return true;
		}
		return false;
	}

	public static Object callStatic(Class<?> type, String name, Object... args) {
		Method method = findMethod(type, name, args);
		if (method == null || !Modifier.isStatic(method.getModifiers())) {
			throw new Missing(type.getName() + "." + name + "() (static) not found");
		}
		return invoke(method, null, args);
	}

	private static Object invoke(Method method, Object target, Object[] args) {
		try {
			method.setAccessible(true);
			return method.invoke(target, args);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause() == null ? e : e.getCause();
			if (cause instanceof RuntimeException runtime) throw runtime;
			if (cause instanceof Error error) throw error;
			throw new RuntimeException(cause);
		} catch (IllegalAccessException | RuntimeException e) {
			throw new Missing("could not call " + method, e);
		}
	}

	/** Lookups happen every frame for the visible rows and thousands of times per refresh, so they're cached. */
	private static final java.util.Map<String, java.util.Optional<Method>> METHOD_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

	private static Method findMethod(Class<?> start, String name, Object[] args) {
		StringBuilder key = new StringBuilder(start.getName()).append('#').append(name);
		for (Object arg : args) key.append(',').append(arg == null ? "null" : arg.getClass().getName());
		return METHOD_CACHE.computeIfAbsent(key.toString(), k -> java.util.Optional.ofNullable(searchMethod(start, name, args))).orElse(null);
	}

	private static Method searchMethod(Class<?> start, String name, Object[] args) {
		// Public interface methods first: calling through them works even when the implementing
		// class itself is not public.
		Method fallback = null;
		for (Class<?> type : allSupertypes(start)) {
			for (Method method : type.getDeclaredMethods()) {
				if (!method.getName().equals(name) || method.getParameterCount() != args.length) continue;
				if (!argsFit(method.getParameterTypes(), args)) continue;
				if (Modifier.isPublic(type.getModifiers()) && Modifier.isPublic(method.getModifiers())) return method;
				if (fallback == null) fallback = method;
			}
		}
		return fallback;
	}

	private static boolean argsFit(Class<?>[] params, Object[] args) {
		for (int i = 0; i < params.length; i++) {
			Object arg = args[i];
			Class<?> param = box(params[i]);
			if (arg == null) {
				if (params[i].isPrimitive()) return false;
				continue;
			}
			if (!param.isInstance(arg)) return false;
		}
		return true;
	}

	private static Class<?> box(Class<?> type) {
		if (!type.isPrimitive()) return type;
		if (type == boolean.class) return Boolean.class;
		if (type == int.class) return Integer.class;
		if (type == long.class) return Long.class;
		if (type == double.class) return Double.class;
		if (type == float.class) return Float.class;
		if (type == short.class) return Short.class;
		if (type == byte.class) return Byte.class;
		if (type == char.class) return Character.class;
		return Void.class;
	}

	/** Reads a field, public or not, from the object's class or any superclass. */
	public static Object get(Object target, String name) {
		if (target == null) throw new Missing("tried to read " + name + " on null");
		Field field = findField(target.getClass(), name);
		if (field == null) throw new Missing(target.getClass().getName() + "." + name + " not found");
		try {
			field.setAccessible(true);
			return field.get(target);
		} catch (IllegalAccessException | RuntimeException e) {
			throw new Missing("could not read " + field, e);
		}
	}

	/** Writes a field, public or not, on the object's class or any superclass. */
	public static void set(Object target, String name, Object value) {
		if (target == null) throw new Missing("tried to write " + name + " on null");
		Field field = findField(target.getClass(), name);
		if (field == null) throw new Missing(target.getClass().getName() + "." + name + " not found");
		try {
			field.setAccessible(true);
			field.set(target, value);
		} catch (IllegalAccessException | RuntimeException e) {
			throw new Missing("could not write " + field, e);
		}
	}

	public static Object getStatic(Class<?> type, String name) {
		Field field = findField(type, name);
		if (field == null || !Modifier.isStatic(field.getModifiers())) {
			throw new Missing(type.getName() + "." + name + " (static) not found");
		}
		try {
			field.setAccessible(true);
			return field.get(null);
		} catch (IllegalAccessException | RuntimeException e) {
			throw new Missing("could not read " + field, e);
		}
	}

	private static Field findField(Class<?> type, String name) {
		for (Class<?> each = type; each != null; each = each.getSuperclass()) {
			try {
				return each.getDeclaredField(name);
			} catch (NoSuchFieldException ignored) {
				// keep walking up
			}
		}
		return null;
	}

	/** Reads an annotation attribute by name, for annotations whose class is not known at compile time. */
	public static Object annotationValue(Object annotation, String attribute) {
		try {
			Method method = ((java.lang.annotation.Annotation) annotation).annotationType().getMethod(attribute);
			method.setAccessible(true);
			return method.invoke(annotation);
		} catch (ReflectiveOperationException | RuntimeException e) {
			throw new Missing("annotation attribute " + attribute + " not found", e);
		}
	}
}
