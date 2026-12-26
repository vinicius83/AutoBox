package me.aap.fermata.auto;

import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;
import static android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
import static me.aap.utils.async.Completed.cancelled;
import static me.aap.utils.async.Completed.completedVoid;
import static me.aap.utils.function.ResultConsumer.Cancel.isCancellation;

import android.content.ComponentName;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.util.concurrent.TimeoutException;

import me.aap.fermata.FermataApplication;
import me.aap.fermata.R;
import me.aap.utils.async.FutureSupplier;
import me.aap.utils.async.Promise;
import me.aap.utils.log.Log;
import me.aap.utils.ui.activity.ActivityBase;
import me.aap.utils.ui.activity.ActivityDelegate;
import me.aap.utils.ui.activity.AppActivity;

public class ProjectionActivity extends ActivityBase {
	private static Promise<Intent> promise;
	private static boolean starting;
	private Promise<Intent> activeRequest;

	static FutureSupplier<Intent> start() {
		if (promise != null) promise.cancel();
		var p = promise = new Promise<>();
		var handler = FermataApplication.get().getHandler();
		var timeout = handler.schedule(() ->
				p.completeExceptionally(new TimeoutException("Screen sharing permission timed out")), 90000);
		p.onCompletion((result, error) -> {
			timeout.cancel();
			if (promise != p) return;
			promise = null;
			starting = false;
		});
		try {
			var app = FermataApplication.get();
			var intent = new Intent(app, ProjectionActivity.class);
			intent.setFlags(FLAG_ACTIVITY_NEW_TASK);
			app.startActivity(intent);
		} catch (Exception err) {
			Log.e(err, "Failed to start ProjectionActivity");
			p.completeExceptionally(err);
		}
		return p;
	}

	@Override
	protected void onDestroy() {
		super.onDestroy();
		if (activeRequest != null) activeRequest.cancel();
	}

	@Override
	protected void onStart() {
		super.onStart();
		if (starting) return;
		var p = promise;
		if (p == null) {
			finish();
			return;
		}
		starting = true;
		activeRequest = p;
		p.onCompletion((result, error) -> {
			if (error != null) FermataApplication.get().getHandler().post(() -> {
				if ((activeRequest == p) && !isFinishing()) finish();
			});
		});
		checkOverlayPermission().thenIgnoreResult(this::checkWriteSettingsPermission)
				.thenIgnoreResult(this::checkAccessibilityPermission)
				.thenIgnoreResult(this::requestRootPermission).main()
				.thenIgnoreResult(() -> {
					if (p.isDone()) return cancelled();
					return requestScreenCapturePermission();
				}).onCompletion((i, err) -> {
					if (promise != p) return;
					starting = false;
					if (err != null) {
						if (!isCancellation(err)) Log.i(err, "Screen capture request failed");
						p.completeExceptionally(err);
					} else if (i == null) {
						Log.i("Screen capture request rejected");
						p.cancel();
					} else {
						p.complete(i);
					}
					finish();
				});
	}

	private FutureSupplier<?> checkOverlayPermission() {
		if (activeRequest.isDone()) return cancelled();
		if (Settings.canDrawOverlays(this)) return completedVoid();
		Log.i("Requesting ACTION_MANAGE_OVERLAY_PERMISSION permission");
		return startActivityForResult(() -> new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
				Uri.parse("package:" + getPackageName())));
	}

	private FutureSupplier<?> checkWriteSettingsPermission() {
		if (activeRequest.isDone()) return cancelled();
		if (Settings.System.canWrite(this)) return completedVoid();
		Log.i("Requesting ACTION_MANAGE_WRITE_SETTINGS permission");
		return startActivityForResult(() -> new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
				Uri.parse("package:" + getPackageName())));
	}

	private FutureSupplier<?> checkAccessibilityPermission() {
		if (activeRequest.isDone()) return cancelled();
		if ((Build.VERSION.SDK_INT < Build.VERSION_CODES.O) || isAccessibilityEnabled())
			return completedVoid();
		Log.i("Requesting ACTION_ACCESSIBILITY_SETTINGS permission");
		// Settings returns when the user leaves the permission screen, even if
		// accessibility is unavailable (e.g. restricted settings) or declined.
		// Screen capture still works without touch forwarding.
		return startActivityForResult(() -> new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
				.onCompletion((result, err) -> {
					if (!isAccessibilityEnabled()) Log.i("Accessibility disabled; touch forwarding may be unavailable");
				});
	}

	private boolean isAccessibilityEnabled() {
		var cn = new ComponentName(this, AccessibilityEventDispatcherService.class);
		var enabledServices =
				Settings.Secure.getString(getContentResolver(), ENABLED_ACCESSIBILITY_SERVICES);
		if (enabledServices == null) return false;
		for (var c : enabledServices.split(":")) {
			var n = ComponentName.unflattenFromString(c);
			if ((n != null) && (n.equals(cn))) return true;
		}
		return false;
	}

	private FutureSupplier<?> requestRootPermission() {
		if (activeRequest.isDone()) return cancelled();
		return Su.get().onSuccess(su -> {
			EventDispatcher.useSu(su);
		});
	}

	private FutureSupplier<Intent> requestScreenCapturePermission() {
		Log.i("Requesting screen cast permission");
		var mm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
		return startActivityForResult(mm::createScreenCaptureIntent);
	}

	@Override
	protected FutureSupplier<? extends ActivityDelegate> createDelegate(AppActivity a) {
		return NO_DELEGATE;
	}
}
