package me.aap.fermata.auto;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.apps.auto.sdk.CarActivity;

import me.aap.fermata.R;
import me.aap.fermata.autobox.AutoBoxSettings;
import me.aap.fermata.autobox.AutoBoxSettings.Shortcut;
import me.aap.fermata.ui.activity.MainActivityDelegate;

/** Home screen with large shortcuts for the car display. */
public class StreamingCarActivity extends CarActivity {
	private LinearLayout content;
	private ScrollView scroll;
	private boolean light;
	private boolean firstLaunch;
	private static boolean menuRequested;

	static void showMenu(CarActivity player) {
		menuRequested = true;
		player.startCarActivity(new Intent(player, CarService.class));
	}

	@Override
	public void onCreate(Bundle state) {
		MainActivityDelegate.setTheme(this, true);
		super.onCreate(state);
		MainCarActivity.initCarActivity(this);
		Context ctx = this;
		content = new LinearLayout(ctx);
		content.setOrientation(LinearLayout.VERTICAL);
		content.setPadding(dp(8), dp(4), dp(8), dp(4));
		scroll = new ScrollView(ctx);
		scroll.setFillViewport(true);
		scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
		scroll.addOnLayoutChangeListener((view, left, top, right, bottom,
				oldLeft, oldTop, oldRight, oldBottom) -> {
			int width = right - left;
			int height = bottom - top;
			if ((width > 0) && (height > 0) &&
					((width != oldRight - oldLeft) || (height != oldBottom - oldTop))) {
				buildTiles(content, width, height);
			}
		});
		setContentView(scroll);
		firstLaunch = state == null;
	}

	private void openInitialScreen() {
		boolean launchDefault = firstLaunch;
		firstLaunch = false;
		if (menuRequested) {
			menuRequested = false;
			MainCarActivity.lastScreen = null;
			return;
		}
		Bundle screen = MainCarActivity.lastScreen;
		if (screen != null) {
			MainCarActivity.lastScreen = null;
			MainCarActivity.launchPlayer(this, new Intent(this, PlayerCarService.class)
					.putExtra(MainCarActivity.PLAYER_SCREEN, screen));
		} else if (launchDefault) {
			String start = AutoBoxSettings.prefs(this).getString(AutoBoxSettings.START_APP, "menu");
			for (var shortcut : AutoBoxSettings.enabledShortcuts(this)) {
				if (shortcut.id().equals(start)) {
					open(shortcut);
					break;
				}
			}
		}
	}

	@Override
	public void onResume() {
		super.onResume();
		if (scroll != null) scroll.post(() -> {
			openInitialScreen();
			if (scroll.getWidth() > 0 && scroll.getHeight() > 0)
				buildTiles(content, scroll.getWidth(), scroll.getHeight());
		});
	}

	private void buildTiles(LinearLayout content, int width, int height) {
		content.removeAllViews();
		var prefs = AutoBoxSettings.prefs(this);
		var shortcuts = AutoBoxSettings.enabledShortcuts(this);
		light = prefs.getBoolean(AutoBoxSettings.LIGHT_THEME, false);
		int background = light ? 0xffedf3f7 : 0xff10141c;
		content.setBackgroundColor(background);
		scroll.setBackgroundColor(background);
		int availableWidth = Math.max(1, width - dp(16));
		int maxColumns = Math.max(1, Math.min(3, prefs.getInt(AutoBoxSettings.COLUMNS, 3)));
		int columns = Math.max(1, Math.min(maxColumns, availableWidth / dp(115)));
		int rows = (shortcuts.size() + columns - 1) / columns;
		int rowHeight = Math.max(dp(86), (height - dp(8)) / rows);
		int tileWidth = availableWidth / columns;
		boolean compact = prefs.getBoolean(AutoBoxSettings.COMPACT, false)
				|| (tileWidth < dp(140)) || (rowHeight < dp(130));

		for (int row = 0; row < rows; row++) {
			var line = new LinearLayout(this);
			line.setOrientation(LinearLayout.HORIZONTAL);
			content.addView(line, new LinearLayout.LayoutParams(-1, rowHeight));
			for (int col = 0; col < columns; col++) {
				int index = row * columns + col;
				if (index >= shortcuts.size()) break;
				var tile = createTile(this, shortcuts.get(index), compact);
				var lp = new LinearLayout.LayoutParams(0, -1, 1);
				lp.setMargins(dp(4), dp(4), dp(4), dp(4));
				line.addView(tile, lp);
			}
		}
	}

	private TextView createTile(Context ctx, Shortcut shortcut, boolean compact) {
		var tile = new TextView(ctx);
		tile.setText(shortcut.label(ctx));
		tile.setTextSize(compact ? 13 : 19);
		tile.setTextColor(light ? 0xff162435 : Color.WHITE);
		tile.setGravity(Gravity.CENTER);
		tile.setFocusable(true);
		tile.setClickable(true);
		tile.setPadding(dp(4), dp(4), dp(4), dp(4));

		var bg = new GradientDrawable();
		bg.setColor(light ? 0xffffffff : 0xff263247);
		bg.setCornerRadius(dp(18));
		tile.setBackground(bg);
		String pkg = shortcut.pkg();
		try {
			var icon = pkg == null ? ctx.getDrawable(shortcut.player() ?
					R.drawable.autobox_launcher : R.drawable.mirror) :
					ctx.getPackageManager().getApplicationIcon(pkg);
			if (icon != null) {
				int size = dp(compact ? 30 : 54);
				icon.setBounds(0, 0, size, size);
				tile.setCompoundDrawables(null, icon, null, null);
				tile.setCompoundDrawablePadding(dp(compact ? 4 : 12));
			}
		} catch (PackageManager.NameNotFoundException ignored) {
			// The user can install the app on the phone and reopen this screen.
		}
		tile.setOnClickListener(v -> open(shortcut));
		return tile;
	}

	private void open(Shortcut shortcut) {
		firstLaunch = false;
		MainCarActivity.lastScreen = null;
		android.util.Log.i("AutoBoxNav", "Selected " + shortcut.id());
		boolean web = AutoBoxSettings.streamingUrl(shortcut.id()) != null;
		if (web || shortcut.player()) {
			var intent = new Intent(this, PlayerCarService.class);
			if (web) intent.setAction(MainActivityDelegate.STREAMING_PREFIX + shortcut.id());
			else if (shortcut.pkg() != null) intent.setAction(MainActivityDelegate.INTENT_ACTION_YOUTUBE);
			else intent.setAction(MainActivityDelegate.INTENT_ACTION_PLAYER);
			MainCarActivity.launchPlayer(this, intent);
		} else {
			MirrorActivity.requestLaunch(shortcut.pkg());
			var intent = new Intent(this, StreamingMirrorService.class);
			if (shortcut.pkg() != null)
				intent.putExtra(MirrorActivity.EXTRA_STREAMING_PACKAGE, shortcut.pkg());
			else intent.putExtra(MirrorActivity.EXTRA_OPEN_PICKER, true);
			startCarActivity(intent);
		}
	}

	private int dp(int value) {
		return Math.round(value * getResources().getDisplayMetrics().density);
	}
}
