package me.aap.fermata.auto;

import com.google.android.apps.auto.sdk.CarActivity;

/** Internal projection destination for the AutoBox player. */
public class PlayerCarService extends CarService {
	@Override
	public Class<? extends CarActivity> getCarActivity() {
		return MainCarActivity.class;
	}
}
