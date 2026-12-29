package me.aap.fermata.addon.web;

import static android.content.res.Configuration.UI_MODE_NIGHT_MASK;
import static android.content.res.Configuration.UI_MODE_NIGHT_YES;
import static android.os.Build.VERSION;
import static android.os.Build.VERSION_CODES;
import static android.view.MotionEvent.ACTION_UP;
import static androidx.webkit.WebViewFeature.ALGORITHMIC_DARKENING;
import static androidx.webkit.WebViewFeature.FORCE_DARK;
import static androidx.webkit.WebViewFeature.FORCE_DARK_STRATEGY;
import static java.util.Objects.requireNonNull;
import static me.aap.fermata.addon.web.FermataJsInterface.JS_EDIT;
import static me.aap.fermata.addon.web.FermataJsInterface.JS_EVENT;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.text.Editable;
import android.util.AttributeSet;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.aap.fermata.BuildConfig;
import me.aap.fermata.ui.activity.FermataActivity;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.fermata.ui.activity.MainActivityListener;
import me.aap.utils.async.FutureSupplier;
import me.aap.utils.log.Log;
import me.aap.utils.pref.PreferenceStore;
import me.aap.utils.text.SharedTextBuilder;
import me.aap.utils.ui.UiUtils;
import me.aap.utils.ui.fragment.ActivityFragment;
import me.aap.utils.ui.view.TextChangedListener;
import me.aap.utils.ui.view.ToolBarView;

/**
 * @author Andrey Pavlenko
 */
