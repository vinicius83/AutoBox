package me.aap.fermata.auto;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SearchView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.car.app.connection.CarConnection;

import org.json.JSONArray;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import me.aap.fermata.BuildConfig;
import me.aap.fermata.R;
import me.aap.fermata.autobox.AutoBoxSettings;

/** Phone-side settings and diagnostics for the AutoBox car launcher. */
public class AutoBoxActivity extends AppCompatActivity {
	private static final int BG = 0xff101722;
	private static final int CARD = 0xff1d2938;
	private static final int TEXT = 0xfff3f6fa;
	private static final int SUB = 0xffa8b9ca;
	private static final int ACCENT = 0xff55d6be;
	private static final String AA = "com.google.android.projection.gearhead";
	private static final String MAGISK = "com.topjohnwu.magisk";
	private final String[] tabs = {"Início", "Aplicativos", "Configurações", "Sobre"};
	private LinearLayout body;
	private LinearLayout nav;
	private ScrollView scroll;
	private TextView connectionLabel;
	private int selectedTab;
	private Integer connectionType;
	private String rootStatus = "Acesso root ainda não verificado.";
	private String updateStatus = "Confira as versões disponíveis no GitHub.";
	private boolean busyRoot;
	private boolean rootAuthorized;
	private boolean busyUpdate;

