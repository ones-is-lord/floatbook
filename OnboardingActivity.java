package com.buddyapps.floatbook;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * First-install walkthrough. Every permission lives on one page; statuses refresh on resume.
 */
public class OnboardingActivity extends Activity {
    private static final int REQ_FONT = 6301;

    private FrameLayout rootFrame;
    private LinearLayout content;
    private TextView progressTv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(NotebookTheme.BLACK_PAGE);
        w.setNavigationBarColor(NotebookTheme.BLACK_PAGE);

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        setContentView(rootFrame);
        buildShell();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void buildShell() {
        int accent = NotebookTheme.getAccentColor(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(NotebookTheme.BLACK_PAGE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(NotebookTheme.dp(this, 18), NotebookTheme.dp(this, 18),
                NotebookTheme.dp(this, 18), NotebookTheme.dp(this, 12));
        header.setBackgroundColor(NotebookTheme.SURFACE);

        TextView title = new TextView(this);
        title.setText("FLOATBOOK");
        title.setTextColor(NotebookTheme.INK_WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setLetterSpacing(0.08f);
        header.addView(title);

        TextView sub = new TextView(this);
        sub.setText("First-run setup — inverted notebook, floating bubble, keyboard & system paste");
        sub.setTextColor(NotebookTheme.INK_SECONDARY);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setPadding(0, NotebookTheme.dp(this, 4), 0, 0);
        header.addView(sub);

        progressTv = new TextView(this);
        progressTv.setTextColor(accent);
        progressTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        progressTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        progressTv.setPadding(0, NotebookTheme.dp(this, 10), 0, 0);
        header.addView(progressTv);

        root.addView(header);
        root.addView(NotebookTheme.makeDivider(this, accent),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, NotebookTheme.dp(this, 1.5f)));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(new RuledPaperDrawable(this, false, true, 30f, 24f));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(NotebookTheme.dp(this, 30), NotebookTheme.dp(this, 12),
                NotebookTheme.dp(this, 14), NotebookTheme.dp(this, 24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView done = NotebookTheme.makeChipButton(this, "ENTER FLOATBOOK →",
                NotebookTheme.BLACK_PAGE, accent, accent);
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        done.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 14),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 14));
        done.setOnClickListener(v -> finishOnboarding());
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setBackgroundColor(NotebookTheme.SURFACE);
        footer.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 14));
        footer.addView(done, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(footer);

        rootFrame.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private boolean notifOk() {
        if (Build.VERSION.SDK_INT < 33) return true;
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean overlayOk() {
        return Settings.canDrawOverlays(this);
    }

    private boolean a11yOk() {
        return FloatBookAccessibilityService.isRunning();
    }

    private boolean imeOk() {
        String id = getPackageName() + "/" + FloatBookImeService.class.getName();
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_INPUT_METHODS);
            return enabled != null && enabled.contains(id);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean storageOk() {
        return SafStorageManager.hasValidSafFolder(this);
    }

    private boolean batteryOk() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private void render() {
        if (content == null) return;
        int accent = NotebookTheme.getAccentColor(this);
        content.removeAllViews();

        int total = 7;
        int ready = 0;
        if (notifOk()) ready++;
        if (overlayOk()) ready++;
        if (a11yOk()) ready++;
        if (imeOk()) ready++;
        if (storageOk()) ready++;
        if (batteryOk()) ready++;
        ready++; // font is always chosen
        progressTv.setText("STEP " + ready + " / " + total + " READY");

        addHeading("1 · FLOATING BUBBLE", "Draw over other apps", overlayOk());
        addRow("Display Over Other Apps",
                overlayOk() ? "Granted — bubble & edge tab can appear over any app"
                        : "Required for the floating bubble and accessibility-style edge tab",
                overlayOk() ? "GRANTED" : "ALLOW",
                overlayOk() ? NotebookTheme.ACCENT_GREEN : accent,
                () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));

        addHeading("2 · DIRECT PASTE", "Accessibility service", a11yOk());
        addRow("FloatBook Accessibility Paste",
                a11yOk() ? "Active — one-tap paste into any text field"
                        : "Optional but recommended: lets PASTE OUT fill the field you were in",
                a11yOk() ? "ACTIVE" : "ENABLE",
                a11yOk() ? NotebookTheme.ACCENT_GREEN : accent,
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        addRow("Blocked by “Restricted setting”?",
                "Android hides Accessibility for sideloaded apps. Tap APP INFO, open the ⋮ menu, "
                        + "choose “Allow restricted settings”, then enable the service again.",
                "APP INFO", NotebookTheme.ACCENT_AMBER,
                () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()))));