public class FermataWebView extends WebView
		implements TextChangedListener, TextView.OnEditorActionListener, PreferenceStore.Listener,
		MainActivityListener {
	private final boolean isCar;
	private WebBrowserAddon addon;
	private FermataWebClient webClient;
	private FermataChromeClient chrome;
	private boolean keyNavigation;
	private int inputSession;
	private boolean positioningInput;
	private float originalTranslationY;
	private final Runnable checkKeyboard = this::checkKeyboardVisibility;

	public FermataWebView(Context context) {
		this(context, null);
	}

	public FermataWebView(Context context, AttributeSet attrs) {
		super(context, attrs);
		isCar = BuildConfig.AUTO && MainActivityDelegate.get(context).isCarActivityNotMirror();
	}

	public FermataWebView(Context context, AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);
		isCar = BuildConfig.AUTO && MainActivityDelegate.get(context).isCarActivityNotMirror();
	}

	@SuppressLint("SetJavaScriptEnabled")
	public void init(WebBrowserAddon addon, FermataWebClient webClient,
									 FermataChromeClient chromeClient) {
		this.addon = addon;
		this.webClient = webClient;
		setWebViewClient(webClient);
		setWebChromeClient(chromeClient);
		WebSettings s = getSettings();
		s.setSupportZoom(true);
		s.setBuiltInZoomControls(true);
		s.setDisplayZoomControls(false);
		s.setDatabaseEnabled(true);
		s.setDomStorageEnabled(true);
		s.setAllowFileAccess(true);
		s.setLoadWithOverviewMode(true);
		s.setJavaScriptEnabled(true);
		s.setMediaPlaybackRequiresUserGesture(false);
		s.setJavaScriptCanOpenWindowsAutomatically(true);

		addJavascriptInterface(createJsInterface(), FermataJsInterface.NAME);
		CookieManager.getInstance().setAcceptThirdPartyCookies(this, true);

		addon.getPreferenceStore().addBroadcastListener(this);
		getActivity().onSuccess(a -> a.addBroadcastListener(this));

		setDesktopMode(addon, false);
		setForceDark(addon, false);
	}

	@Override
	protected void onWindowVisibilityChanged(int visibility) {
		if (!BuildConfig.AUTO) super.onWindowVisibilityChanged(visibility);
		else if (visibility != View.GONE) super.onWindowVisibilityChanged(View.VISIBLE);
	}

	@Override
	public void onPreferenceChanged(PreferenceStore store, List<PreferenceStore.Pref<?>> prefs) {
		WebBrowserAddon a = getAddon();
		if (a == null) return;

		if (prefs.contains(a.getDesktopVersionPref())) {
			setDesktopMode(a, true);
		} else if (prefs.contains(a.getUserAgentPref())) {
			UserAgent.ua = null;
			setDesktopMode(a, true);
		} else if (prefs.contains(a.getUserAgentDesktopPref())) {
			UserAgent.uaDesktop = null;
			setDesktopMode(a, true);
		} else if (prefs.contains(a.getForceDarkPref())) {
			setForceDark(addon, true);
		}
	}

	@Override
	public void onActivityEvent(MainActivityDelegate a, long e) {
		if (handleActivityDestroyEvent(a, e)) {
			getAddon().getPreferenceStore().removeBroadcastListener(this);
		}
	}

	@Override
	protected void onConfigurationChanged(Configuration newConfig) {
		super.onConfigurationChanged(newConfig);
		FermataChromeClient c = getWebChromeClient();
		if ((c != null) && c.isFullScreen()) getActivity().onSuccess(a -> c.setFullScreen(a, true));
	}

	private void setDesktopMode(WebBrowserAddon a, boolean reload) {
		if (getClass() != FermataWebView.class) return;

		WebSettings s = getSettings();
		boolean v = a.getPreferenceStore().getBooleanPref(a.getDesktopVersionPref());
		String ua = v ? UserAgent.getUaDesktop(s, a) : UserAgent.getUa(s, a);
		s.setUseWideViewPort(v);
		s.setLoadWithOverviewMode(v);

		try {
			Log.d("Setting User-Agent to " + ua);
			s.setUserAgentString(ua);
		} catch (Exception ex) {
			Log.e(ex, "Invalid User-Agent: ", ua);
			String msg = ex.getLocalizedMessage();
			if (msg == null) msg = "Invalid User-Agent: " + ua;
			UiUtils.showAlert(getContext(), msg);
		}

		if (reload) reload();
	}

	@SuppressWarnings("deprecation")
	private void setForceDark(WebBrowserAddon a, boolean reload) {
		if ((VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) &&
				(WebViewFeature.isFeatureSupported(ALGORITHMIC_DARKENING))) {
			boolean dark = a.isForceDark() || (isDarkPhoneTheme() && a.isAutoDark());
			WebSettingsCompat.setAlgorithmicDarkeningAllowed(getSettings(), dark);
			if (reload) reload();
		} else if (WebViewFeature.isFeatureSupported(FORCE_DARK)) {
			int force;
			int strategy;
			if (a.isForceDark() || (isDarkPhoneTheme() && a.isAutoDark())) {
				force = WebSettingsCompat.FORCE_DARK_ON;
				strategy = WebSettingsCompat.DARK_STRATEGY_PREFER_WEB_THEME_OVER_USER_AGENT_DARKENING;
			} else {
				force = WebSettingsCompat.FORCE_DARK_OFF;
				strategy = WebSettingsCompat.DARK_STRATEGY_WEB_THEME_DARKENING_ONLY;
			}
			WebSettingsCompat.setForceDark(getSettings(), force);
			if (WebViewFeature.isFeatureSupported(FORCE_DARK_STRATEGY))
				WebSettingsCompat.setForceDarkStrategy(getSettings(), strategy);
			if (reload) reload();
		}
	}

	private boolean isDarkPhoneTheme() {
		int mode = getResources().getConfiguration().uiMode;
		return (mode & UI_MODE_NIGHT_MASK) == UI_MODE_NIGHT_YES;
	}

	protected FermataJsInterface createJsInterface() {
		return new FermataJsInterface(this);
	}

	protected boolean isCar() {
		return BuildConfig.AUTO && isCar;
	}

	public WebBrowserAddon getAddon() {
		return addon;
	}

	@NonNull
	@Override
	public FermataWebClient getWebViewClient() {
		return webClient;
	}

	public void setWebChromeClient(FermataChromeClient chrome) {
		this.chrome = chrome;
		super.setWebChromeClient(chrome);
	}

	@Nullable
	@Override
	public FermataChromeClient getWebChromeClient() {
		return chrome;
	}

	protected void urlChanged(String url) {
	}

	protected void pageLoaded(String uri) {
		CookieManager.getInstance().flush();
		addFocusHighlight();
		if (isCar() && uri != null && uri.startsWith("https://www.disneyplus.com/")) {
			enableDisneyProfileScroll();
		}
		getAddon().setLastUrl(uri);
		getActivity().onSuccess(a -> {
			ActivityFragment f = a.getActiveFragment();
			if (f == null) return;

			ToolBarView.Mediator m = f.getToolBarMediator();

			if (m instanceof WebToolBarMediator wm) {
				ToolBarView tb = a.getToolBar();
				wm.setAddress(tb, uri);
				wm.setButtonsVisibility(tb, canGoBack(), canGoForward());
			}
		});
	}

	@Override
	public boolean dispatchKeyEvent(KeyEvent event) {
		if ((event.getAction() == KeyEvent.ACTION_DOWN) && isNavigationKey(event.getKeyCode())) {
			onKeyNavigation();
		}
		return super.dispatchKeyEvent(event);
	}

	private void enableDisneyProfileScroll() {
		evaluateJavascript("""
				(() => {
				  if (location.hostname !== 'www.disneyplus.com' || window.__autoBoxProfileScroll) return;
				  window.__autoBoxProfileScroll = true;
				  // The profile panel is rendered on demand, independently of the page scroll.
				  function fitPanel(node) {
				    for (let el = node; el && el !== document.body; el = el.parentElement) {
				      const rect = el.getBoundingClientRect();
				      if (!rect.width || rect.width > innerWidth * 0.8) return;
				      if (!/editar perfis|edit profiles/i.test(el.textContent) ||
				          !/ajuda|help|sair|log out/i.test(el.textContent)) continue;
				      const height = Math.floor((visualViewport?.height ?? innerHeight) - rect.top - 4);
				      if (height < 60 || (rect.height <= height && el.scrollHeight <= el.clientHeight)) continue;
				      el.style.setProperty('box-sizing', 'border-box', 'important');
				      el.style.setProperty('max-height', height + 'px', 'important');
				      el.style.setProperty('min-height', '0', 'important');
				      el.style.setProperty('overflow-y', 'auto', 'important');
				      el.style.setProperty('overscroll-behavior-y', 'contain', 'important');
				      return;
				    }
				  }
				  function findPanel() {
				    for (const el of document.querySelectorAll('a,button,[role="menuitem"],li,span')) {
				      if (/^(editar perfis|edit profiles)$/i.test(el.textContent.trim()) && el.offsetWidth) {
				        fitPanel(el);
				        break;
				      }
				    }
				  }
				  document.addEventListener('click', () => setTimeout(findPanel, 250), true);
				  document.addEventListener('pointerdown', e => fitPanel(e.target), true);
				  window.addEventListener('resize', findPanel);
				})()
				""", null);
	}

	@Override
	public boolean dispatchGenericMotionEvent(MotionEvent event) {
		// Some rotary controllers turn as scroll events rather than keys
		if ((event.getAction() == MotionEvent.ACTION_SCROLL) &&
				event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
			onKeyNavigation();
		}
		return super.dispatchGenericMotionEvent(event);
	}

	private static boolean isNavigationKey(int code) {
		return switch (code) {
			case KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
					KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_TAB,
					KeyEvent.KEYCODE_NAVIGATE_NEXT, KeyEvent.KEYCODE_NAVIGATE_PREVIOUS -> true;
			default -> false;
		};
	}

	// The highlight is for key navigation (D-pad, rotary controller): add it on the first such input.
	// It then stays for this view's lifetime, as the same controller keeps being used.
	private void onKeyNavigation() {
		if (keyNavigation) return;
		keyNavigation = true;
		addFocusHighlight();
	}

	protected void addFocusHighlight() {
		if (!keyNavigation) return;
		evaluateJavascript("""
				(function() {
				  if (document.getElementById('fermata-focus')) return;
				  var style = document.createElement('style');
				  style.id = 'fermata-focus';
				  style.textContent = ':focus-visible {outline: 2px solid blue !important; border-radius: 5px;}';
				  (document.head || document.documentElement).appendChild(style);
				})()""", null);
	}

	protected boolean requestFullScreen() {
		return false;
	}

	@SuppressLint("ClickableViewAccessibility")
	@Override
	public boolean onTouchEvent(MotionEvent event) {
		if (isCar()) {
			if (event.getAction() == ACTION_UP) checkTextInput();
		}
		return super.onTouchEvent(event);
	}

	private void checkTextInput() {
		if (!BuildConfig.AUTO || isKeyboardActive()) return;

		evaluateJavascript(String.format("""
				setTimeout(() => {
				  const field = document.activeElement;
				  const editable = field instanceof HTMLInputElement || field instanceof HTMLTextAreaElement;
				  if (!editable && !field?.isContentEditable) return;
				  window.__autoBoxField = field;
				  window.__autoBoxDigits = null;
				  if (field instanceof HTMLInputElement &&
				      /(^|[.])(disneyplus|mydisney|disney)[.]com$/.test(location.hostname)) {
				    const candidates = root => [...root.querySelectorAll('input')].filter(box =>
				        box.getClientRects().length && !box.disabled && !box.readOnly &&
				        ['text','tel','number','password'].includes(box.type));
				    const findBoxes = anchor => {
				      for (let parent = anchor?.parentElement; parent; parent = parent.parentElement) {
				        const boxes = candidates(parent);
				        if (boxes.length >= 4) return boxes;
				      }
				      return [];
				    };
				    const boxes = findBoxes(field);
				    if (boxes.length >= 4 && boxes.length <= 8 && boxes.includes(field) &&
				        (boxes.length === 6 || boxes.every(box => box.maxLength === 1)) &&
				        boxes.every(box => /^[0-9]?$/.test(box.value))) {
				      // The car keyboard edits a single buffer, even when a middle box was tapped.
				      const buffer = boxes.map(box => box.value).join('');
				      window.__autoBoxDigits = {findBoxes, boxes, previous: buffer};
				      %s(%d, buffer);
				      return;
				    }
				  }
				  %s(%d, editable ? field.value : field.innerText);
				}, 500);
				""", JS_EVENT, JS_EDIT, JS_EVENT, JS_EDIT), null);
	}

	private void setTextInput(CharSequence text) {
		if (!BuildConfig.AUTO) return;

		evaluateJavascript(String.format("""
				((value) => {
				  const group = window.__autoBoxDigits;
				  if (group) {
				    const count = group.boxes.length;
				    const digits = value.replace(/[^0-9]/g, '').slice(0, count);
				    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
				    const current = () => {
				      if (group.boxes.some(box => !box.isConnected)) {
				        const boxes = group.findBoxes(document.activeElement);
				        if (boxes.length !== count) return [];
				        group.boxes = boxes;
				      }
				      return group.boxes;
				    };
				    // Clear the suffix backwards before inserting, so delete never retypes a prefix.
				    const write = (i, digit) => {
				      const box = current()[i];
				      if (!box || box.value === digit) return;
				      box.focus();
				      setter.call(box, digit);
				      box.dispatchEvent(new InputEvent('input', {
				        bubbles: true, composed: true, data: digit || null,
				        inputType: digit ? 'insertText' : 'deleteContentBackward'
				      }));
				    };
				    for (let i = count - 1; i >= digits.length; i--) write(i, '');
				    for (let i = 0; i < digits.length; i++) {
				      if (digits[i] !== group.previous[i]) write(i, digits[i]);
				    }
				    group.previous = digits;
				    const next = current()[Math.min(digits.length, count - 1)];
				    if (next) {
				      window.__autoBoxField = next;
				      if (digits.length < count) next.focus();
				    }
				    return;
				  }
				  const field = window.__autoBoxField || document.activeElement;
				  if (!field?.isConnected) return;
				  if (field.isContentEditable) {
				    field.innerText = value;
				  } else {
				    if (field.disabled || field.readOnly) return;
				    const proto = field instanceof HTMLTextAreaElement
				      ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
				    if (!(field instanceof HTMLInputElement || field instanceof HTMLTextAreaElement)) return;
				    if (field.value === value) return;
				    // Use the native setter so controlled forms detect the input event.
				    Object.getOwnPropertyDescriptor(proto, 'value').set.call(field, value);
				  }
				  field.dispatchEvent(new InputEvent('input', {
				    bubbles: true, composed: true, inputType: 'insertReplacementText', data: value
				  }));
				  field.dispatchEvent(new Event('change', { bubbles: true }));
				})(%s);
				""", org.json.JSONObject.quote(text.toString())), null);
	}
	protected void submitForm() {
		if (!BuildConfig.AUTO) return;
		loadUrl("""
				javascript:
				var ae = window.__autoBoxField || document.activeElement;
				if (ae.form != null) {
				  if (ae.form.requestSubmit) ae.form.requestSubmit(); else ae.form.submit();
				} else {
				  var e = new KeyboardEvent('keydown',
				  { code: 'Enter', key: 'Enter', keyCode: 13, view: window, bubbles: true });
				  ae.dispatchEvent(e);
				  e = new KeyboardEvent('keyup',
				  { code: 'Enter', key: 'Enter', keyCode: 13, view: window, bubbles: true });
				  ae.dispatchEvent(e);
				}""");
	}

	public void showKeyboard(String text) {
		if (!BuildConfig.AUTO) return;

		getActivity().onSuccess(a -> {
			EditText et = a.getAppActivity().startInput(this);
			if (et == null) return;

			if (text != null) {
				et.removeTextChangedListener(this);
				et.setText(text);
				et.setSelection(et.getText().length());
				et.addTextChangedListener(this);
			}

			et.setOnEditorActionListener(this);
			if (isCar()) {
				resetInputPosition();
				originalTranslationY = getTranslationY();
				positioningInput = true;
				positionInput();
				int session = inputSession;
				postDelayed(() -> {
					if (positioningInput && session == inputSession) positionInput();
				}, 350);
				postDelayed(checkKeyboard, 500);
			}
		});
	}

	private void positionInput() {
		int session = ++inputSession;
		evaluateJavascript("""
				(() => {
				  const field = window.__autoBoxField;
				  if (!field?.isConnected) return 0;
				  const viewport = window.visualViewport;
				  const height = viewport?.height || innerHeight;
				  const top = () => field.getBoundingClientRect().top - (viewport?.offsetTop || 0);
				  const margin = Math.min(10, height * 0.04);
				  if (top() < 0 || top() > margin) {
				    field.scrollIntoView({block:'start', inline:'nearest', behavior:'instant'});
				    if (top() < margin) window.scrollBy({top:top() - margin, behavior:'instant'});
				  }
				  return Math.max(0, (top() - margin) / height);
				})()
				""", result -> {
			if (session != inputSession || result == null || "null".equals(result)) return;
			// Fixed dialogs and short pages may have no remaining scroll range.
			float shift = Math.min(1f, Float.parseFloat(result)) * getHeight();
			setTranslationY(originalTranslationY - shift);
		});
	}

	private void checkKeyboardVisibility() {
		if (!isKeyboardActive()) {
			resetInputPosition();
			return;
		}
		// The car host can dismiss the keyboard without an editor action.
		postDelayed(checkKeyboard, 250);
	}

	private void resetInputPosition() {
		if (!positioningInput) return;
		positioningInput = false;
		inputSession++;
		removeCallbacks(checkKeyboard);
		setTranslationY(originalTranslationY);
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldW, int oldH) {
		super.onSizeChanged(w, h, oldW, oldH);
		if (positioningInput && h > 0) positionInput();
	}

	@Override
	protected void onDetachedFromWindow() {
		resetInputPosition();
		super.onDetachedFromWindow();
	}

	public void hideKeyboard() {
		if (!BuildConfig.AUTO) return;
		resetInputPosition();
		getActivity().onSuccess(a -> a.getAppActivity().stopInput());
	}

	private boolean isKeyboardActive() {
		if (!BuildConfig.AUTO) return false;

		FermataActivity a = getActivity().map(MainActivityDelegate::getAppActivity).peek();
		return (a != null) && a.isInputActive();
	}

	@Override
	public void afterTextChanged(Editable s) {
		if (BuildConfig.AUTO) setTextInput(s);
	}

	@Override
	public boolean onEditorAction(TextView v, int actionId, @Nullable KeyEvent event) {
		if (!BuildConfig.AUTO) return false;

		switch (actionId) {
			case EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEARCH, EditorInfo.IME_ACTION_SEND,
					EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_DONE -> {
				submitForm();
				hideKeyboard();
			}
		}

		return false;
	}

	@Override
	public boolean onInterceptTouchEvent(MotionEvent ev) {
		FermataChromeClient chrome = getWebChromeClient();

		if ((chrome != null) && chrome.isFullScreen()) {
			chrome.onTouchEvent(this, ev);
		} else if (BuildConfig.AUTO) {
			FermataActivity a = getActivity().map(MainActivityDelegate::getAppActivity).peek();

			if ((a != null) && a.isInputActive()) {
				resetInputPosition();
				a.stopInput();
				return true;
			}
		}

		return super.onInterceptTouchEvent(ev);
	}

	private FutureSupplier<MainActivityDelegate> getActivity() {
		return MainActivityDelegate.getActivityDelegate(getContext());
	}

	static final class UserAgent {
		private static final Pattern pattern =
				Pattern.compile(".+ AppleWebKit/(\\S+) .+ Chrome/(\\S+) .+");
		static String ua;
		static String uaDesktop;

		static String getUa(WebSettings s, WebBrowserAddon a) {
			if (ua != null) return ua;

			String ua = s.getUserAgentString();
			Matcher m = pattern.matcher(ua);

			if (m.matches()) {
				String av;
				if (VERSION.SDK_INT >= VERSION_CODES.R) av = VERSION.RELEASE_OR_CODENAME;
				else av = VERSION.RELEASE;
				String wv = m.group(1);
				String cv = m.group(2);
				UserAgent.ua = a.getUserAgent().replace("{ANDROID_VERSION}", av)
						.replace("{WEBKIT_VERSION}", requireNonNull(wv))
						.replace("{CHROME_VERSION}", requireNonNull(cv));
				UserAgent.ua = normalize(UserAgent.ua);
				if (UserAgent.ua.isEmpty()) UserAgent.ua = ua;
			} else {
				Log.w("User-Agent does not match the pattern ", pattern, ": " + ua);
				UserAgent.ua = ua;
			}

			return UserAgent.ua;
		}

		static String getUaDesktop(WebSettings s, WebBrowserAddon a) {
			if (uaDesktop != null) return uaDesktop;

			String ua = s.getUserAgentString();
			Matcher m = pattern.matcher(ua);

			if (m.matches()) {
				String wv = m.group(1);
				String cv = m.group(2);
				uaDesktop = a.getUserAgentDesktop().replace("{WEBKIT_VERSION}", requireNonNull(wv))
						.replace("{CHROME_VERSION}", requireNonNull(cv));
			} else {
				Log.w("User-Agent does not match the pattern ", pattern, ": " + ua);
				int i1 = ua.indexOf('(') + 1;
				int i2 = ua.indexOf(')', i1);
				uaDesktop = ua.substring(0, i1) + "X11; Linux x86_64" +
						ua.substring(i2).replace(" Mobile ", " ").replaceFirst(" Version/\\d+\\.\\d+ ", " ");
			}

			return uaDesktop = normalize(uaDesktop);
		}

		private static String normalize(String ua) {
			try (SharedTextBuilder b = SharedTextBuilder.get()) {
				int cut = 0;
				boolean changed = false;

				for (int i = 0, n = ua.length(); i < n; i++) {
					char c = ua.charAt(i);

					if (c <= ' ') {
						if ((b.length() == 0) || (ua.charAt(i - 1) == ' ')) {
							changed = true;
							continue;
						} else if (c != ' ') {
							b.append(' ');
							changed = true;
							continue;
						}
					}

					b.append(c);
				}

				for (int i = b.length() - 1; i >= 0; i--) {
					if (b.charAt(i) == ' ') cut++;
					else break;
				}

				if (cut != 0) {
					changed = true;
					b.setLength(b.length() - cut);
				}

				return changed ? b.toString() : ua;
			}
		}
	}
}
