package me.aap.fermata.auto;

import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Handler;
import android.os.Looper;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

final class PcKeyboard {
	private volatile LocalServerSocket server;
	private volatile boolean closed;

	PcKeyboard(MainCarActivity activity) {
		new Thread(() -> listen(activity), "AutoBox keyboard").start();
	}

	private void listen(MainCarActivity activity) {
		try {
			server = new LocalServerSocket("autobox.keyboard");
			while (!closed) {
				try (LocalSocket client = server.accept()) {
					// Only accept the Android shell (adbd) on the device.
					if (client.getPeerCredentials().getUid() != 2000) continue;
					client.setSoTimeout(2000);
					DataInputStream input = new DataInputStream(client.getInputStream());
					int size = input.readUnsignedShort();
					if (size > 4096) continue;
					byte[] bytes = new byte[size];
					input.readFully(bytes);
					FutureTask<Boolean> apply = new FutureTask<>(() -> !closed &&
							activity.setTextInput(new String(bytes, StandardCharsets.UTF_8)));
					new Handler(Looper.getMainLooper()).post(apply);
					try {
						client.getOutputStream().write(apply.get(2, TimeUnit.SECONDS) ? 1 : 0);
					} finally {
						apply.cancel(false);
					}
				} catch (Exception e) {
					if (!closed) android.util.Log.w("AutoBoxKeyboard", e.getClass().getSimpleName());
				}
			}
		} catch (IOException e) {
			android.util.Log.w("AutoBoxKeyboard", "Keyboard unavailable");
		} finally {
			close();
		}
	}

	void close() {
		closed = true;
		try {
			if (server != null) server.close();
		} catch (IOException ignored) {
		}
	}
}
