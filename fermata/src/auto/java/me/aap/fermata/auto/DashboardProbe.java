package me.aap.fermata.auto;

import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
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
			// Limit the experiment to the measured 800x480 simulator layout.
			if (root.getWidth() != 304 || root.getHeight() != 390) return;
			var video = new Preview(root);
			video.measure(View.MeasureSpec.makeMeasureSpec(188, View.MeasureSpec.EXACTLY),
					View.MeasureSpec.makeMeasureSpec(106, View.MeasureSpec.EXACTLY));
			video.layout(58, 202, 246, 308);
			root.getOverlay().add(video);
			root.postDelayed(video, 13000);
			Log.i(TAG, "Video attached, accelerated=" + root.isHardwareAccelerated());
		} catch (RuntimeException error) {
			Log.w(TAG, "Cannot attach video", error);
		}
	}

	private static final class Preview extends TextureView implements TextureView.SurfaceTextureListener, Runnable {
		private final ViewGroup root;
		private MediaPlayer player;
		private int frames;
		private boolean closed;

		Preview(ViewGroup root) {
			super(root.getContext());
			this.root = root;
			setSurfaceTextureListener(this);
		}

		@Override
		public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
			if (closed) return;
			try (var clip = getContext().createPackageContext(BuildConfig.APPLICATION_ID, 0)
					.getAssets().openFd("autobox-demo.mp4")) {
				player = new MediaPlayer();
				player.setDataSource(clip.getFileDescriptor(), clip.getStartOffset(), clip.getLength());
				Surface surface = new Surface(texture);
				try {
					player.setSurface(surface);
				} finally {
					surface.release();
				}
				player.setOnPreparedListener(MediaPlayer::start);
				player.setOnCompletionListener(p -> run());
				player.setOnErrorListener((p, what, extra) -> {
					Log.w(TAG, "Playback error " + what + "/" + extra);
					run();
					return true;
				});
				player.prepareAsync();
			} catch (Exception e) {
				Log.w(TAG, "Cannot open clip", e);
				root.post(this);
			}
		}

		@Override
		public void onSurfaceTextureUpdated(SurfaceTexture texture) {
			if (++frames == 1) Log.i(TAG, "First video frame");
		}

		@Override
		public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {}

		@Override
		public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
			releasePlayer();
			return true;
		}

		@Override
		protected void onDetachedFromWindow() {
			releasePlayer();
			super.onDetachedFromWindow();
		}

		private void releasePlayer() {
			if (player != null) {
				player.release();
				player = null;
			}
		}

		@Override
		public void run() {
			if (closed) return;
			closed = true;
			root.removeCallbacks(this);
			releasePlayer();
			root.getOverlay().remove(this);
			Log.i(TAG, "Preview finished, frames=" + frames);
		}
	}
}