        addHeading("3 · KEYBOARD", "FloatBook clipboard keyboard", imeOk());
        addRow("Enable FloatBook Pad Keyboard",
                imeOk() ? "Enabled — switch to it with the 🌐 key"
                        : "Turn it on in the keyboard list, then pick it with the globe key",
                "KEYBOARDS", accent,
                () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        addRow("Switch Keyboard Now", "Opens the system input-method picker",
                "PICK", NotebookTheme.INK_WHITE,
                () -> {
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showInputMethodPicker();
                });

        addHeading("4 · STORAGE FOLDER", "txt · md · json · pdf", storageOk());
        addRow("Create / Link FloatBook Folder",
                storageOk() ? "Linked: " + SafStorageManager.getSafSummary(this)
                        + " — exports also land in Downloads/FloatBook"
                        : "Pick a folder (e.g. Documents). FloatBook creates a folder your file manager "
                        + "can open and share notes from",
                storageOk() ? "CHANGE" : "CHOOSE",
                storageOk() ? NotebookTheme.ACCENT_GREEN : accent,
                () -> startActivity(new Intent(this, SafPickerActivity.class)));
        addRow("Export formats",
                "Exports write " + ExportManager.enabledList(this) + ". You can change these in SETUP.",
                "FINE", NotebookTheme.INK_MUTED, () -> { });

        addHeading("5 · FONT", "Notebook hand-writing", false);
        addFontChips();
        addRow("Add a font from storage", "Pick any .ttf or .otf file — it becomes the notebook font",
                "+ FONT", accent, this::pickFont);

        addHeading("6 · BACKGROUND", "Keep drafts alive cheaply", batteryOk());
        addRow("Ignore Battery Optimization",
                batteryOk() ? "Exempt — open pages survive long sessions and reboots"
                        : "Optional: stops Android killing open draft pages in the background",
                batteryOk() ? "EXEMPT" : "EXEMPT",
                batteryOk() ? NotebookTheme.ACCENT_GREEN : accent,
                () -> {
                    try {
                        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                    }
                });

        addHeading("7 · NOTIFICATIONS", "Floating service status", notifOk());
        addRow("Allow Notifications",
                notifOk() ? "Granted" : "Keeps the floating bubble service running quietly",
                notifOk() ? "GRANTED" : "ALLOW",
                notifOk() ? NotebookTheme.ACCENT_GREEN : accent,
                () -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 6101);
                    }
                });

        addHeading("OPTIONAL · SHIZUKU", "Deep system API & dev console", ShizukuBridge.isReady());
        addRow("Connect Shizuku",
                ShizukuBridge.getStatusText() + " — read logcat, run shell commands, background clipboard",
                ShizukuBridge.isReady() ? "CONNECTED" : "CONNECT",
                ShizukuBridge.isReady() ? NotebookTheme.ACCENT_GREEN : accent,
                () -> {
                    if (ShizukuBridge.isShizukuRunning()) {
                        ShizukuBridge.requestPermission(this);
                    } else {
                        Toast.makeText(this, "Install/start Shizuku first — it is optional",
                                Toast.LENGTH_LONG).show();
                    }
                });

        TextView note = new TextView(this);
        note.setText("Everything above can be changed later in the SETUP tab. "
                + "FloatBook keeps drafts in SQLite, so open pages return after a restart.");
        note.setTextColor(NotebookTheme.INK_MUTED);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setPadding(0, NotebookTheme.dp(this, 14), 0, 0);
        content.addView(note);
    }

    private void addHeading(String label, String hint, boolean done) {
        int accent = NotebookTheme.getAccentColor(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, NotebookTheme.dp(this, 14), 0, NotebookTheme.dp(this, 5));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(done ? NotebookTheme.ACCENT_GREEN : accent);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView h = new TextView(this);
        h.setText(hint);
        h.setTextColor(NotebookTheme.INK_MUTED);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        h.setTypeface(Typeface.MONOSPACE);
        row.addView(h);
        content.addView(row);
    }

    private void addRow(String title, String subtitle, String btnLabel, int btnColor, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(NotebookTheme.dp(this, 11), NotebookTheme.dp(this, 9),
                NotebookTheme.dp(this, 9), NotebookTheme.dp(this, 9));
        card.setBackground(NotebookTheme.box(this,
                NotebookTheme.withAlpha(NotebookTheme.SURFACE, 240),
                NotebookTheme.BORDER_SUBTLE, 1, 8));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(NotebookTheme.INK_WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(t);
        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(NotebookTheme.INK_SECONDARY);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        s.setPadding(0, NotebookTheme.dp(this, 2), 0, 0);
        col.addView(s);
        card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = NotebookTheme.makeChipButton(this, btnLabel,
                NotebookTheme.BLACK_PAGE, btnColor, btnColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        btn.setAlpha("FINE".equals(btnLabel) ? 0.55f : 1f);
        btn.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = NotebookTheme.dp(this, 8);
        card.addView(btn, blp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = NotebookTheme.dp(this, 7);
        content.addView(card, lp);
    }

    private void addFontChips() {
        int accent = NotebookTheme.getAccentColor(this);
        String current = Prefs.getFontKey(this);

        LinearLayout wrapRow = new LinearLayout(this);
        wrapRow.setOrientation(LinearLayout.VERTICAL);
        wrapRow.setPadding(0, 0, 0, NotebookTheme.dp(this, 6));

        List<Fonts.Option> options = Fonts.builtins();
        LinearLayout row = null;
        for (int i = 0; i < options.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, 0, 0, NotebookTheme.dp(this, 5));
                wrapRow.addView(row);
            }
            Fonts.Option o = options.get(i);
            boolean sel = o.key.equals(current);
            TextView chip = NotebookTheme.makeChipButton(this, o.label,
                    sel ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_WHITE,
                    sel ? accent : NotebookTheme.SURFACE_ELEVATED,
                    sel ? accent : NotebookTheme.BORDER_SUBTLE);
            chip.setTypeface(Fonts.preview(this, o.key));
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            chip.setOnClickListener(v -> {
                Prefs.setFontKey(this, o.key);
                refreshFloatingTheme();
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 3 != 0) lp.leftMargin = NotebookTheme.dp(this, 5);
            row.addView(chip, lp);
        }

        for (String custom : Fonts.customFonts(this)) {
            final String key = Fonts.CUSTOM_PREFIX + custom;
            boolean sel = key.equals(current);
            TextView chip = NotebookTheme.makeChipButton(this, "★ " + custom,
                    sel ? NotebookTheme.BLACK_PAGE : NotebookTheme.ACCENT_AMBER,
                    sel ? NotebookTheme.ACCENT_AMBER : NotebookTheme.SURFACE_ELEVATED,
                    NotebookTheme.ACCENT_AMBER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = NotebookTheme.dp(this, 5);
            chip.setOnClickListener(v -> {
                Prefs.setFontKey(this, key);
                refreshFloatingTheme();
                render();
            });
            wrapRow.addView(chip, lp);
        }
        content.addView(wrapRow);
    }

    private void pickFont() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream"});
        try {
            startActivityForResult(i, REQ_FONT);
        } catch (Exception e) {
            Toast.makeText(this, "No file picker available", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FONT && resultCode == RESULT_OK && data != null && data.getData() != null) {
            String name = Fonts.importFont(this, data.getData());
            if (name != null) {
                Toast.makeText(this, "Font added: " + name, Toast.LENGTH_SHORT).show();
                refreshFloatingTheme();
                render();
            } else {
                Toast.makeText(this, "Could not read that font file", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void refreshFloatingTheme() {
        if (FloatBookOverlayService.isRunning()) {
            startService(new Intent(this, FloatBookOverlayService.class)
                    .setAction(FloatBookOverlayService.ACTION_REFRESH_THEME));
        }
    }

    private void finishOnboarding() {
        Prefs.setOnboardingDone(this, true);
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }
}
