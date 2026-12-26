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
import me.aap.fermata.ui.activity.MainActivityDelegate;

/** Home screen with large shortcuts for the car display. */
public class StreamingCarActivity extends CarActivity {
	private static final String[] NAMES = {
			"YouTube", "Netflix", "Disney+", "HBO Max", "Crunchyroll", "Player"
	};
	private static final String[] PACKAGES = {
			"com.google.android.youtube", "com.netflix.mediaclient", "com.disney.disneyplus",
			"com.wbd.stream", "com.crunchyroll.crunchyroid", null
	};

	@Override
	public void onCreate(Bundle state) {
		MainActivityDelegate.setTheme(this, true);
		super.onCreate(state);
		MainCarActivity.initCarActivity(this);
		Context ctx = this;
		var content = new LinearLayout(ctx);
		content.setOrientation(LinearLayout.VERTICAL);
		content.setBackgroundColor(0xff10141c);
		content.setPadding(dp(8), dp(4), dp(8), dp(4));
		var scroll = new ScrollView(ctx);
		scroll.setFillViewport(true);
		scroll.setBackgroundColor(0xff10141c);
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
	}

	private void buildTiles(LinearLayout content, int width, int height) {
		content.removeAllViews();
		int availableWidth = Math.max(1, width - dp(16));
		int columns = Math.max(1, Math.min(3, availableWidth / dp(115)));
		int rows = (NAMES.length + columns - 1) / columns;
		int rowHeight = Math.max(dp(86), (height - dp(8)) / rows);
		int tileWidth = availableWidth / columns;
		boolean compact = (tileWidth < dp(140)) || (rowHeight < dp(130));

		for (int row = 0; row < rows; row++) {
			var line = new LinearLayout(this);
			line.setOrientation(LinearLayout.HORIZONTAL);
			content.addView(line, new LinearLayout.LayoutParams(-1, rowHeight));
			for (int col = 0; col < columns; col++) {
				int index = row * columns + col;
				if (index >= NAMES.length) break;
				var tile = createTile(this, index, compact);
				var lp = new LinearLayout.LayoutParams(0, -1, 1);
				lp.setMargins(dp(4), dp(4), dp(4), dp(4));
				line.addView(tile, lp);
			}
		}
	}

	private TextView createTile(Context ctx, int index, boolean compact) {
		var tile = new TextView(ctx);
		tile.setText(NAMES[index]);
		tile.setTextSize(compact ? 13 : 19);
		tile.setTextColor(Color.WHITE);
		tile.setGravity(Gravity.CENTER);
		tile.setFocusable(true);
		tile.setClickable(true);
		tile.setPadding(dp(4), dp(4), dp(4), dp(4));

		var bg = new GradientDrawable();
		bg.setColor(0xff263247);
		bg.setCornerRadius(dp(18));
		tile.setBackground(bg);
		String pkg = PACKAGES[index];
		try {
			var icon = pkg == null ? ctx.getDrawable(R.drawable.autobox_launcher) :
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
		tile.setOnClickListener(v -> open(index));
		return tile;
	}

	private void open(int index) {
		if ((index == 0) || (PACKAGES[index] == null)) {
			var intent = new Intent(this, MainCarActivity.class);
			if (index == 0) intent.setAction(MainActivityDelegate.INTENT_ACTION_YOUTUBE);
			startCarActivity(intent);
		} else {
			var intent = new Intent(this, MirrorActivity.class);
			intent.putExtra(MirrorActivity.EXTRA_STREAMING_PACKAGE, PACKAGES[index]);
			startCarActivity(intent);
		}
	}

	private int dp(int value) {
		return Math.round(value * getResources().getDisplayMetrics().density);
	}
}
