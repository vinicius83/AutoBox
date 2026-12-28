package me.aap.fermata.auto;

import android.graphics.SurfaceTexture;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.widget.FrameLayout;
import android.view.Surface;
import android.view.TextureView;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import me.aap.fermata.BuildConfig;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Temporary, touch-transparent video test for the Desktop Head Unit. */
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
			if (root.getWidth() <= 0 || root.getHeight() <= 0) return;
			var preview = new Preview(root);
			root.getOverlay().add(preview);
			root.getViewTreeObserver().addOnGlobalLayoutListener(preview);
			preview.onGlobalLayout();
		} catch (RuntimeException e) {
			Log.w(TAG, "Dashboard unavailable", e);
		}
	}

	private static final class Preview extends FrameLayout implements ServiceConnection,
			TextureView.SurfaceTextureListener, android.view.ViewTreeObserver.OnGlobalLayoutListener {
		private final ViewGroup root;
		private final TextureView texture;
		private final Messenger reply;
		private Messenger remote;
		private Surface surface;
		private boolean bound;
		private boolean active;
		private int frames;
		private final Runnable checkFrames = this::checkFrames;
		private int initialFrames;

		Preview(ViewGroup root) {
			super(root.getContext());
			this.root = root;
			texture = new TextureView(getContext());
			texture.setSurfaceTextureListener(this);
			addView(texture);
			setBackgroundColor(0xff101114);
			setAlpha(0f);
			reply = new Messenger(new Handler(root.getHandler().getLooper(), msg -> {
				active = msg.what == 1;
				setAlpha(active ? 1f : 0f);
				watchFrames();
				Log.i(TAG, "YouTube active=" + active);
				return true;
			}));
		}

		@Override
		public void onGlobalLayout() {
			int w = root.getWidth(), h = root.getHeight();
			if (w <= 0 || h <= 0) return;
			int top = findLowerCard(root, 0, w, h);
			int available = h - top - Math.round(h * 0.23f);
			if (available <= 0) return;
			int height = Math.min(available, w * 9 / 16);
			int width = Math.min(w, height * 16 / 9);
			if (top == getTop() && w == getWidth() && height == getHeight()) return;
			texture.setLayoutParams(new LayoutParams(width, height, android.view.Gravity.CENTER));
			measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
					MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
			layout(0, top, w, top + height);
			Log.i(TAG, "Layout " + w + "x" + height + " top=" + top);
		}

		private static int findLowerCard(ViewGroup group, int offset, int w, int h) {
			for (int i = 0; i < group.getChildCount(); i++) {
				View child = group.getChildAt(i);
				if (child.getVisibility() != VISIBLE) continue;
				int y = offset + child.getTop();
				if (child.getWidth() >= w * .9 && y > h * .4 && y < h * .6 &&
						y + child.getHeight() >= h * .95) return y;
				if (child instanceof ViewGroup inner) {
					int result = findLowerCard(inner, y, w, h);
					if (result > 0) return result;
				}
			}
			return 0;
		}

		@Override
		public void onSurfaceTextureAvailable(SurfaceTexture t, int width, int height) {
			t.setDefaultBufferSize(640, 360);
			surface = new Surface(t);
			try {
				Intent intent = new Intent().setClassName(BuildConfig.APPLICATION_ID,
						"me.aap.fermata.autobox.DashboardVideo");
				bound = getContext().bindService(intent, this, Context.BIND_AUTO_CREATE);
				Log.i(TAG, "Binding AutoBox: " + bound);
			} catch (RuntimeException e) {
				Log.w(TAG, "Cannot bind AutoBox", e);
			}
		}

		@Override
		public void onServiceConnected(ComponentName name, IBinder binder) {
			if (!bound || surface == null) return;
			remote = new Messenger(binder);
			send(1, surface);
		}

		private void send(int what, Surface target) {
			if (remote == null) return;
			Message msg = Message.obtain(null, what, target);
			msg.replyTo = reply;
			try {
				remote.send(msg);
			} catch (RemoteException e) {
				Log.w(TAG, "AutoBox disconnected", e);
			}
		}

		@Override
		public void onServiceDisconnected(ComponentName name) {
			remote = null;
			active = false;
			setAlpha(0f);
		}

		@Override
		protected void onWindowVisibilityChanged(int visibility) {
			super.onWindowVisibilityChanged(visibility);
			if (active) watchFrames();
		}

		private void watchFrames() {
			removeCallbacks(checkFrames);
			if (!active || getWindowVisibility() != VISIBLE) return;
			initialFrames = frames;
			postDelayed(checkFrames, 1500);
		}

		private void checkFrames() {
			// A single still frame may arrive when the presentation is attached.
			if (!active || !isShown() || surface == null || frames - initialFrames > 2) return;
			Log.i(TAG, "No moving frames after dashboard became visible");
			send(3, null);
		}

		@Override
		public void onSurfaceTextureUpdated(SurfaceTexture t) {
			if (++frames % 120 == 1) Log.i(TAG, "Surface updates=" + frames);
		}

		@Override
		public void onSurfaceTextureSizeChanged(SurfaceTexture t, int width, int height) {
			t.setDefaultBufferSize(640, 360);
		}

		@Override
		public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
			send(2, null);
			if (bound) getContext().unbindService(this);
			bound = false;
			onServiceDisconnected(null);
			if (surface != null) surface.release();
			surface = null;
			return true;
		}

		@Override
		protected void onDetachedFromWindow() {
			removeCallbacks(checkFrames);
			if (root.getViewTreeObserver().isAlive())
				root.getViewTreeObserver().removeOnGlobalLayoutListener(this);
			super.onDetachedFromWindow();
		}
	}
}
