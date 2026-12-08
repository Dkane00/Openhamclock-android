package io.github.dkane00.openhamclock;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** Server address, screen options, start-at-boot and page size. Works with touch and a TV remote. */
public class SettingsActivity extends Activity {

    private Prefs prefs;
    private EditText urlField;
    private CheckBox keepOnBox;
    private CheckBox fullscreenBox;
    private CheckBox bootBox;
    private SeekBar zoomBar;
    private TextView zoomLabel;

    static String versionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        prefs = new Prefs(this);

        urlField = findViewById(R.id.url_field);
        keepOnBox = findViewById(R.id.keep_on_box);
        fullscreenBox = findViewById(R.id.fullscreen_box);
        bootBox = findViewById(R.id.boot_box);
        zoomBar = findViewById(R.id.zoom_bar);
        zoomLabel = findViewById(R.id.zoom_label);

        urlField.setText(prefs.url());
        keepOnBox.setChecked(prefs.keepScreenOn());
        fullscreenBox.setChecked(prefs.fullscreen());
        bootBox.setChecked(prefs.startAtBoot());

        // SeekBar runs 0..N in steps; each step is ZOOM_STEP percent above ZOOM_MIN.
        zoomBar.setMax((Prefs.ZOOM_MAX - Prefs.ZOOM_MIN) / Prefs.ZOOM_STEP);
        zoomBar.setKeyProgressIncrement(1);
        zoomBar.setProgress((prefs.zoom() - Prefs.ZOOM_MIN) / Prefs.ZOOM_STEP);
        updateZoomLabel();
        zoomBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                updateZoomLabel();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });

        Button usePublic = findViewById(R.id.use_public_button);
        usePublic.setOnClickListener(v -> urlField.setText(R.string.default_server_url));

        findViewById(R.id.save_button).setOnClickListener(v -> save());
        findViewById(R.id.cancel_button).setOnClickListener(v -> finish());

        int wv = MainActivity.webViewMajorVersion(this);
        TextView footer = findViewById(R.id.footer);
        footer.setText(getString(R.string.settings_footer, versionName(this),
                wv > 0 ? String.valueOf(wv) : "?"));

        findViewById(R.id.save_button).requestFocus();
    }

    private int selectedZoom() {
        return Prefs.ZOOM_MIN + zoomBar.getProgress() * Prefs.ZOOM_STEP;
    }

    private void updateZoomLabel() {
        zoomLabel.setText(getString(R.string.settings_page_zoom, selectedZoom()));
    }

    private void save() {
        String url = urlField.getText().toString().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            if (url.contains(".") && !url.contains(" ")) {
                url = "https://" + url; // Someone typed just "my-server.example"
            } else {
                Toast.makeText(this, R.string.settings_bad_url, Toast.LENGTH_LONG).show();
                urlField.requestFocus();
                return;
            }
        }
        boolean boot = bootBox.isChecked();
        prefs.save(url, keepOnBox.isChecked(), fullscreenBox.isChecked(), boot, selectedZoom());

        if (boot && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(this)) {
            // Android 10+ only lets an app open itself at boot if it may display over other apps.
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            try {
                Toast.makeText(this, R.string.settings_overlay_needed, Toast.LENGTH_LONG).show();
                startActivity(i);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, R.string.settings_overlay_unavailable, Toast.LENGTH_LONG).show();
            }
        }
        finish();
    }
}
