package me.aap.fermata.autobox;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

import me.aap.fermata.R;

/** Shared preferences for the phone dashboard and car launcher. */
public final class AutoBoxSettings {
	public static final String COLUMNS = "columns";
	public static final String COMPACT = "compact";
	public static final String LIGHT_THEME = "light_theme";
	public static final String START_APP = "start_app";
	public static final String MIRROR_DIM = "mirror_dim";
	public static final String MIRROR_ORIENTATION = "mirror_orientation";
	public static final String CONTROLS_HIDDEN = "controls_hidden";
	public static final String CONTROLS_MANUAL = "controls_manual";
	public static final String YOUTUBE_QUALITY = "youtube_quality";
	public static final String YOUTUBE_RESUME = "youtube_resume";

	private static final String ORDER = "shortcut_order";
	private static final String DISABLED = "shortcut_disabled";
	private static final String CUSTOM = "shortcut_custom";
	private static final String CUSTOM_NAME = "shortcut_name_";
	private static final String CUSTOM_ID = "app:";

	public record Shortcut(String id, String name, String pkg, int labelRes, boolean player) {
		public String label(Context context) {
			return labelRes == 0 ? name : context.getString(labelRes);
		}

		public boolean custom() {
			return id.startsWith(CUSTOM_ID);
		}
	}

	private static final List<Shortcut> SHORTCUTS = List.of(
			new Shortcut("youtube", "YouTube", "com.google.android.youtube", 0, true),
			new Shortcut("netflix", "Netflix", "com.netflix.mediaclient", 0, false),
			new Shortcut("mirror", null, null, R.string.streaming_mirror_apps, false),
			new Shortcut("prime", "Prime Video", "com.amazon.avod.thirdpartyclient", 0, false),
			new Shortcut("disney", "Disney+", "com.disney.disneyplus", 0, false),
			new Shortcut("hbo", "HBO Max", "com.wbd.stream", 0, false),
			new Shortcut("globo", "Globoplay", "com.globo.globotv", 0, false),
			new Shortcut("paramount", "Paramount+", "com.cbs.ca", 0, false),
			new Shortcut("crunchyroll", "Crunchyroll", "com.crunchyroll.crunchyroid", 0, false),
			new Shortcut("universal", "Universal+", "com.play.universal", 0, false),
			new Shortcut("pluto", "Pluto TV", "tv.pluto.android", 0, false),
			new Shortcut("player", "Player", null, 0, true)
	);

	private AutoBoxSettings() {}

	public static String streamingUrl(String id) {
		if (id == null) return null;
		return switch (id) {
			case "netflix" -> "https://www.netflix.com/browse";
			case "prime" -> "https://www.primevideo.com/";
			case "disney" -> "https://www.disneyplus.com/";
			case "hbo" -> "https://www.hbomax.com/br/pt";
			case "globo" -> "https://globoplay.globo.com/";
			case "paramount" -> "https://www.paramountplus.com/br/";
			case "crunchyroll" -> "https://www.crunchyroll.com/pt-br";
			case "universal" -> "https://www.universalplus.com/";
			case "pluto" -> "https://pluto.tv/br/";
			default -> null;
		};
	}

	public static SharedPreferences prefs(Context context) {
		return context.getSharedPreferences("autobox_settings", Context.MODE_PRIVATE);
	}

	public static List<Shortcut> shortcuts(Context context) {
		var available = allShortcuts(context);
		var order = new LinkedHashSet<String>();
		var saved = prefs(context).getString(ORDER, "");
		if (!saved.isEmpty()) order.addAll(Arrays.asList(saved.split(",")));
		for (var shortcut : available) order.add(shortcut.id());
		var result = new ArrayList<Shortcut>();
		for (var id : order) {
			for (var shortcut : available) {
				if (shortcut.id().equals(id)) {
					result.add(shortcut);
					break;
				}
			}
		}
		return result;
	}