	@Override
	protected void onCreate(Bundle state) {
		super.onCreate(state);
		getWindow().setStatusBarColor(BG);
		getWindow().setNavigationBarColor(BG);
		selectedTab = state == null ? 0 : state.getInt("tab", 0);
		var root = column();
		root.setBackgroundColor(BG);
		var header = new LinearLayout(this);
		header.setGravity(Gravity.CENTER_VERTICAL);
		header.setPadding(dp(20), dp(18), dp(20), dp(10));
		var logo = new ImageView(this);
		logo.setImageResource(R.drawable.autobox_launcher);
		header.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));
		var titles = column();
		titles.setPadding(dp(12), 0, 0, 0);
		titles.addView(text("AutoBox", 26, TEXT, true));
		connectionLabel = text("Verificando conexão…", 13, SUB, false);
		titles.addView(connectionLabel);
		header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
		root.addView(header);

		scroll = new ScrollView(this);
		scroll.setFillViewport(true);
		body = column();
		body.setPadding(dp(18), dp(6), dp(18), dp(18));
		scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
		root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
		nav = new LinearLayout(this);
		nav.setPadding(dp(8), dp(6), dp(8), dp(8));
		root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
		setContentView(root);
		render();
		new CarConnection(this).getType().observe(this, type -> {
			connectionType = type;
			refreshConnectionLabel();
			if (selectedTab == 0) renderBody();
		});
	}

	@Override
	protected void onSaveInstanceState(Bundle state) {
		super.onSaveInstanceState(state);
		state.putInt("tab", selectedTab);
	}

	@Override
	protected void onResume() {
		super.onResume();
		if (body != null && (selectedTab == 0 || selectedTab == 2)) renderBody();
	}

	private void render() {
		refreshConnectionLabel();
		nav.removeAllViews();
		for (int i = 0; i < tabs.length; i++) {
			int index = i;
			var item = text(tabs[i], 11, i == selectedTab ? ACCENT : SUB, true);
			item.setGravity(Gravity.CENTER);
			item.setMinHeight(dp(48));
			if (i == selectedTab) item.setBackground(background(CARD, 13));
			item.setOnClickListener(v -> {
				selectedTab = index;
				render();
				scroll.scrollTo(0, 0);
			});
			nav.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
		}
		renderBody();
	}

	private void renderBody() {
		body.removeAllViews();
		switch (selectedTab) {
			case 1 -> renderApps();
			case 2 -> renderSettings();
			case 3 -> renderAbout();
			default -> renderHome();
		}
	}

	private void refreshConnectionLabel() {
		if (connectionLabel == null) return;
		boolean connected = connectionType != null &&
				connectionType == CarConnection.CONNECTION_TYPE_PROJECTION;
		connectionLabel.setText(connected ? "● Conectado à central" :
				connectionType == null ? "Verificando conexão…" : "○ Aguardando o carro");
		connectionLabel.setTextColor(connected ? ACCENT : SUB);
	}

	private void renderHome() {
		section("Seu AutoBox");
		var main = card();
		main.addView(text("Pronto para configurar", 22, TEXT, true));
		main.addView(text("Conecte o celular ao Android Auto e abra o AutoBox na central com o carro estacionado.",
				14, SUB, false));
		action(main, "Abrir Android Auto", this::openAndroidAuto);
		addCard(main);

		section("Verificação do aparelho");
		var system = card();
		String aaVersion = packageVersion(AA);
		status(system, "Android Auto", aaVersion == null ? "Não encontrado" : aaVersion, aaVersion != null && !aaVersion.contains("stub"));
		String magisk = packageVersion(MAGISK);
		status(system, "Magisk", magisk == null ? "App não identificado" : magisk, magisk != null);
		system.addView(text(rootStatus, 13, SUB, false));
		action(system, busyRoot ? "Verificando…" : "Verificar root, Zygisk e LSPosed", this::checkRoot);
		if (!rootAuthorized && !busyRoot) {
			system.addView(text("Ao verificar, toque em Permitir na solicitação do Magisk. Se o acesso for negado, abra Magisk → SuperUsuário, habilite AutoBox (se estiver listado), volte e verifique novamente.", 13, SUB, false));
			if (magisk != null) action(system, "Abrir Magisk", this::openMagisk);
		}
		addCard(system);

		section("Permissões");
		var perms = card();
		permission(perms, "Sobrepor outros apps", Settings.canDrawOverlays(this),
				Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true);
		permission(perms, "Modificar configurações", Settings.System.canWrite(this),
				Settings.ACTION_MANAGE_WRITE_SETTINGS, true);
		var services = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
		var service = new ComponentName(this, AccessibilityEventDispatcherService.class).flattenToString();
		permission(perms, "Controle por acessibilidade", services != null && services.contains(service),
				Settings.ACTION_ACCESSIBILITY_SETTINGS, false);
		addCard(perms);
	}

	private void renderApps() {
		section("Atalhos do carro");
		body.addView(text("Escolha o que aparece na central. Use as setas para ajustar a ordem.", 14, SUB, false));
		var add = card();
		action(add, "+ Adicionar aplicativo", this::chooseShortcut);
		addCard(add);
		var list = AutoBoxSettings.shortcuts(this);
		for (int i = 0; i < list.size(); i++) {
			int index = i;
			var shortcut = list.get(i);
			var row = card();
			var top = new LinearLayout(this);
			top.setGravity(Gravity.CENTER_VERTICAL);
			var icon = new ImageView(this);
			try {
				icon.setImageDrawable(shortcut.pkg() == null ? getDrawable(R.drawable.autobox_launcher) :
						getPackageManager().getApplicationIcon(shortcut.pkg()));
			} catch (PackageManager.NameNotFoundException ignored) {
				icon.setImageResource(R.drawable.autobox_launcher);
			}
			top.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
			var labels = column();
			labels.setPadding(dp(10), 0, dp(4), 0);
			labels.addView(text(shortcut.label(this), 17, TEXT, true));
			labels.addView(text(shortcut.pkg() == null || shortcut.player() ? "Integrado ao AutoBox" :
					packageVersion(shortcut.pkg()) == null ? "Não instalado" : "Instalado", 12, SUB, false));
			top.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
			var toggle = new SwitchCompat(this);
			toggle.setContentDescription(shortcut.label(this));
			toggle.setChecked(AutoBoxSettings.enabled(this, shortcut.id()));
			toggle.setOnCheckedChangeListener((view, value) -> {
				if (!AutoBoxSettings.setEnabled(this, shortcut.id(), value)) {
					Toast.makeText(this, "Mantenha pelo menos um atalho ativo.", Toast.LENGTH_SHORT).show();
					toggle.setChecked(true);
				}
			});
			top.addView(toggle);
			row.addView(top);
			var order = new LinearLayout(this);
			order.setGravity(Gravity.END);
			if (shortcut.custom()) action(order, "Remover", () -> {
				AutoBoxSettings.removeShortcut(this, shortcut);
				renderBody();
			});
			reorderButton(order, "↑", i > 0, () -> move(index, -1));
			reorderButton(order, "↓", i + 1 < list.size(), () -> move(index, 1));
			row.addView(order);
			addCard(row);
		}
		var reset = card();
		action(reset, "Restaurar atalhos padrão", () -> new AlertDialog.Builder(this)
				.setTitle("Restaurar atalhos?")
				.setMessage("Isso remove os atalhos adicionados e restaura a ordem e a visibilidade padrão.")
				.setNegativeButton("Cancelar", null)
				.setPositiveButton("Restaurar", (dialog, which) -> {
					AutoBoxSettings.resetShortcuts(this);
					renderBody();
				}).show());
		addCard(reset);
	}

	private record AppChoice(String pkg, String name) {
		@Override
		public String toString() {
			return name + "\n" + pkg;
		}
	}

	private void chooseShortcut() {
		var pm = getPackageManager();
		var seen = new HashSet<String>();
		seen.add(getPackageName());
		for (var shortcut : AutoBoxSettings.shortcuts(this)) {
			if (shortcut.pkg() != null) seen.add(shortcut.pkg());
		}
		var apps = new ArrayList<AppChoice>();
		var intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
		for (var info : pm.queryIntentActivities(intent, 0)) {
			String pkg = info.activityInfo.packageName;
			if (seen.add(pkg)) apps.add(new AppChoice(pkg, info.loadLabel(pm).toString()));
		}
		apps.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
		if (apps.isEmpty()) {
			Toast.makeText(this, "Nenhum aplicativo novo disponível.", Toast.LENGTH_SHORT).show();
			return;
		}
		var panel = column();
		var search = new SearchView(this);
		search.setIconifiedByDefault(false);
		search.setQueryHint("Buscar aplicativo");
		panel.addView(search);
		var list = new ListView(this);
		var adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>(apps));
		list.setAdapter(adapter);
		panel.addView(list, new LinearLayout.LayoutParams(-1, dp(320)));
		var dialog = new AlertDialog.Builder(this).setTitle("Adicionar aplicativo")
				.setView(panel).setNegativeButton("Cancelar", null).create();
		search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
			@Override
			public boolean onQueryTextSubmit(String query) {
				search.clearFocus();
				return true;
			}

			@Override
			public boolean onQueryTextChange(String query) {
				String filter = query.toLowerCase(Locale.ROOT);
				adapter.clear();
				for (var app : apps) {
					if (app.toString().toLowerCase(Locale.ROOT).contains(filter)) adapter.add(app);
				}
				return true;
			}
		});
		list.setOnItemClickListener((parent, view, position, id) -> {
			var app = adapter.getItem(position);
			if (app != null && AutoBoxSettings.addShortcut(this, app.pkg(), app.name())) {
				dialog.dismiss();
				renderBody();
				scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
				Toast.makeText(this, "Atalho adicionado.", Toast.LENGTH_SHORT).show();
			} else {
				Toast.makeText(this, "Não foi possível adicionar este aplicativo.", Toast.LENGTH_SHORT).show();
			}
		});
		dialog.show();
		search.clearFocus();
	}

	private void renderSettings() {
		var p = AutoBoxSettings.prefs(this);
		section("Tela da central");
		var appearance = card();
		choice(appearance, "Colunas máximas", new String[]{"1 coluna", "2 colunas", "Automático (até 3)"},
				Math.max(0, Math.min(2, p.getInt(AutoBoxSettings.COLUMNS, 3) - 1)),
				i -> p.edit().putInt(AutoBoxSettings.COLUMNS, i + 1).apply());
		toggle(appearance, "Tema claro da central", AutoBoxSettings.LIGHT_THEME, false);
		toggle(appearance, "Atalhos compactos", AutoBoxSettings.COMPACT, false);
		var shortcuts = AutoBoxSettings.enabledShortcuts(this);
		var names = new ArrayList<String>();
		var ids = new ArrayList<String>();
		names.add("Mostrar menu"); ids.add("menu");
		for (var shortcut : shortcuts) { names.add(shortcut.label(this)); ids.add(shortcut.id()); }
		int start = Math.max(0, ids.indexOf(p.getString(AutoBoxSettings.START_APP, "menu")));
		choice(appearance, "Ao abrir o AutoBox", names.toArray(new String[0]), start,
				i -> p.edit().putString(AutoBoxSettings.START_APP, ids.get(i)).apply());
		addCard(appearance);

		section("Player e YouTube");
		var video = card();
		toggle(video, "Controles ocultos ao iniciar", AutoBoxSettings.CONTROLS_HIDDEN, true);
		toggle(video, "Manter controles até o próximo toque", AutoBoxSettings.CONTROLS_MANUAL, true);
		toggle(video, "Preferir maior qualidade no YouTube", AutoBoxSettings.YOUTUBE_QUALITY, false);
		toggle(video, "Retomar vídeo do YouTube", AutoBoxSettings.YOUTUBE_RESUME, true);
		addCard(video);

		section("Espelhamento");
		var mirror = card();
		String[] modes = {"auto", "landscape", "portrait"};
		int selected = List.of(modes).indexOf(p.getString(AutoBoxSettings.MIRROR_ORIENTATION, "auto"));
		choice(mirror, "Orientação do celular", new String[]{"Automática", "Paisagem", "Retrato"},
				Math.max(0, selected), i -> p.edit().putString(AutoBoxSettings.MIRROR_ORIENTATION, modes[i]).apply());
		toggle(mirror, "Reduzir brilho do celular", AutoBoxSettings.MIRROR_DIM, true);
		action(mirror, "Permissões de espelhamento", () -> {
			selectedTab = 0;
			render();
			scroll.scrollTo(0, body.getHeight());
		});
		addCard(mirror);
		body.addView(text("As alterações são aplicadas ao reabrir a tela ou ao iniciar a próxima sessão de espelhamento.",
				13, SUB, false));
	}

	private void renderAbout() {
		section("AutoBox " + BuildConfig.VERSION_NAME);
		var about = card();
		about.addView(text("Central de mídia para Android Auto", 19, TEXT, true));
		about.addView(text("Projeto de código aberto baseado no Fermata, distribuído sob a GPL v3.",
				14, SUB, false));
		about.addView(text(updateStatus, 14, SUB, false));
		action(about, busyUpdate ? "Verificando…" : "Verificar atualizações", this::checkUpdate);
		action(about, "Ver versões no GitHub", () -> openUrl("https://github.com/vinicius83/AutoBox/releases"));
		action(about, "Código-fonte e licença", () -> openUrl("https://github.com/vinicius83/AutoBox"));
		addCard(about);
	}

	private void checkRoot() {
		if (busyRoot) return;
		busyRoot = true;
		rootStatus = "Aguardando acesso de superusuário. Se o Magisk solicitar, toque em Permitir.";
		renderBody();
		new Thread(() -> {
			String result;
			boolean authorized = false;
			Process process = null;
			try {
				process = new ProcessBuilder("su", "-c",
						"id; magisk -v; magisk --sqlite \"SELECT value FROM settings WHERE key='zygisk';\"; ps -A | grep -Ei '[l]spd|[l]sposed'")
						.redirectErrorStream(true).start();
				if (!process.waitFor(45, TimeUnit.SECONDS)) {
					process.destroy();
					result = "Tempo de autorização esgotado. Verifique o Magisk e tente novamente.";
				} else {
					String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
					authorized = output.contains("uid=0");
					result = authorized ?
							"Root autorizado\nZygisk: " + (output.contains("value=1") ? "habilitado" : "não confirmado")
							+ "\nLSPosed: " + (output.toLowerCase().contains("lspd") || output.toLowerCase().contains("lsposed") ? "processo detectado" : "não confirmado")
							: "O Magisk não concedeu acesso root ao AutoBox.";
				}
			} catch (Exception ignored) {
				result = "Acesso root indisponível para o AutoBox.";
			} finally {
				if (process != null && process.isAlive()) process.destroy();
			}
			String status = result;
			boolean granted = authorized;
			runOnUiThread(() -> {
				rootStatus = status;
				rootAuthorized = granted;
				busyRoot = false;
				if (!isDestroyed() && selectedTab == 0) renderBody();
			});
		}, "autobox-root-check").start();
	}

	private void openMagisk() {
		Intent intent = getPackageManager().getLaunchIntentForPackage(MAGISK);
		if (intent != null) startActivity(intent);
		else Toast.makeText(this, "Abra o gerenciador Magisk pelo menu do celular.", Toast.LENGTH_LONG).show();
	}

	private void checkUpdate() {
		if (busyUpdate) return;
		busyUpdate = true;
		updateStatus = "Consultando as releases…";
		renderBody();
		new Thread(() -> {
			String result;
			HttpURLConnection connection = null;
			try {
				connection = (HttpURLConnection) new URL("https://api.github.com/repos/vinicius83/AutoBox/releases?per_page=1").openConnection();
				connection.setConnectTimeout(8000);
				connection.setReadTimeout(8000);
				connection.setRequestProperty("Accept", "application/vnd.github+json");
				try (var input = connection.getInputStream()) {
					var releases = new JSONArray(new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
					String tag = releases.length() == 0 ? "" : releases.getJSONObject(0).getString("tag_name");
					result = tag.isEmpty() ? "Nenhuma versão publicada." :
							tag.replaceFirst("^v", "").equals(BuildConfig.VERSION_NAME) ? "Você tem a versão publicada mais recente." :
									"Versão publicada: " + tag + ". Confira as releases.";
				}
			} catch (Exception ignored) {
				result = "Não foi possível consultar o GitHub.";
			} finally {
				if (connection != null) connection.disconnect();
			}
			String status = result;
			runOnUiThread(() -> { updateStatus = status; busyUpdate = false; if (selectedTab == 3) renderBody(); });
		}, "autobox-update-check").start();
	}

	private void openAndroidAuto() {
		try { startActivity(new Intent("com.google.android.projection.gearhead.SETTINGS").setPackage(AA)); }
		catch (Exception ignored) { openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, AA); }
	}

	private void openSettings(String action, String pkg) {
		try {
			Intent intent = new Intent(action);
			if (pkg != null) intent.setData(Uri.parse("package:" + pkg));
			startActivity(intent);
		} catch (Exception ignored) { Toast.makeText(this, "Abra a opção nas configurações do Android.", Toast.LENGTH_SHORT).show(); }
	}

	private void openUrl(String url) {
		try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
		catch (Exception ignored) { Toast.makeText(this, "Navegador indisponível.", Toast.LENGTH_SHORT).show(); }
	}

	private String packageVersion(String pkg) {
		try { return getPackageManager().getPackageInfo(pkg, 0).versionName; }
		catch (PackageManager.NameNotFoundException ignored) { return null; }
	}

	private void move(int index, int direction) {
		int position = scroll.getScrollY();
		AutoBoxSettings.move(this, index, direction);
		renderBody();
		scroll.post(() -> scroll.scrollTo(0, position));
	}

	private void permission(LinearLayout card, String label, boolean allowed, String action, boolean packageUri) {
		status(card, label, allowed ? "Concedida" : "Pendente", allowed);
		if (!allowed) action(card, "Configurar", () -> openSettings(action, packageUri ? getPackageName() : null));
	}

	private void status(LinearLayout parent, String label, String value, boolean ok) {
		var row = new LinearLayout(this);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(0, dp(8), 0, dp(8));
		row.addView(text(label, 15, TEXT, false), new LinearLayout.LayoutParams(0, -2, 1));
		row.addView(text(value, 13, ok ? ACCENT : SUB, false));
		parent.addView(row);
	}

	private void toggle(LinearLayout parent, String label, String key, boolean defaultValue) {
		var row = new LinearLayout(this);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(0, dp(9), 0, dp(9));
		row.addView(text(label, 15, TEXT, false), new LinearLayout.LayoutParams(0, -2, 1));
		var view = new SwitchCompat(this);
		view.setContentDescription(label);
		view.setChecked(AutoBoxSettings.prefs(this).getBoolean(key, defaultValue));
		view.setOnCheckedChangeListener((button, checked) -> AutoBoxSettings.prefs(this).edit().putBoolean(key, checked).apply());
		row.addView(view);
		parent.addView(row);
	}

	private void choice(LinearLayout parent, String label, String[] values, int selected, Consumer<Integer> callback) {
		var item = text(label + "\n" + values[selected], 15, TEXT, false);
		item.setPadding(0, dp(11), 0, dp(11));
		item.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(label)
				.setSingleChoiceItems(values, selected, (dialog, which) -> {
					callback.accept(which); dialog.dismiss(); renderBody();
				}).setNegativeButton("Cancelar", null).show());
		parent.addView(item);
	}

	private void reorderButton(LinearLayout row, String label, boolean enabled, Runnable run) {
		var button = text(label, 23, enabled ? ACCENT : SUB, true);
		button.setGravity(Gravity.CENTER);
		button.setEnabled(enabled);
		button.setContentDescription("Mover " + (label.equals("↑") ? "para cima" : "para baixo"));
		button.setOnClickListener(v -> run.run());
		row.addView(button, new LinearLayout.LayoutParams(dp(48), dp(42)));
	}

	private void action(LinearLayout parent, String label, Runnable run) {
		var button = text(label, 14, ACCENT, true);
		button.setGravity(Gravity.CENTER_VERTICAL);
		button.setMinHeight(dp(48));
		button.setOnClickListener(v -> run.run());
		parent.addView(button);
	}

	private void section(String value) {
		var heading = text(value, 19, TEXT, true);
		heading.setPadding(0, dp(14), 0, dp(8));
		body.addView(heading);
	}

	private LinearLayout column() {
		var layout = new LinearLayout(this);
		layout.setOrientation(LinearLayout.VERTICAL);
		return layout;
	}

	private LinearLayout card() {
		var layout = column();
		layout.setBackground(background(CARD, 16));
		layout.setPadding(dp(15), dp(13), dp(15), dp(13));
		return layout;
	}

	private void addCard(LinearLayout layout) {
		var lp = new LinearLayout.LayoutParams(-1, -2);
		lp.setMargins(0, 0, 0, dp(9));
		body.addView(layout, lp);
	}

	private GradientDrawable background(int color, int radius) {
		var drawable = new GradientDrawable();
		drawable.setColor(color);
		drawable.setCornerRadius(dp(radius));
		return drawable;
	}

	private TextView text(String label, int size, int color, boolean bold) {
		var view = new TextView(this);
		view.setText(label);
		view.setTextSize(size);
		view.setTextColor(color);
		if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
		return view;
	}

	private int dp(int value) {
		return Math.round(value * getResources().getDisplayMetrics().density);
	}
}
