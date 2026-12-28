package me.aap.fermata.addon.web;

import static me.aap.utils.ui.activity.ActivityListener.FRAGMENT_CONTENT_CHANGED;

import android.graphics.Bitmap;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;

import androidx.annotation.NonNull;
import androidx.webkit.WebResourceErrorCompat;
import androidx.webkit.WebViewClientCompat;
import androidx.webkit.WebViewFeature;

import me.aap.fermata.addon.web.yt.YoutubeFragment;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.utils.async.Completed;
import me.aap.utils.async.FutureSupplier;
import me.aap.utils.async.Promise;
import me.aap.utils.function.BooleanConsumer;
import me.aap.utils.log.Log;

/**
 * @author Andrey Pavlenko
 */
public class FermataWebClient extends WebViewClientCompat {
	BooleanConsumer loading;

	@Override
	public void onPageStarted(WebView view, String url, Bitmap favicon) {
		if (me.aap.fermata.BuildConfig.DASHBOARD_PROBE && url != null) {
			String host = android.net.Uri.parse(url).getHost();
			if (host != null && (host.endsWith(".youtube.com") || host.endsWith(".netflix.com")))
				android.util.Log.i("AutoBoxNav", "Loading " + host + " visible=" + view.isShown());
		}
		if (loading != null) {
			loading.accept(true);
		} else {
			MainActivityDelegate.getActivityDelegate(view.getContext())
					.onSuccess(a -> a.setContentLoading(new Promise<>()));
		}
		super.onPageStarted(view, url, favicon);
	}

	@Override
	public void onPageFinished(WebView view, String url) {
		FermataWebView v = (FermataWebView) view;
		FutureSupplier<MainActivityDelegate> f =
				MainActivityDelegate.getActivityDelegate(v.getContext());
		f.onSuccess(a -> a.setContentLoading(Completed.completedVoid()));

		if (loading != null) {
			loading.accept(false);
			loading = null;
		}

		super.onPageFinished(view, url);
		((FermataWebView) view).hideKeyboard();
		v.pageLoaded(url);
		if ("www.netflix.com".equals(android.net.Uri.parse(url).getHost()) &&
				url.startsWith("https://")) checkPlaybackSupport(view);
		f.onSuccess(a -> a.fireBroadcastEvent(FRAGMENT_CONTENT_CHANGED));
	}

	private void checkPlaybackSupport(WebView view) {
		view.evaluateJavascript("""
				(() => {
				  if (window.__autoBoxProbe) return false;
				  const video = 'video/mp4; codecs="avc1.42E01E"';
				  const audio = 'audio/mp4; codecs="mp4a.40.2"';
				  const result = window.__autoBoxProbe = {
				    secure: isSecureContext,
				    h264: !!window.MediaSource?.isTypeSupported(video),
				    aac: !!window.MediaSource?.isTypeSupported(audio),
				    eme: !!navigator.requestMediaKeySystemAccess,
				    phase: 'checking'
				  };
				  (async () => {
				    try {
				      if (!result.eme) return;
				      result.phase = 'access';
				      const access = await navigator.requestMediaKeySystemAccess('com.widevine.alpha', [{
				        initDataTypes: ['cenc'],
				        videoCapabilities: [{contentType: video}],
				        audioCapabilities: [{contentType: audio}]
				      }]);
				      result.phase = 'createMediaKeys';
				      await access.createMediaKeys();
				      result.phase = 'ready';
				    } catch (err) {
				      result.error = err.name;
				    } finally {
				      result.done = true;
				    }
				  })();
				  return true;
				})()
				""", started -> {
			if ("true".equals(started)) readPlaybackSupport(view, 10);
		});
	}

	private void readPlaybackSupport(WebView view, int attempts) {
		view.postDelayed(() -> view.evaluateJavascript("""
				(() => {
				  const r = window.__autoBoxProbe;
				  if (!r) return null;
				  if (!r.done) return false;
				  return {secure: !!r.secure, h264: !!r.h264, aac: !!r.aac, eme: !!r.eme,
				    phase: ['checking','access','createMediaKeys','ready'].includes(r.phase) ? r.phase : 'unknown',
				    error: ['NotSupportedError','SecurityError','NotAllowedError','InvalidStateError'].includes(r.error)
				      ? r.error : (r.error ? 'other' : 'none')};
				})()
				""", result -> {
			if ("false".equals(result) && attempts > 1) readPlaybackSupport(view, attempts - 1);
			else if (result != null && !"null".equals(result))
				android.util.Log.i("AutoBoxProbe", "false".equals(result) ? "timeout" : result);
		}), 500);
	}

	@Override
	public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
		super.doUpdateVisitedHistory(view, url, isReload);
		((FermataWebView) view).urlChanged(url);
	}

	@Override
	public boolean shouldOverrideUrlLoading(@NonNull WebView view,
																					@NonNull WebResourceRequest request) {
		if (isYoutubeUri(request.getUrl())) {
			try {
				MainActivityDelegate a =
						MainActivityDelegate.getActivityDelegate(view.getContext()).peek();
				if (a == null) return false;
				if (!(a.showFragment(me.aap.fermata.R.id.youtube_fragment) instanceof YoutubeFragment f))
					return false;
				f.loadUrl(request.getUrl().toString());
				return true;
			} catch (IllegalArgumentException ex) {
				Log.d(ex);
			}
		}

		return false;
	}

	public static boolean isYoutubeUri(Uri uri) {
		String host = uri.getHost();
		return ((host != null) && ((host.endsWith("youtube.com") && !host.endsWith("tv.youtube.com")) ||
				host.equals("youtu.be")));
	}

	@Override
	public void onReceivedError(@NonNull WebView view, @NonNull WebResourceRequest request,
															@NonNull WebResourceErrorCompat error) {
		if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_RESOURCE_ERROR_GET_DESCRIPTION)) {
			Log.e("Web error received: " + error.getDescription());
		} else {
			Log.e("Web error received");
		}

		super.onReceivedError(view, request, error);
	}
}
