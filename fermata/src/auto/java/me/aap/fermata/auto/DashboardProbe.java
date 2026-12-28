package me.aap.fermata.auto;

import android.graphics.Color;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Temporary, touch-transparent calibration mark for the Desktop Head Unit. */
final class DashboardProbe {
	private static final String TAG = "AutoBoxDashboard";

	static void install(ClassLoader loader) {
		try {
			XposedHelpers.findAndHookMethod("android.view.WindowManagerImpl", loader, "addView",
					View.class, ViewGroup.LayoutParams.class, new XC_MethodHook() {
						@Override
						protected void afterHookedMethod(MethodHookParam p) {
							if (p.hasThrowable() || !(p.args[0] instanceof ViewGroup root) ||
									!(p.args[1] instanceof WindowManager.LayoutParams params) ||
									!"Dashboard".contentEquals(params.getTitle())) return;
							root.post(() -> mark(root));
						}
					});
			Log.i(TAG, "Waiting for Dashboard");
		} catch (Throwable error) {
			Log.w(TAG, "Dashboard probe unavailable", error);
		}
	}

	private static void mark(ViewGroup root) {
		try {
			if (!root.isAttachedToWindow() || root.getDisplay() == null ||
					!"Dashboard".equals(root.getDisplay().getName())) return;
			Log.i(TAG, "Dashboard " + root.getWidth() + "x" + root.getHeight());
			// Limit the experiment to the measured 800x480 simulator layout.
			if (root.getWidth() != 304 || root.getHeight() != 390) return;
			TextView label = new TextView(root.getContext());
			label.setText("AutoBox • teste");
			label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 15);
			label.setTextColor(Color.WHITE);
			label.setBackgroundColor(0xe000635c);
			label.setGravity(android.view.Gravity.CENTER);
			label.measure(View.MeasureSpec.makeMeasureSpec(136, View.MeasureSpec.EXACTLY),
					View.MeasureSpec.makeMeasureSpec(28, View.MeasureSpec.EXACTLY));
			label.layout(8, 208, 144, 236);
			var overlay = root.getOverlay();
			overlay.add(label);
			root.postDelayed(() -> overlay.remove(label), 10000);
			Log.i(TAG, "Calibration mark added for 10 s");
		} catch (RuntimeException error) {
			Log.w(TAG, "Cannot mark dashboard", error);
		}
	}
}
