package me.aap.fermata.autobox;

import android.app.Presentation;
import android.app.Service;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.util.Log;
import android.view.Surface;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.Arrays;

import me.aap.fermata.media.service.MediaSessionCallback;

/** Main-thread rendezvous between the parked YouTube view and the projection surface. */
public final class DashboardVideo extends Service {
	private static final String TAG = "AutoBoxDashboard";
	private static DashboardVideo instance;
	private static Object owner;
	private static ViewGroup video;
	private static MediaSessionCallback session;
	private static Runnable resumeWebView;
	private final Handler handler = new Handler(android.os.Looper.getMainLooper());
	private int generation;
	private ViewGroup original;
	private int index;
	private ViewGroup.LayoutParams params;
	private VirtualDisplay display;
	private Presentation window;
	private Surface surface;
	private Messenger peer;

	public static boolean offer(Object fragment, ViewGroup view, MediaSessionCallback callback,
								Runnable resume) {
		if (view.getChildCount() == 0 || !(view.getParent() instanceof ViewGroup)) return false;
		if (owner != null) withdraw(owner);
		owner = fragment;
		video = view;
		session = callback;
		resumeWebView = resume;
		Log.i(TAG, "YouTube fullscreen available");
		if (instance != null) instance.attachVideo();
		return true;
	}

	public static void withdraw(Object fragment) {
		if (owner != fragment) return;
		if (instance != null) instance.restore();
		owner = null;
		video = null;
		session = null;
		resumeWebView = null;
	}

	@Override
	public IBinder onBind(Intent intent) {
		instance = this;
		return new Messenger(new Handler(getMainLooper(), this::receive)).getBinder();
	}

	private boolean receive(Message msg) {
		String[] packages = getPackageManager().getPackagesForUid(msg.sendingUid);
		if (instance != this || packages == null || !Arrays.asList(packages)
				.contains("com.google.android.projection.gearhead") || msg.replyTo == null) return true;
		if (msg.what == 1 && msg.obj instanceof Surface s && s.isValid()) {
			disconnect();
			peer = msg.replyTo;
			surface = s;
			Log.i(TAG, "Projection surface connected");
			attachVideo();
		} else if (msg.what == 2 && msg.replyTo.equals(peer)) {
			disconnect();
		}
		return true;
	}

	private void attachVideo() {
		if (video == null || surface == null || window != null ||
				!(video.getParent() instanceof ViewGroup parent)) return;
		try {
			display = getSystemService(DisplayManager.class).createVirtualDisplay(
					"AutoBox YouTube", 640, 360, 160, surface,
					DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY |
							DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
			if (display == null) return;
			window = new Presentation(this, display.getDisplay(),
					android.R.style.Theme_Material_NoActionBar_Fullscreen);
			FrameLayout host = new FrameLayout(window.getContext());
			window.setContentView(host);
			window.show();
			original = parent;
			index = parent.indexOfChild(video);
			params = video.getLayoutParams();
			parent.removeView(video);
			host.addView(video, new FrameLayout.LayoutParams(-1, -1));
			notifyPeer(1);
			resumeWebView.run();
			monitorPlayback();
			Log.i(TAG, "YouTube attached");
		} catch (RuntimeException e) {
			Log.w(TAG, "Cannot present YouTube", e);
			restore();
		}
	}

	// The media card extrapolates time even when the WebView is suspended.
	// Sample the actual player clock independently of dashboard layout events.
	private void monitorPlayback() {
		int token = ++generation;
		var engine = session.getEngine();
		if (engine == null) return;
		handler.postDelayed(new Runnable() {
			long previous = -1;
			int stalled;
			boolean retried;

			boolean current() {
				return generation == token && session != null && session.getEngine() == engine &&
						engine.getSource() != null && window != null && window.isShowing();
			}

			@Override
			public void run() {
				if (!current() || !session.isPlaying()) return;
				var source = engine.getSource();
				engine.getPosition().main().onSuccess(position -> {
					if (!current() || !session.isPlaying() || source != engine.getSource()) return;
					if (previous < 0 || Math.abs(position - previous) > 50) {
						if (previous >= 0 && retried) Log.i(TAG, "Playback moving after recovery");
						stalled = 0;
						retried = false;
					} else {
						stalled++;
					}
					previous = position;
					if (stalled < 2) {
						handler.postDelayed(this, 1000);
						return;
					}
					Log.i(TAG, retried ? "Still stalled; pausing media card" : "Stalled; cycling media session");
					session.onPause();
					if (retried) return;
					retried = true;
					stalled = 0;
					handler.postDelayed(() -> {
						if (!current() || source != engine.getSource() || session.getPlaybackState().getState() !=
								android.support.v4.media.session.PlaybackStateCompat.STATE_PAUSED) return;
						resumeWebView.run();
						session.onPlay();
						handler.postDelayed(this, 1500);
					}, 450);
				});
			}
		}, 500);
	}

	private void notifyPeer(int state) {
		try {
			if (peer != null) peer.send(Message.obtain(null, state));
		} catch (RemoteException ignored) {
		}
	}

	private void restore() {
		generation++;
		handler.removeCallbacksAndMessages(null);
		notifyPeer(2);
		if (original != null) {
			if (video.getParent() instanceof ViewGroup p) p.removeView(video);
			original.addView(video, Math.min(index, original.getChildCount()), params);
			original = null;
			params = null;
		}
		if (window != null) window.dismiss();
		window = null;
		if (display != null) display.release();
		display = null;
	}

	private void disconnect() {
		restore();
		if (surface != null) surface.release();
		surface = null;
		peer = null;
	}

	@Override
	public void onDestroy() {
		if (instance == this) instance = null;
		disconnect();
		super.onDestroy();
	}
}
