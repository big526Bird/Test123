package com.myapp.messages;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final String DEFAULT_HOME = "https://www.google.com";
    private static final int PICK_ICON = 42;
    private static final String ICON_FILE = "custom_icon.png";

    private SharedPreferences prefs;
    private ImageView iconPreview; // preview inside the settings box while it's open

    private final List<WebView> tabs = new ArrayList<>();
    private WebView current;

    private EditText address;
    private ProgressBar progress;
    private FrameLayout container;
    private Button tabsButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);

        address = findViewById(R.id.address);
        progress = findViewById(R.id.progress);
        container = findViewById(R.id.container);
        tabsButton = findViewById(R.id.tabs);

        address.setOnEditorActionListener((v, actionId, event) -> {
            load(address.getText().toString());
            hideKeyboard();
            return true;
        });

        findViewById(R.id.back).setOnClickListener(v -> {
            if (current.canGoBack()) current.goBack();
        });
        findViewById(R.id.forward).setOnClickListener(v -> {
            if (current.canGoForward()) current.goForward();
        });
        findViewById(R.id.home).setOnClickListener(v -> current.loadUrl(homeUrl()));
        findViewById(R.id.refresh).setOnClickListener(v -> current.reload());
        tabsButton.setOnClickListener(v -> showTabs());
        findViewById(R.id.settings).setOnClickListener(v -> showSettings());

        String start = linkFrom(getIntent());
        newTab(start != null ? start : homeUrl());
    }

    // A link tapped in another app opens here in a new tab
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String url = linkFrom(intent);
        if (url != null) newTab(url);
    }

    private String linkFrom(Intent intent) {
        if (intent == null) return null;
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            return intent.getData().toString();
        }
        if (Intent.ACTION_WEB_SEARCH.equals(intent.getAction())) {
            String q = intent.getStringExtra(android.app.SearchManager.QUERY);
            if (q != null && !q.trim().isEmpty()) {
                return "https://www.google.com/search?q=" + URLEncoder.encode(q.trim(), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    // ---------- Tabs ----------

    private void newTab(String url) {
        WebView w = createWebView();
        tabs.add(w);
        switchTo(w);
        w.loadUrl(url);
    }

    private void switchTo(WebView w) {
        container.removeAllViews();
        container.addView(w, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        current = w;
        address.setText(w.getUrl() == null ? "" : w.getUrl());
        progress.setVisibility(View.GONE);
        updateTabCount();
    }

    private void closeTab(WebView w) {
        int index = tabs.indexOf(w);
        tabs.remove(w);
        container.removeView(w);
        w.destroy();
        if (tabs.isEmpty()) {
            newTab(homeUrl());
        } else if (w == current) {
            switchTo(tabs.get(Math.max(0, index - 1)));
        } else {
            updateTabCount();
        }
    }

    private void updateTabCount() {
        tabsButton.setText(String.valueOf(tabs.size()));
    }

    private void showTabs() {
        String[] titles = new String[tabs.size()];
        for (int i = 0; i < tabs.size(); i++) {
            WebView w = tabs.get(i);
            String t = w.getTitle();
            if (t == null || t.isEmpty()) t = w.getUrl() == null ? "New tab" : w.getUrl();
            titles[i] = (w == current ? "● " : "    ") + t;
        }
        new AlertDialog.Builder(this)
                .setTitle("Tabs")
                .setItems(titles, (d, which) -> switchTo(tabs.get(which)))
                .setPositiveButton("New tab", (d, which) -> newTab(homeUrl()))
                .setNegativeButton("Close this tab", (d, which) -> closeTab(current))
                .show();
    }

    // ---------- Settings ----------

    private String homeUrl() {
        return prefs.getString("home", DEFAULT_HOME);
    }

    private File iconFile() {
        return new File(getFilesDir(), ICON_FILE);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);

        TextView nameLabel = new TextView(this);
        nameLabel.setText("Shortcut name");
        box.addView(nameLabel);
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setText(prefs.getString("name", IconChoices.NAMES[0]));
        box.addView(name);

        TextView iconLabel = new TextView(this);
        iconLabel.setText("Shortcut icon");
        iconLabel.setPadding(0, dp(12), 0, dp(4));
        box.addView(iconLabel);
        iconPreview = new ImageView(this);
        iconPreview.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(64)));
        iconPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (iconFile().exists()) {
            iconPreview.setImageBitmap(BitmapFactory.decodeFile(iconFile().getAbsolutePath()));
        } else {
            iconPreview.setImageResource(R.mipmap.ic_launcher);
        }
        box.addView(iconPreview);
        Button pick = new Button(this);
        pick.setText("Choose picture");
        pick.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i, "Choose icon picture"), PICK_ICON);
        });
        box.addView(pick);

        Button switchIcon = new Button(this);
        switchIcon.setText("Change app icon");
        switchIcon.setOnClickListener(v -> showIconChoices());
        box.addView(switchIcon);

        Button makeDefault = new Button(this);
        makeDefault.setText("Make default browser");
        makeDefault.setOnClickListener(v -> askToBeDefault());
        box.addView(makeDefault);

        TextView homeLabel = new TextView(this);
        homeLabel.setText("Home page");
        homeLabel.setPadding(0, dp(12), 0, 0);
        box.addView(homeLabel);
        EditText home = new EditText(this);
        home.setSingleLine(true);
        home.setInputType(EditorInfo.TYPE_TEXT_VARIATION_URI);
        home.setText(homeUrl());
        box.addView(home);

        new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setView(box)
                .setPositiveButton("Add to home screen", (d, w) -> {
                    save(name, home);
                    addShortcut();
                })
                .setNeutralButton("Save", (d, w) -> save(name, home))
                .setOnDismissListener(d -> iconPreview = null)
                .show();
    }

    // ---------- Real app icon (switches which launcher entry is turned on) ----------

    private void showIconChoices() {
        int currentChoice = Math.min(prefs.getInt("iconChoice", 0), IconChoices.NAMES.length - 1);
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return IconChoices.NAMES.length; }
            @Override public Object getItem(int i) { return IconChoices.NAMES[i]; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View convertView, ViewGroup parent) {
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setPadding(dp(20), dp(10), dp(20), dp(10));
                ImageView img = new ImageView(MainActivity.this);
                img.setImageResource(IconChoices.ICONS[i]);
                row.addView(img, new LinearLayout.LayoutParams(dp(48), dp(48)));
                TextView label = new TextView(MainActivity.this);
                label.setText((i == currentChoice ? "✓ " : "") + IconChoices.NAMES[i]);
                label.setTextSize(17);
                label.setPadding(dp(16), 0, 0, 0);
                row.addView(label);
                return row;
            }
        };
        new AlertDialog.Builder(this)
                .setTitle("Choose app icon")
                .setAdapter(adapter, (d, which) -> applyIconChoice(which))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void applyIconChoice(int which) {
        PackageManager pm = getPackageManager();
        // Turn the new one on first so there's never a moment with no icon
        pm.setComponentEnabledSetting(choiceComponent(which),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        for (int i = 0; i < IconChoices.NAMES.length; i++) {
            if (i == which) continue;
            pm.setComponentEnabledSetting(choiceComponent(i),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
        prefs.edit().putInt("iconChoice", which).putString("name", IconChoices.NAMES[which]).apply();
        Toast.makeText(this, "Changed to " + IconChoices.NAMES[which]
                + ". It may take a few seconds to show on your home screen.", Toast.LENGTH_LONG).show();
    }

    private ComponentName choiceComponent(int i) {
        return new ComponentName(getPackageName(), "com.myapp.messages.Choice" + i);
    }

    private void askToBeDefault() {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager rm = getSystemService(android.app.role.RoleManager.class);
            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER)) {
                if (rm.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)) {
                    Toast.makeText(this, "Already your default browser", Toast.LENGTH_SHORT).show();
                } else {
                    startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER), 43);
                }
                return;
            }
        }
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        } catch (Exception e) {
            Toast.makeText(this, "Open phone Settings → Apps → Default apps → Browser app", Toast.LENGTH_LONG).show();
        }
    }

    private void save(EditText name, EditText home) {
        String n = name.getText().toString().trim();
        String h = home.getText().toString().trim();
        if (!h.isEmpty() && !h.contains("://")) h = "https://" + h;
        prefs.edit()
                .putString("name", n.isEmpty() ? IconChoices.NAMES[0] : n)
                .putString("home", h.isEmpty() ? DEFAULT_HOME : h)
                .apply();
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
    }

    private void addShortcut() {
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(this, "Your home screen doesn't support this", Toast.LENGTH_LONG).show();
            return;
        }
        Icon icon = iconFile().exists()
                ? Icon.createWithBitmap(BitmapFactory.decodeFile(iconFile().getAbsolutePath()))
                : Icon.createWithResource(this, R.mipmap.ic_launcher);
        Intent open = new Intent(Intent.ACTION_MAIN, null, this, MainActivity.class);
        String name = prefs.getString("name", IconChoices.NAMES[0]);
        // A new id each time, so a changed name/icon makes a fresh shortcut
        ShortcutInfo info = new ShortcutInfo.Builder(this, "custom-" + System.currentTimeMillis())
                .setShortLabel(name)
                .setLongLabel(name)
                .setIcon(icon)
                .setIntent(open)
                .build();
        sm.requestPinShortcut(info, null);
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_ICON || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Bitmap square = loadSquare(data.getData(), 256);
            try (FileOutputStream out = new FileOutputStream(iconFile())) {
                square.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            if (iconPreview != null) iconPreview.setImageBitmap(square);
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't use that picture", Toast.LENGTH_SHORT).show();
        }
    }

    /** Loads a picture, crops it to a centered square and shrinks it to size x size. */
    private Bitmap loadSquare(Uri uri, int size) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        while (Math.min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap full;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            full = BitmapFactory.decodeStream(in, null, opts);
        }
        if (full == null) throw new Exception("decode failed");
        int side = Math.min(full.getWidth(), full.getHeight());
        Bitmap cropped = Bitmap.createBitmap(full,
                (full.getWidth() - side) / 2, (full.getHeight() - side) / 2, side, side);
        return Bitmap.createScaledBitmap(cropped, size, size, true);
    }

    // ---------- Web views ----------

    @SuppressLint("SetJavaScriptEnabled")
    private WebView createWebView() {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);

        // Dark mode for websites: use the site's own dark theme if it has one,
        // otherwise let the browser darken it automatically
        w.setBackgroundColor(0xFF121212);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            s.setAlgorithmicDarkeningAllowed(true);
        } else if (android.os.Build.VERSION.SDK_INT >= 29) {
            s.setForceDark(WebSettings.FORCE_DARK_ON);
        }

        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) return false;
                // Links like tel:, mailto:, intent: open in the right app
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (view == current && !address.hasFocus()) address.setText(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (view == current && !address.hasFocus()) address.setText(url);
            }
        });

        w.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (view != current) return;
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress < 100 ? View.VISIBLE : View.GONE);
            }
        });

        // Downloads get handed to the phone's normal download handling
        w.setDownloadListener((url, userAgent, contentDisposition, mimeType, length) -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception ignored) { }
        });

        return w;
    }

    private void load(String input) {
        String text = input.trim();
        if (text.isEmpty()) return;
        String url;
        boolean looksLikeUrl = !text.contains(" ")
                && (text.startsWith("http://") || text.startsWith("https://") || text.contains("."));
        if (looksLikeUrl) {
            url = text.contains("://") ? text : "https://" + text;
        } else {
            url = "https://www.google.com/search?q=" + URLEncoder.encode(text, StandardCharsets.UTF_8);
        }
        current.loadUrl(url);
        current.requestFocus();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(address.getWindowToken(), 0);
        address.clearFocus();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (current != null && current.canGoBack()) {
            current.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        for (WebView w : tabs) w.destroy();
        super.onDestroy();
    }
}