	private static List<Shortcut> allShortcuts(Context context) {
		var pm = context.getPackageManager();
		var installed = new LinkedHashMap<String, String>();
		var intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
		for (var info : pm.queryIntentActivities(intent, 0)) {
			String pkg = info.activityInfo.packageName;
			if (!pkg.equals(context.getPackageName()))
				installed.putIfAbsent(pkg, info.loadLabel(pm).toString());
		}
		var result = new ArrayList<Shortcut>();
		for (var shortcut : SHORTCUTS) {
			boolean present = installed.remove(shortcut.pkg()) != null;
			if (shortcut.pkg() == null || shortcut.player() || present) result.add(shortcut);
		}
		var discovered = new ArrayList<Shortcut>();
		installed.forEach((pkg, name) -> discovered.add(new Shortcut(CUSTOM_ID + pkg, name, pkg, 0, false)));
		discovered.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
		result.addAll(discovered);
		return result;
	}

	public static List<Shortcut> enabledShortcuts(Context context) {
		return enabledShortcuts(context, shortcuts(context));
	}

	public static List<Shortcut> enabledShortcuts(Context context, List<Shortcut> shortcuts) {
		var p = prefs(context);
		var optedIn = p.getStringSet(CUSTOM, new HashSet<>());
		var hidden = p.getStringSet(DISABLED, new HashSet<>());
		var result = new ArrayList<>(shortcuts);
		result.removeIf(shortcut -> hidden.contains(shortcut.id()) ||
				(shortcut.custom() && !optedIn.contains(shortcut.pkg())));
		if (result.isEmpty()) result.add(SHORTCUTS.get(2));
		return result;
	}

	public static boolean setEnabled(Context context, Shortcut shortcut, boolean enabled) {
		String id = shortcut.id();
		var p = prefs(context);
		var hidden = new HashSet<>(p.getStringSet(DISABLED, new HashSet<>()));
		var optedIn = new HashSet<>(p.getStringSet(CUSTOM, new HashSet<>()));
		if (enabled) hidden.remove(id);
		else {
			var active = enabledShortcuts(context);
			if (active.size() == 1 && active.get(0).id().equals(id)) return false;
			hidden.add(id);
		}
		if (shortcut.custom()) {
			if (enabled) optedIn.add(shortcut.pkg());
			else optedIn.remove(shortcut.pkg());
		}
		var edit = p.edit().putStringSet(DISABLED, hidden).putStringSet(CUSTOM, optedIn);
		if (enabled) {
			var order = new LinkedHashSet<>(Arrays.asList(p.getString(ORDER, "").split(",")));
			order.remove("");
			for (var item : enabledShortcuts(context)) order.add(item.id());
			order.remove(id);
			order.add(id);
			edit.putString(ORDER, String.join(",", order));
		}
		if (!enabled && id.equals(p.getString(START_APP, "menu"))) edit.putString(START_APP, "menu");
		edit.apply();
		return true;
	}

	public static void move(Context context, int index, int direction) {
		var list = enabledShortcuts(context);
		int destination = index + direction;
		if (index < 0 || index >= list.size() || destination < 0 || destination >= list.size()) return;
		var shortcut = list.remove(index);
		list.add(destination, shortcut);
		var ids = new LinkedHashSet<String>();
		for (var item : list) ids.add(item.id());
		var saved = prefs(context).getString(ORDER, "");
		if (!saved.isEmpty()) ids.addAll(Arrays.asList(saved.split(",")));
		prefs(context).edit().putString(ORDER, String.join(",", ids)).apply();
	}

	public static void resetShortcuts(Context context) {
		var p = prefs(context);
		var edit = p.edit().remove(ORDER).remove(DISABLED).remove(START_APP).remove(CUSTOM);
		for (var key : p.getAll().keySet()) {
			if (key.startsWith(CUSTOM_NAME)) edit.remove(key);
		}
		edit.apply();
	}
}
