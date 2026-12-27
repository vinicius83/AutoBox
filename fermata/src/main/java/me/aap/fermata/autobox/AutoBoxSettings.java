package me.aap.fermata.autobox;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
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

	public record Shortcut(String id, String name, String pkg, int labelRes, boolean player) {
		public String label(Context context) {
			return labelRes == 0 ? name : context.getString(labelRes);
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

	public static SharedPreferences prefs(Context context) {
		return context.getSharedPreferences("autobox_settings", Context.MODE_PRIVATE);
	}

	public static List<Shortcut> shortcuts(Context context) {
		var order = new LinkedHashSet<String>();
		var saved = prefs(context).getString(ORDER, "");
		if (!saved.isEmpty()) order.addAll(Arrays.asList(saved.split(",")));
		for (var shortcut : SHORTCUTS) order.add(shortcut.id());
		var result = new ArrayList<Shortcut>();
		for (var id : order) {
			for (var shortcut : SHORTCUTS) {
				if (shortcut.id().equals(id)) {
					result.add(shortcut);
					break;
				}
			}
		}
		return result;
	}

	public static List<Shortcut> enabledShortcuts(Context context) {
		var result = shortcuts(context);
		var hidden = prefs(context).getStringSet(DISABLED, new HashSet<>());
		result.removeIf(shortcut -> hidden.contains(shortcut.id()));
		if (result.isEmpty()) result.add(SHORTCUTS.get(2));
		return result;
	}

	public static boolean enabled(Context context, String id) {
		return !prefs(context).getStringSet(DISABLED, new HashSet<>()).contains(id);
	}

	public static boolean setEnabled(Context context, String id, boolean enabled) {
		var p = prefs(context);
		var hidden = new HashSet<>(p.getStringSet(DISABLED, new HashSet<>()));
		if (enabled) hidden.remove(id);
		else {
			hidden.add(id);
			if (SHORTCUTS.stream().allMatch(shortcut -> hidden.contains(shortcut.id()))) return false;
		}
		var edit = p.edit().putStringSet(DISABLED, hidden);
		if (!enabled && id.equals(p.getString(START_APP, "menu"))) edit.putString(START_APP, "menu");
		edit.apply();
		return true;
	}

	public static void move(Context context, int index, int direction) {
		var list = shortcuts(context);
		int destination = index + direction;
		if (index < 0 || index >= list.size() || destination < 0 || destination >= list.size()) return;
		var shortcut = list.remove(index);
		list.add(destination, shortcut);
		var ids = new ArrayList<String>();
		for (var item : list) ids.add(item.id());
		prefs(context).edit().putString(ORDER, String.join(",", ids)).apply();
	}

	public static void resetShortcuts(Context context) {
		prefs(context).edit().remove(ORDER).remove(DISABLED).remove(START_APP).apply();
	}
}
