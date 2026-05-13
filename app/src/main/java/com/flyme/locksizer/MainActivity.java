package com.flyme.locksizer;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private SeekBar alphaSlider;
    private TextView alphaValueView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = SettingsStore.prefs(this);
        SettingsStore.prepareRemoteSync(this);
        setContentView(R.layout.activity_main);

        alphaSlider = findViewById(R.id.alpha_slider);
        alphaValueView = findViewById(R.id.alpha_value);

        int initialAlpha = SettingsStore.readClockAlphaPercent(prefs);
        renderAlpha(initialAlpha);
        alphaSlider.setProgress(initialAlpha);

        alphaSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                renderAlpha(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                persistAlpha(seekBar.getProgress());
            }
        });
    }

    private void renderAlpha(int alphaPercent) {
        int normalized = SettingsStore.normalizeClockAlphaPercent(alphaPercent);
        alphaValueView.setText(getString(R.string.alpha_value_format, normalized));
    }

    private void persistAlpha(int alphaPercent) {
        int normalized = SettingsStore.normalizeClockAlphaPercent(alphaPercent);
        if (prefs != null) {
            prefs.edit().putInt(SettingsStore.KEY_CLOCK_ALPHA_PERCENT, normalized).apply();
        }
        SettingsStore.notifyChanged(this);
        Toast.makeText(
                this,
                R.string.saved_message,
                Toast.LENGTH_SHORT).show();
    }
}
