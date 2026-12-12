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
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.Executors;

public class MainActivity extends Activity
        implements FloatBookDb.DataListener, ShizukuBridge.StatusListener {

    private static final int TAB_PAD = 0;
    private static final int TAB_NOTES = 1;
    private static final int TAB_CLIPS = 2;
    private static final int TAB_DEV = 3;
    private static final int TAB_SETUP = 4;
    private static final int REQ_FONT = 5201;

    private int activeTab = TAB_PAD;
    private String noteFolder = "All";
    private String searchQuery = "";
    private String devOutput = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingDraftSave = null;
    private View closeDialogOverlay = null;
    private View storageDialogOverlay = null;

    private FrameLayout rootFrame;
    private LinearLayout rootLayout;
    private LinearLayout bodyContainer;
    private TextView headerActionBtn;
    private TextView navPad, navNotes, navClips, navDev, navSetup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(NotebookTheme.BLACK_PAGE);
        w.setNavigationBarColor(NotebookTheme.BLACK_PAGE);

        ShizukuBridge.init(this);
        ShizukuBridge.addListener(this);
        FloatBookDb.getInstance(this).addListener(this);

        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 501);
            }
        }

        buildShell();
        renderCurrentTab();

        if (!Prefs.isOnboardingDone(this)) {
            startActivity(new Intent(this, OnboardingActivity.class));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ShizukuBridge.tryBindIfPermitted();
        maybeShowFirstStorageWizard();
        getWindow().getDecorView().postDelayed(() -> {
            ClipboardEngine.syncFromClipboard(this, "app");
            if (activeTab != TAB_PAD) renderCurrentTab();
            else updateNavStyles();
        }, 120);
    }

    @Override
    protected void onPause() {
        flushPendingDraft();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        flushPendingDraft();
        handler.removeCallbacksAndMessages(null);
        FloatBookDb.getInstance(this).removeListener(this);
        ShizukuBridge.removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onDataChanged() {
        if (activeTab == TAB_NOTES || activeTab == TAB_CLIPS) {
            renderCurrentTab();
        }
    }

    @Override
    public void onShizukuStatusChanged() {
        if (activeTab == TAB_DEV || activeTab == TAB_SETUP) {
            renderCurrentTab();
        }
    }

    private void buildShell() {
        int accent = NotebookTheme.getAccentColor(this);

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(NotebookTheme.BLACK_PAGE);

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        rootLayout.setFitsSystemWindows(true);

        // Top margin of the notebook page: large handwritten wordmark, no tagline.
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        topBar.setPadding(NotebookTheme.dp(this, 66), NotebookTheme.dp(this, 4),
                NotebookTheme.dp(this, 14), NotebookTheme.dp(this, 2));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView appTitle = new TextView(this);
        appTitle.setText("FloatBook");
        appTitle.setTextColor(NotebookTheme.INK_WHITE);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 42);
        appTitle.setTypeface(NotebookTheme.getHeadingTypeface(this));
        appTitle.setIncludeFontPadding(false);
        titleCol.addView(appTitle);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.leftMargin = NotebookTheme.dp(this, 30);
        topBar.addView(titleCol, tclp);

        headerActionBtn = NotebookTheme.makeChipButton(this, "FLOATING MODE",
                FloatBookOverlayService.isRunning() ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_WHITE,
                FloatBookOverlayService.isRunning() ? accent : NotebookTheme.SURFACE_ELEVATED,
                accent);
        headerActionBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        headerActionBtn.setOnClickListener(v -> toggleOverlayService());
        topBar.addView(headerActionBtn);

        rootLayout.addView(topBar);
        rootLayout.addView(NotebookTheme.makeDivider(this, accent),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, NotebookTheme.dp(this, 1.5f)));

        // Page body: index tabs live in the left margin, the page takes the rest.
        LinearLayout contentRow = new LinearLayout(this);
        contentRow.setOrientation(LinearLayout.HORIZONTAL);
        contentRow.setBackgroundColor(NotebookTheme.BLACK_PAGE);

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.TOP);
        rail.setBackgroundColor(NotebookTheme.SURFACE);
        rail.setPadding(NotebookTheme.dp(this, 3), NotebookTheme.dp(this, 6),
                NotebookTheme.dp(this, 3), NotebookTheme.dp(this, 6));

        navPad = makeNavTab("PAD", TAB_PAD);
        navNotes = makeNavTab("SAVED", TAB_NOTES);
        navClips = makeNavTab("CLIPS", TAB_CLIPS);
        navDev = makeNavTab("DEV", TAB_DEV);
        navSetup = makeNavTab("SETUP", TAB_SETUP);

        addRailTab(rail, navPad);
        addRailTab(rail, navNotes);
        addRailTab(rail, navClips);
        addRailTab(rail, navDev);
        addRailTab(rail, navSetup);

        contentRow.addView(rail, new LinearLayout.LayoutParams(
                NotebookTheme.dp(this, 56), ViewGroup.LayoutParams.MATCH_PARENT));

        // Main Ruled Body Container
        bodyContainer = new LinearLayout(this);
        bodyContainer.setOrientation(LinearLayout.VERTICAL);
        bodyContainer.setBackground(new RuledPaperDrawable(this, false, true, 30f, 26f));
        contentRow.addView(bodyContainer, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        rootLayout.addView(contentRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        rootFrame.addView(rootLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(rootFrame);
        updateNavStyles();
    }

    /** Stacks a section tab vertically in the page's left margin, like a notebook index tab. */
    private void addRailTab(LinearLayout rail, TextView tv) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setPadding(NotebookTheme.dp(this, 1), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 1), NotebookTheme.dp(this, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = NotebookTheme.dp(this, 5);
        rail.addView(tv, lp);
    }

    private TextView makeNavTab(String label, int idx) {
        TextView tv = NotebookTheme.makeChipButton(this, label,
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setPadding(NotebookTheme.dp(this, 4), NotebookTheme.dp(this, 9),
                NotebookTheme.dp(this, 4), NotebookTheme.dp(this, 9));
        tv.setOnClickListener(v -> {
            flushPendingDraft();
            activeTab = idx;
            updateNavStyles();
            renderCurrentTab();
        });
        return tv;
    }

    private void updateNavStyles() {
        int accent = NotebookTheme.getAccentColor(this);
        styleNav(navPad, activeTab == TAB_PAD, accent);
        styleNav(navNotes, activeTab == TAB_NOTES, accent);
        styleNav(navClips, activeTab == TAB_CLIPS, accent);
        styleNav(navDev, activeTab == TAB_DEV, accent);
        styleNav(navSetup, activeTab == TAB_SETUP, accent);
        if (headerActionBtn != null) {
            boolean on = FloatBookOverlayService.isRunning();
            headerActionBtn.setText("FLOATING MODE");
            headerActionBtn.setTextColor(on ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_WHITE);
            headerActionBtn.setBackground(NotebookTheme.box(this,
                    on ? accent : NotebookTheme.SURFACE_ELEVATED, accent, 1, 6));
        }
    }

    private void styleNav(TextView tv, boolean active, int accent) {
        if (tv == null) return;
        if (active) {
            tv.setTextColor(NotebookTheme.BLACK_PAGE);
            tv.setBackground(NotebookTheme.box(this, accent, accent, 1, 7));
        } else {
            tv.setTextColor(NotebookTheme.INK_WHITE);
            tv.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE_ELEVATED,
                    NotebookTheme.BORDER_SUBTLE, 1, 7));
        }
    }

    private void renderCurrentTab() {
        if (bodyContainer == null) return;
        updateNavStyles();
        bodyContainer.removeAllViews();
        // The PAD draws its own baseline-aligned rules, so keep the page behind it plain;
        // list tabs keep the ruled-paper backdrop.
        if (activeTab == TAB_PAD) {
            bodyContainer.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        } else {
            bodyContainer.setBackground(new RuledPaperDrawable(this, false, true, 30f, 26f));
        }

        if (activeTab == TAB_PAD) {
            renderPadPage();
        } else if (activeTab == TAB_NOTES) {
            renderNotesPage();
        } else if (activeTab == TAB_CLIPS) {
            renderClipsPage();
        } else if (activeTab == TAB_DEV) {
            renderDevPage();
        } else if (activeTab == TAB_SETUP) {
            renderSetupPage();
        }
    }

    // =========================================================================
    // TAB 0: PAD — MULTI-PAGE PERSISTENT RULED NOTEBOOK
    // =========================================================================

    private void renderPadPage() {
        int accent = NotebookTheme.getAccentColor(this);
        FloatBookDb db = FloatBookDb.getInstance(this);
        List<OpenPage> pages = db.getOpenPages();
        if (pages.isEmpty()) {
            db.ensureAtLeastOneOpenPage();
            pages = db.getOpenPages();
        }
        long activeId = Prefs.getActiveTabId(this);
        OpenPage activePage = null;
        for (OpenPage p : pages) {
            if (p.tabId == activeId) {
                activePage = p;
                break;
            }
        }
        if (activePage == null) {
            activePage = pages.get(0);
            Prefs.setActiveTabId(this, activePage.tabId);
        }
        final OpenPage current = activePage;

        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 8),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 10));

        // Open Page Tabs Strip
        HorizontalScrollView hScroll = new HorizontalScrollView(this);
        hScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);

        for (int i = 0; i < pages.size(); i++) {
            final OpenPage p = pages.get(i);
            final boolean isCur = p.tabId == current.tabId;

            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(NotebookTheme.dp(this, 9), NotebookTheme.dp(this, 6),
                    NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 6));
            chip.setBackground(NotebookTheme.box(this,
                    isCur ? accent : NotebookTheme.SURFACE_ELEVATED,
                    isCur ? accent : NotebookTheme.BORDER_SUBTLE, 1, 7));

            TextView lbl = new TextView(this);
            lbl.setText(p.displayLabel(i + 1));
            lbl.setTextColor(isCur ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_WHITE);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            lbl.setTypeface(Typeface.DEFAULT_BOLD);
            lbl.setOnClickListener(v -> {
                flushPendingDraft();
                Prefs.setActiveTabId(this, p.tabId);
                renderCurrentTab();
            });
            chip.addView(lbl);

            addHSpacer(chip, 6);

            TextView closeX = new TextView(this);
            closeX.setText("×");
            closeX.setTextColor(isCur ? NotebookTheme.BLACK_PAGE : NotebookTheme.ACCENT_CRIMSON);
            closeX.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            closeX.setTypeface(Typeface.DEFAULT_BOLD);
            closeX.setPadding(NotebookTheme.dp(this, 3), 0, NotebookTheme.dp(this, 2), 0);
            closeX.setOnClickListener(v -> handleClosePageRequest(p));
            chip.addView(closeX);

            strip.addView(chip);
            addHSpacer(strip, 6);
        }

        TextView addBtn = NotebookTheme.makeChipButton(this, "+ NEW PAGE",
                NotebookTheme.BLACK_PAGE, NotebookTheme.INK_WHITE, NotebookTheme.INK_WHITE);
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        addBtn.setOnClickListener(v -> {
            flushPendingDraft();
            db.openNoteInTab(null);
            renderCurrentTab();
        });
        strip.addView(addBtn);

        hScroll.addView(strip);
        pad.addView(hScroll);

        // Folder & Pin controls
        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setPadding(0, NotebookTheme.dp(this, 8), 0, 0);

        final String[] folders = {"Notes", "Snippets", "Debug", "Scratch"};
        TextView folderBtn = NotebookTheme.makeChipButton(this, current.folder,
                accent, NotebookTheme.SURFACE_ELEVATED, accent);
        folderBtn.setOnClickListener(v -> {
            int idx = 0;
            for (int i = 0; i < folders.length; i++) {
                if (folders[i].equals(current.folder)) {
                    idx = (i + 1) % folders.length;
                    break;
                }
            }
            current.folder = folders[idx];
            current.dirty = true;
            folderBtn.setText(current.folder);
            db.updateOpenPageDraft(current);
        });
        meta.addView(folderBtn);
        addHSpacer(meta, 8);

        TextView pinBtn = NotebookTheme.makeChipButton(this, current.pinned ? "★ PINNED" : "☆ PIN",
                current.pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_SECONDARY,
                NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        pinBtn.setOnClickListener(v -> {
            current.pinned = !current.pinned;
            current.dirty = true;
            pinBtn.setText(current.pinned ? "★ PINNED" : "☆ PIN");
            pinBtn.setTextColor(current.pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_SECONDARY);
            db.updateOpenPageDraft(current);
        });
        meta.addView(pinBtn);

        View sp = new View(this);
        meta.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView statusBadge = new TextView(this);
        statusBadge.setTag("pad_status_badge");
        statusBadge.setText(current.dirty ? "Draft auto-saved" : (current.noteId > 0 ? "Saved" : "New page"));
        statusBadge.setTextColor(NotebookTheme.INK_MUTED);
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        meta.addView(statusBadge);
        pad.addView(meta);

        // The title is written straight onto the page's first ruled line.
        RuledEditText titleEt = new RuledEditText(this);
        titleEt.notebookStyle(26f, true, false);
        titleEt.setSingleLine(true);
        titleEt.setHint("Write a title on the first line…");
        titleEt.setHintTextColor(NotebookTheme.INK_MUTED);
        titleEt.setText(current.title);
        titleEt.setTextColor(NotebookTheme.INK_WHITE);
        titleEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.getBodyTextSize(this));
        titleEt.setTypeface(NotebookTheme.getBodyTypeface(this), Typeface.BOLD);
        titleEt.setLineSpacing(NotebookTheme.dp(this, 3), 1.0f);
        titleEt.setGravity(Gravity.TOP | Gravity.START);
        titleEt.setPadding(NotebookTheme.dp(this, 30), NotebookTheme.dp(this, 6),
                NotebookTheme.dp(this, 4), 0);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pad.addView(titleEt, tlp);

        RuledEditText bodyEt = new RuledEditText(this);
        bodyEt.notebookStyle(26f, true, true);
        bodyEt.setHint("Start writing — notes, drafts, lists, ideas…");
        bodyEt.setHintTextColor(NotebookTheme.INK_MUTED);
        bodyEt.setText(current.content);
        bodyEt.setTextColor(NotebookTheme.INK_WHITE);
        bodyEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.getBodyTextSize(this));
        bodyEt.setTypeface(NotebookTheme.getBodyTypeface(this));
        bodyEt.setLineSpacing(NotebookTheme.dp(this, 3), 1.0f);
        bodyEt.setGravity(Gravity.TOP | Gravity.START);
        bodyEt.setPadding(NotebookTheme.dp(this, 30), 0,
                NotebookTheme.dp(this, 4), NotebookTheme.dp(this, 12));

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                current.title = titleEt.getText().toString();
                current.content = bodyEt.getText().toString();
                current.dirty = true;
                TextView sb = bodyContainer.findViewWithTag("pad_status_badge");
                if (sb != null) sb.setText("Draft auto-saved •");
                scheduleDraftSave(current);
            }
        };
        titleEt.addTextChangedListener(watcher);
        bodyEt.addTextChangedListener(watcher);

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        pad.addView(bodyEt, blp);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, NotebookTheme.dp(this, 8), 0, 0);

        TextView saveBtn = NotebookTheme.makeChipButton(this, "SAVE PAGE",
                NotebookTheme.BLACK_PAGE, accent, accent);
        saveBtn.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10));
        saveBtn.setOnClickListener(v -> {
            flushPendingDraft();
            current.title = titleEt.getText().toString();
            current.content = bodyEt.getText().toString();
            db.saveOpenPageToNotes(current);
            hideKeyboard();
            renderCurrentTab();
            Toast.makeText(this, "Saved to internal + external storage ✓", Toast.LENGTH_SHORT).show();
        });
        bottom.addView(saveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        addHSpacer(bottom, 6);

        TextView copyBtn = NotebookTheme.makeChipButton(this, "COPY ALL",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        copyBtn.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 10));
        copyBtn.setOnClickListener(v ->
                ClipboardEngine.copyToClipboard(this, bodyEt.getText().toString(), "pad", true));
        bottom.addView(copyBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(bottom, 6);

        TextView pasteClipBtn = NotebookTheme.makeChipButton(this, "+ CLIP",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        pasteClipBtn.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 10));
        pasteClipBtn.setOnClickListener(v -> {
            String cur = ClipboardEngine.readCurrentClipboard(this);
            if (!TextUtils.isEmpty(cur)) bodyEt.append(cur);
        });
        bottom.addView(pasteClipBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        pad.addView(bottom);

        bodyContainer.addView(pad, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void scheduleDraftSave(OpenPage page) {
        if (pendingDraftSave != null) {
            handler.removeCallbacks(pendingDraftSave);
        }
        pendingDraftSave = () -> {
            FloatBookDb.getInstance(this).updateOpenPageDraft(page);
            pendingDraftSave = null;
        };
        handler.postDelayed(pendingDraftSave, 350);
    }

    private void flushPendingDraft() {
        if (pendingDraftSave != null) {
            handler.removeCallbacks(pendingDraftSave);
            pendingDraftSave.run();
        }
    }

    private void handleClosePageRequest(OpenPage page) {
        flushPendingDraft();
        boolean hasUnsaved = page.dirty || (page.noteId <= 0 &&
                (!TextUtils.isEmpty(page.title) || !TextUtils.isEmpty(page.content)));
        if (!hasUnsaved) {
            FloatBookDb db = FloatBookDb.getInstance(this);
            db.closeOpenPage(page.tabId);
            db.ensureAtLeastOneOpenPage();
            renderCurrentTab();
            return;
        }
        showCloseConfirmModal(page);
    }

    private void showCloseConfirmModal(OpenPage page) {
        dismissCloseModal();
        hideKeyboard();

        int accent = NotebookTheme.getAccentColor(this);
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xD8000000);
        scrim.setClickable(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(NotebookTheme.dp(this, 18), NotebookTheme.dp(this, 18),
                NotebookTheme.dp(this, 18), NotebookTheme.dp(this, 18));
        box.setBackground(NotebookTheme.box(this, NotebookTheme.BLACK_PAGE,
                NotebookTheme.INK_WHITE, 2, 12));

        TextView title = new TextView(this);
        title.setText("Close Unsaved Page?");
        title.setTextColor(NotebookTheme.INK_WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);

        TextView msg = new TextView(this);
        msg.setText("Save \"" + page.displayLabel(1) + "\" before closing, or delete it without saving?");
        msg.setTextColor(NotebookTheme.INK_SECONDARY);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        msg.setPadding(0, NotebookTheme.dp(this, 8), 0, NotebookTheme.dp(this, 16));
        box.addView(msg);

        TextView saveCloseBtn = NotebookTheme.makeChipButton(this, "SAVE & CLOSE",
                NotebookTheme.BLACK_PAGE, accent, accent);
        saveCloseBtn.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11));
        saveCloseBtn.setOnClickListener(v -> {
            FloatBookDb db = FloatBookDb.getInstance(this);
            db.saveOpenPageToNotes(page);
            db.closeOpenPage(page.tabId);
            db.ensureAtLeastOneOpenPage();
            dismissCloseModal();
            renderCurrentTab();
            Toast.makeText(this, "Saved & closed ✓", Toast.LENGTH_SHORT).show();
        });
        box.addView(saveCloseBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View sp1 = new View(this);
        box.addView(sp1, new LinearLayout.LayoutParams(1, NotebookTheme.dp(this, 8)));

        TextView discardBtn = NotebookTheme.makeChipButton(this, "DELETE WITHOUT SAVING",
                NotebookTheme.INK_WHITE, NotebookTheme.ACCENT_CRIMSON, NotebookTheme.ACCENT_CRIMSON);
        discardBtn.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11));
        discardBtn.setOnClickListener(v -> {
            FloatBookDb db = FloatBookDb.getInstance(this);
            db.closeOpenPage(page.tabId);
            db.ensureAtLeastOneOpenPage();
            dismissCloseModal();
            renderCurrentTab();
        });
        box.addView(discardBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View sp2 = new View(this);
        box.addView(sp2, new LinearLayout.LayoutParams(1, NotebookTheme.dp(this, 8)));

        TextView cancelBtn = NotebookTheme.makeChipButton(this, "KEEP PAGE OPEN",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        cancelBtn.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10));
        cancelBtn.setOnClickListener(v -> dismissCloseModal());
        box.addView(cancelBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                NotebookTheme.dp(this, 300), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        scrim.addView(box, blp);

        closeDialogOverlay = scrim;
        rootFrame.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void dismissCloseModal() {
        if (closeDialogOverlay != null && rootFrame != null) {
            rootFrame.removeView(closeDialogOverlay);
            closeDialogOverlay = null;
        }
    }

    // =========================================================================
    // TAB 1: SAVED NOTES LIBRARY
    // =========================================================================

    private void renderNotesPage() {
        int accent = NotebookTheme.getAccentColor(this);
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(NotebookTheme.dp(this, 32), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        EditText searchEt = makeInput("Search saved pages…", searchQuery, true);
        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s.toString();
                populateNotesList();
            }
        });
        top.addView(searchEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(top, 8);

        TextView newBtn = NotebookTheme.makeChipButton(this, "+ NEW TAB",
                NotebookTheme.BLACK_PAGE, accent, accent);
        newBtn.setOnClickListener(v -> {
            NoteItem n = new NoteItem();
            n.title = "";
            n.content = "";
            n.folder = "All".equals(noteFolder) ? "Notes" : noteFolder;
            FloatBookDb.getInstance(this).openNoteInTab(n);
            activeTab = TAB_PAD;
            renderCurrentTab();
        });
        top.addView(newBtn);
        pad.addView(top);

        LinearLayout foldersRow = new LinearLayout(this);
        foldersRow.setOrientation(LinearLayout.HORIZONTAL);
        foldersRow.setPadding(0, NotebookTheme.dp(this, 8), 0, NotebookTheme.dp(this, 6));
        String[] folders = {"All", "Notes", "Snippets", "Debug", "Scratch"};
        for (String f : folders) {
            boolean active = f.equals(noteFolder);
            TextView fb = NotebookTheme.makeChipButton(this, f,
                    active ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_SECONDARY,
                    active ? accent : NotebookTheme.SURFACE_ELEVATED,
                    active ? accent : NotebookTheme.BORDER_SUBTLE);
            fb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            fb.setOnClickListener(v -> {
                noteFolder = f;
                renderCurrentTab();
            });
            foldersRow.addView(fb);
            addHSpacer(foldersRow, 5);
        }
        pad.addView(foldersRow);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setTag("main_notes_list");
        scroll.addView(list);
        pad.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bodyContainer.addView(pad, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        populateNotesList();
    }

    private void populateNotesList() {
        LinearLayout list = bodyContainer.findViewWithTag("main_notes_list");
        if (list == null) return;
        list.removeAllViews();

        FloatBookDb db = FloatBookDb.getInstance(this);
        List<NoteItem> notes = db.getNotes(searchQuery, noteFolder);
        if (notes.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No saved notebook pages yet. Save a page from PAD.");
            empty.setTextColor(NotebookTheme.INK_MUTED);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setPadding(0, NotebookTheme.dp(this, 24), 0, 0);
            list.addView(empty);
            return;
        }

        int accent = NotebookTheme.getAccentColor(this);
        for (NoteItem n : notes) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10),
                    NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10));
            card.setBackground(NotebookTheme.box(this,
                    NotebookTheme.withAlpha(NotebookTheme.SURFACE, 235),
                    n.pinned ? accent : NotebookTheme.BORDER_SUBTLE, 1, 9));

            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            TextView title = new TextView(this);
            title.setText((n.pinned ? "★ " : "") + n.title);
            title.setTextColor(NotebookTheme.INK_WHITE);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tag = new TextView(this);
            tag.setText(n.folder.toUpperCase());
            tag.setTextColor(accent);
            tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            tag.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            header.addView(tag);
            card.addView(header);

            TextView preview = new TextView(this);
            preview.setText(n.content);
            preview.setTextColor(NotebookTheme.INK_SECONDARY);
            preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            preview.setTypeface(NotebookTheme.getBodyTypeface(this));
            preview.setMaxLines(3);
            preview.setEllipsize(TextUtils.TruncateAt.END);
            preview.setPadding(0, NotebookTheme.dp(this, 5), 0, NotebookTheme.dp(this, 8));
            card.addView(preview);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            TextView editBtn = NotebookTheme.makeChipButton(this, "OPEN TAB",
                    NotebookTheme.BLACK_PAGE, accent, accent);
            editBtn.setOnClickListener(v -> {
                db.openNoteInTab(n);
                activeTab = TAB_PAD;
                renderCurrentTab();
            });
            row.addView(editBtn);
            addHSpacer(row, 6);

            TextView copyBtn = NotebookTheme.makeChipButton(this, "COPY",
                    NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            copyBtn.setOnClickListener(v -> ClipboardEngine.copyToClipboard(this, n.content, "note", true));
            row.addView(copyBtn);
            addHSpacer(row, 6);

            TextView pinBtn = NotebookTheme.makeChipButton(this, n.pinned ? "UNPIN" : "PIN",
                    n.pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_SECONDARY,
                    NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            pinBtn.setOnClickListener(v -> db.toggleNotePin(n.id));
            row.addView(pinBtn);

            View sp = new View(this);
            row.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

            TextView delBtn = NotebookTheme.makeChipButton(this, "DEL",
                    NotebookTheme.ACCENT_CRIMSON, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            delBtn.setOnClickListener(v -> db.deleteNote(n.id));
            row.addView(delBtn);

            card.addView(row);
            card.setOnClickListener(v -> {
                db.openNoteInTab(n);
                activeTab = TAB_PAD;
                renderCurrentTab();
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = NotebookTheme.dp(this, 8);
            list.addView(card, lp);
        }
    }

    // =========================================================================
    // TAB 2: CLIPS VAULT
    // =========================================================================

    private void renderClipsPage() {
        int accent = NotebookTheme.getAccentColor(this);
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(NotebookTheme.dp(this, 32), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        EditText searchEt = makeInput("Search clipboard vault…", searchQuery, true);
        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s.toString();
                populateClipsList();
            }
        });
        top.addView(searchEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(top, 6);

        TextView grabBtn = NotebookTheme.makeChipButton(this, "+ GRAB",
                NotebookTheme.BLACK_PAGE, accent, accent);
        grabBtn.setOnClickListener(v -> {
            boolean added = ClipboardEngine.syncFromClipboard(this, "app");
            Toast.makeText(this, added ? "Captured clipboard ✓" : "Clipboard up to date", Toast.LENGTH_SHORT).show();
            populateClipsList();
        });
        top.addView(grabBtn);
        addHSpacer(top, 5);

        TextView clearBtn = NotebookTheme.makeChipButton(this, "CLEAR",
                NotebookTheme.ACCENT_CRIMSON, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        clearBtn.setOnClickListener(v -> {
            FloatBookDb.getInstance(this).clearUnpinnedClips();
            Toast.makeText(this, "Cleared unpinned clips", Toast.LENGTH_SHORT).show();
        });
        top.addView(clearBtn);
        pad.addView(top);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setTag("main_clips_list");
        list.setPadding(0, NotebookTheme.dp(this, 8), 0, NotebookTheme.dp(this, 8));
        scroll.addView(list);
        pad.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bodyContainer.addView(pad, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        populateClipsList();
    }

    private void populateClipsList() {
        LinearLayout list = bodyContainer.findViewWithTag("main_clips_list");
        if (list == null) return;
        list.removeAllViews();

        FloatBookDb db = FloatBookDb.getInstance(this);
        List<ClipItem> clips = db.getClips(searchQuery, false);
        if (clips.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No clipboard entries yet. Copy text anywhere or tap + GRAB.");
            empty.setTextColor(NotebookTheme.INK_MUTED);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setPadding(0, NotebookTheme.dp(this, 24), 0, 0);
            list.addView(empty);
            return;
        }

        int accent = NotebookTheme.getAccentColor(this);
        for (ClipItem c : clips) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9),
                    NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9));
            card.setBackground(NotebookTheme.box(this,
                    NotebookTheme.withAlpha(NotebookTheme.SURFACE, 235),
                    c.pinned ? accent : NotebookTheme.BORDER_SUBTLE, 1, 8));

            TextView body = new TextView(this);
            body.setText(c.content);
            body.setTextColor(NotebookTheme.INK_WHITE);
            body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            body.setTypeface(NotebookTheme.getBodyTypeface(this));
            body.setMaxLines(4);
            body.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(body);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, NotebookTheme.dp(this, 7), 0, 0);

            TextView copyBtn = NotebookTheme.makeChipButton(this, "COPY",
                    NotebookTheme.BLACK_PAGE, accent, accent);
            copyBtn.setOnClickListener(v -> {
                db.bumpClipUsed(c.id);
                ClipboardEngine.copyToClipboard(this, c.content, "vault", true);
            });
            actions.addView(copyBtn);
            addHSpacer(actions, 6);

            TextView toPad = NotebookTheme.makeChipButton(this, "→ PAD TAB",
                    NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            toPad.setOnClickListener(v -> {
                OpenPage p = db.openNoteInTab(null);
                p.content = c.content;
                p.dirty = true;
                db.updateOpenPageDraft(p);
                activeTab = TAB_PAD;
                renderCurrentTab();
            });
            actions.addView(toPad);

            View sp = new View(this);
            actions.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

            TextView pinBtn = NotebookTheme.makeChipButton(this, c.pinned ? "★" : "☆",
                    c.pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_MUTED,
                    NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            pinBtn.setOnClickListener(v -> db.toggleClipPin(c.id));
            actions.addView(pinBtn);
            addHSpacer(actions, 5);

            TextView delBtn = NotebookTheme.makeChipButton(this, "×",
                    NotebookTheme.ACCENT_CRIMSON, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            delBtn.setOnClickListener(v -> db.deleteClip(c.id));
            actions.addView(delBtn);

            card.addView(actions);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = NotebookTheme.dp(this, 7);
            list.addView(card, lp);
        }
    }

    // =========================================================================
    // TAB 3: DEV / SHIZUKU SYSTEM API
    // =========================================================================

    private void renderDevPage() {
        int accent = NotebookTheme.getAccentColor(this);
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(NotebookTheme.dp(this, 32), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10));
        card.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE,
                ShizukuBridge.isReady() ? NotebookTheme.ACCENT_GREEN : accent, 1, 9));

        TextView st = new TextView(this);
        st.setText(ShizukuBridge.getStatusText());
        st.setTextColor(ShizukuBridge.isReady() ? NotebookTheme.ACCENT_GREEN : NotebookTheme.INK_WHITE);
        st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        st.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        card.addView(st);

        LinearLayout sBtns = new LinearLayout(this);
        sBtns.setOrientation(LinearLayout.HORIZONTAL);
        sBtns.setPadding(0, NotebookTheme.dp(this, 8), 0, 0);

        TextView connBtn = NotebookTheme.makeChipButton(this,
                ShizukuBridge.isReady() ? "Grant Bg Clip + Overlay Ops" : "Connect Shizuku",
                NotebookTheme.BLACK_PAGE, accent, accent);
        connBtn.setOnClickListener(v -> {
            if (!ShizukuBridge.isShizukuRunning()) {
                Toast.makeText(this, "Start Shizuku app first (optional)", Toast.LENGTH_SHORT).show();
            } else if (!ShizukuBridge.hasPermission()) {
                ShizukuBridge.requestPermission(this);
            } else {
                ShizukuBridge.grantAppOpsAsync(this, out -> {
                    devOutput = out;
                    renderCurrentTab();
                });
            }
        });
        sBtns.addView(connBtn);
        card.addView(sBtns);
        pad.addView(card);

        LinearLayout q1 = new LinearLayout(this);
        q1.setOrientation(LinearLayout.HORIZONTAL);
        q1.setPadding(0, NotebookTheme.dp(this, 8), 0, 0);
        addDevQuickBtn(q1, "Logcat 100L", "logcat -d -t 100");
        addHSpacer(q1, 6);
        addDevQuickBtn(q1, "Top Activity", "dumpsys activity activities | grep -E 'ResumedActivity|topResumedActivity' | head -n 6");
        addHSpacer(q1, 6);
        addDevQuickBtn(q1, "AppOps Self", "cmd appops get " + getPackageName());
        pad.addView(q1);

        LinearLayout cmdRow = new LinearLayout(this);
        cmdRow.setOrientation(LinearLayout.HORIZONTAL);
        cmdRow.setPadding(0, NotebookTheme.dp(this, 8), 0, NotebookTheme.dp(this, 8));

        EditText cmdEt = makeInput("Run shell command via Shizuku…", "", true);
        cmdEt.setTypeface(Typeface.MONOSPACE);
        cmdRow.addView(cmdEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(cmdRow, 6);

        TextView runBtn = NotebookTheme.makeChipButton(this, "EXEC",
                NotebookTheme.BLACK_PAGE, accent, accent);
        runBtn.setOnClickListener(v -> {
            hideKeyboard();
            runShizukuCmd(cmdEt.getText().toString());
        });
        cmdRow.addView(runBtn);
        pad.addView(cmdRow);

        ScrollView outScroll = new ScrollView(this);
        outScroll.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE,
                NotebookTheme.BORDER_SUBTLE, 1, 8));
        TextView outTv = new TextView(this);
        outTv.setTag("main_dev_output");
        outTv.setText(TextUtils.isEmpty(devOutput)
                ? "Shizuku Dev Console ready.\nRuns optional system diagnostics, logcat captures, and background clipboard permissions."
                : devOutput);
        outTv.setTextColor(NotebookTheme.INK_SECONDARY);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        outTv.setTypeface(Typeface.MONOSPACE);
        outTv.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 10));
        outScroll.addView(outTv);
        pad.addView(outScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, NotebookTheme.dp(this, 8), 0, 0);

        TextView cpBtn = NotebookTheme.makeChipButton(this, "COPY OUTPUT",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        cpBtn.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(devOutput)) {
                ClipboardEngine.copyToClipboard(this, devOutput, "dev", true);
            }
        });
        bottom.addView(cpBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(bottom, 8);

        TextView saveBtn = NotebookTheme.makeChipButton(this, "SAVE → DEBUG NOTE",
                NotebookTheme.BLACK_PAGE, accent, accent);
        saveBtn.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(devOutput)) {
                NoteItem n = new NoteItem();
                n.title = "Debug Log";
                n.content = devOutput;
                n.folder = "Debug";
                FloatBookDb.getInstance(this).saveNote(n);
                Toast.makeText(this, "Saved to Debug folder ✓", Toast.LENGTH_SHORT).show();
            }
        });
        bottom.addView(saveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pad.addView(bottom);

        bodyContainer.addView(pad, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void addDevQuickBtn(LinearLayout row, String label, String cmd) {
        TextView b = NotebookTheme.makeChipButton(this, label,
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        b.setOnClickListener(v -> runShizukuCmd(cmd));
        row.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void runShizukuCmd(String cmd) {
        if (TextUtils.isEmpty(cmd)) return;
        devOutput = "$ " + cmd + "\nExecuting…";
        TextView tv = bodyContainer.findViewWithTag("main_dev_output");
        if (tv != null) tv.setText(devOutput);
        ShizukuBridge.execShellAsync(cmd, res -> {
            devOutput = "$ " + cmd + "\n" + (res == null ? "" : res.trim());
            TextView out = bodyContainer.findViewWithTag("main_dev_output");
            if (out != null) out.setText(devOutput);
        });
    }

    // =========================================================================
    // TAB 4: SETUP, OVERLAY, IME, ACCESSIBILITY, THEME, SAF STORAGE
    // =========================================================================

    private void renderSetupPage() {
        int accent = NotebookTheme.getAccentColor(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(NotebookTheme.dp(this, 32), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 20));

        addSectionTitle(pad, "FLOATING TRIGGER & OVERLAY (ULTRA-LIGHT)");
        LinearLayout trigCard = makeSectionCard();

        boolean overlayPerm = Settings.canDrawOverlays(this);
        boolean overlayOn = FloatBookOverlayService.isRunning();
        addSetupRow(trigCard,
                "Draw Over Other Apps",
                overlayPerm ? "Permission granted" : "Required for bubble & edge tab",
                overlayPerm ? "GRANTED" : "ALLOW",
                overlayPerm ? NotebookTheme.ACCENT_GREEN : accent,
                () -> {
                    Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                });

        addSetupRow(trigCard,
                "Floating Overlay Service",
                overlayOn ? "Active (UI detached when collapsed)" : "Stopped",
                overlayOn ? "STOP" : "START",
                overlayOn ? NotebookTheme.ACCENT_CRIMSON : accent,
                this::toggleOverlayService);

        String mode = Prefs.getTriggerMode(this);
        addSetupRow(trigCard,
                "Collapsed Trigger Style",
                Prefs.MODE_BUBBLE.equals(mode) ? "Floating Chat Bubble" : "Accessibility-style Edge Tab",
                Prefs.MODE_BUBBLE.equals(mode) ? "BUBBLE" : "EDGE TAB",
                accent,
                () -> {
                    String next = Prefs.MODE_BUBBLE.equals(mode) ? Prefs.MODE_EDGE : Prefs.MODE_BUBBLE;
                    Prefs.setTriggerMode(this, next);
                    if (FloatBookOverlayService.isRunning()) {
                        startService(new Intent(this, FloatBookOverlayService.class)
                                .setAction(FloatBookOverlayService.ACTION_REFRESH_THEME));
                    }
                    renderCurrentTab();
                });

        boolean autoCol = Prefs.isAutoCollapseOnPaste(this);
        addSetupRow(trigCard,
                "Auto-Collapse on Paste",
                "Minimize & free panel views after PASTE",
                autoCol ? "ON" : "OFF",
                autoCol ? accent : NotebookTheme.INK_MUTED,
                () -> {
                    Prefs.setAutoCollapseOnPaste(this, !autoCol);
                    renderCurrentTab();
                });

        boolean boot = Prefs.isStartOnBoot(this);
        addSetupRow(trigCard,
                "Auto-Start Overlay on Boot",
                "Resume floating trigger after device restart",
                boot ? "ON" : "OFF",
                boot ? accent : NotebookTheme.INK_MUTED,
                () -> {
                    Prefs.setStartOnBoot(this, !boot);
                    renderCurrentTab();
                });
        pad.addView(trigCard);

        addSectionTitle(pad, "KEYBOARD IME & ACCESSIBILITY PASTE");
        LinearLayout sysCard = makeSectionCard();

        addSetupRow(sysCard,
                "FloatBook Pad Keyboard (IME)",
                "Enable in Android Keyboard settings, then switch via 🌐",
                "IME SETTINGS",
                accent,
                () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));

        addSetupRow(sysCard,
                "Switch Keyboard Now",
                "Open system keyboard picker",
                "PICK IME",
                NotebookTheme.INK_WHITE,
                () -> {
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showInputMethodPicker();
                });

        boolean a11yOn = FloatBookAccessibilityService.isRunning();
        addSetupRow(sysCard,
                "Accessibility Paste & Edge Button",
                a11yOn ? "Active — 1-tap paste into fields enabled" : "Optional — enables direct paste into any field",
                a11yOn ? "ACTIVE" : "ENABLE",
                a11yOn ? NotebookTheme.ACCENT_GREEN : accent,
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        pad.addView(sysCard);

        addSectionTitle(pad, "INVERTED NOTEBOOK STYLE");
        LinearLayout themeCard = makeSectionCard();

        LinearLayout accentRow = new LinearLayout(this);
        accentRow.setOrientation(LinearLayout.HORIZONTAL);
        accentRow.setPadding(0, NotebookTheme.dp(this, 4), 0, NotebookTheme.dp(this, 4));
        addAccentChip(accentRow, "CYAN", Prefs.ACCENT_CYAN, NotebookTheme.ACCENT_CYAN);
        addHSpacer(accentRow, 6);
        addAccentChip(accentRow, "RED", Prefs.ACCENT_CRIMSON, NotebookTheme.ACCENT_CRIMSON);
        addHSpacer(accentRow, 6);
        addAccentChip(accentRow, "AMBER", Prefs.ACCENT_AMBER, NotebookTheme.ACCENT_AMBER);
        addHSpacer(accentRow, 6);
        addAccentChip(accentRow, "MONO", Prefs.ACCENT_WHITE, NotebookTheme.INK_WHITE);
        themeCard.addView(accentRow);

        LinearLayout accentRow2 = new LinearLayout(this);
        accentRow2.setOrientation(LinearLayout.HORIZONTAL);
        accentRow2.setPadding(0, 0, 0, NotebookTheme.dp(this, 8));
        addAccentChip(accentRow2, "GREEN", Prefs.ACCENT_GREEN, NotebookTheme.ACCENT_GREEN);
        addHSpacer(accentRow2, 6);
        addAccentChip(accentRow2, "VIOLET", Prefs.ACCENT_VIOLET, NotebookTheme.ACCENT_VIOLET);
        addHSpacer(accentRow2, 6);
        addAccentChip(accentRow2, "ORANGE", Prefs.ACCENT_ORANGE, NotebookTheme.ACCENT_ORANGE);
        addHSpacer(accentRow2, 6);
        addAccentChip(accentRow2, "MINT", Prefs.ACCENT_MINT, NotebookTheme.ACCENT_MINT);
        addHSpacer(accentRow2, 6);
        addAccentChip(accentRow2, "BLUE", Prefs.ACCENT_BLUE, NotebookTheme.ACCENT_BLUE);
        themeCard.addView(accentRow2);

        addSetupRow(themeCard,
                "Notebook Font",
                Fonts.labelFor(Prefs.getFontKey(this)) + " — pick from the catalog below",
                "ACTIVE",
                accent,
                () -> Toast.makeText(this, "Tap a font below to switch", Toast.LENGTH_SHORT).show());
        addSetupRow(themeCard,
                "Body Text Size",
                Prefs.getBodyTextSize(this) + "sp — rules follow the font automatically",
                "+",
                accent,
                () -> {
                    int next = Prefs.getBodyTextSize(this) + 1;
                    if (next > 22) next = 12;
                    Prefs.setBodyTextSize(this, next);
                    renderCurrentTab();
                });
        pad.addView(themeCard);

        addSectionTitle(pad, "FONT CATALOG");
        LinearLayout fontCard = makeSectionCard();
        addFontCatalog(fontCard);
        pad.addView(fontCard);

        addSectionTitle(pad, "INTERNAL & EXTERNAL STORAGE (SAF)");
        LinearLayout storCard = makeSectionCard();

        addSetupRow(storCard,
                "Internal SQLite + Open Drafts",
                "Saved notes + open page tabs persist across reboots",
                "ACTIVE",
                NotebookTheme.ACCENT_GREEN,
                () -> {
                    SafStorageManager.writeInternalBackup(this);
                    Toast.makeText(this, "Internal backup refreshed ✓", Toast.LENGTH_SHORT).show();
                });

        addSetupRow(storCard,
                "External Storage Folder (SAF)",
                SafStorageManager.getSummaryLong(this),
                "CHOOSE FOLDER",
                accent,
                () -> startActivity(new Intent(this, SafPickerActivity.class)));

        addSetupRow(storCard,
                "Storage Wizard & Export",
                "Create an accessible FloatBook folder; write " + ExportManager.enabledList(this),
                "OPEN",
                accent,
                this::showStorageWizard);

        boolean autoSaf = Prefs.isAutoSyncSaf(this);
        addSetupRow(storCard,
                "Auto-Sync External on Save",
                "Writes .md notes & JSON backup automatically",
                autoSaf ? "ON" : "OFF",
                autoSaf ? accent : NotebookTheme.INK_MUTED,
                () -> {
                    Prefs.setAutoSyncSaf(this, !autoSaf);
                    renderCurrentTab();
                });

        LinearLayout safBtns = new LinearLayout(this);
        safBtns.setOrientation(LinearLayout.HORIZONTAL);
        safBtns.setPadding(0, NotebookTheme.dp(this, 6), 0, 0);

        TextView expBtn = NotebookTheme.makeChipButton(this, "EXPORT NOW",
                NotebookTheme.BLACK_PAGE, accent, accent);
        expBtn.setOnClickListener(v -> runExport());
        safBtns.addView(expBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(safBtns, 8);

        TextView impBtn = NotebookTheme.makeChipButton(this, "IMPORT BACKUP",
                NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
        impBtn.setOnClickListener(v -> Executors.newSingleThreadExecutor().execute(() -> {
            String msg = SafStorageManager.importFromSaf(this);
            runOnUiThread(() -> {
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                renderCurrentTab();
            });
        }));
        safBtns.addView(impBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        storCard.addView(safBtns);
        pad.addView(storCard);

        addSectionTitle(pad, "GUIDE");
        LinearLayout guideCard = makeSectionCard();
        addSetupRow(guideCard,
                "Replay First-Run Setup",
                "Permissions walkthrough: overlay, accessibility, keyboard, storage",
                "OPEN GUIDE",
                accent,
                () -> startActivity(new Intent(this, OnboardingActivity.class)));
        addSetupRow(guideCard,
                "About, Credits & License",
                "Black Tiger Computing · Donnie Dukes · MIT license · upcoming additions",
                "OPEN",
                accent,
                () -> startActivity(new Intent(this, AboutActivity.class)));
        pad.addView(guideCard);

        addSectionTitle(pad, "SHIZUKU SYSTEM API (OPTIONAL)");
        LinearLayout shizCard = makeSectionCard();

        addSetupRow(shizCard,
                "Shizuku Connection",
                ShizukuBridge.getStatusText(),
                ShizukuBridge.isReady() ? "CONNECTED" : "CONNECT",
                ShizukuBridge.isReady() ? NotebookTheme.ACCENT_GREEN : accent,
                () -> {
                    if (ShizukuBridge.isShizukuRunning()) {
                        ShizukuBridge.requestPermission(this);
                    } else {
                        Toast.makeText(this, "Open Shizuku app to start service (optional)", Toast.LENGTH_SHORT).show();
                    }
                });

        boolean bgWatch = Prefs.isShizukuBgWatch(this);
        addSetupRow(shizCard,
                "Shizuku Background Clipboard",
                "Low-overhead screen-on watcher (pauses when screen off)",
                bgWatch ? "ON" : "OFF",
                bgWatch ? accent : NotebookTheme.INK_MUTED,
                () -> {
                    Prefs.setShizukuBgWatch(this, !bgWatch);
                    renderCurrentTab();
                });

        boolean autoPaste = Prefs.isShizukuAutoPaste(this);
        addSetupRow(shizCard,
                "Shizuku Auto-Paste KeyEvent",
                "Fallback paste when Accessibility is off",
                autoPaste ? "ON" : "OFF",
                autoPaste ? accent : NotebookTheme.INK_MUTED,
                () -> {
                    Prefs.setShizukuAutoPaste(this, !autoPaste);
                    renderCurrentTab();
                });
        pad.addView(shizCard);

        scroll.addView(pad);
        bodyContainer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void addAccentChip(LinearLayout row, String label, String key, int color) {
        boolean selected = key.equals(Prefs.getAccent(this));
        TextView chip = NotebookTheme.makeChipButton(this, label,
                selected ? NotebookTheme.BLACK_PAGE : color,
                selected ? color : NotebookTheme.BLACK_PAGE,
                color);
        chip.setOnClickListener(v -> {
            Prefs.setAccent(this, key);
            if (FloatBookOverlayService.isRunning()) {
                startService(new Intent(this, FloatBookOverlayService.class)
                        .setAction(FloatBookOverlayService.ACTION_REFRESH_THEME));
            }
            buildShell();
            renderCurrentTab();
        });
        row.addView(chip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void addSectionTitle(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(NotebookTheme.getAccentColor(this));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(0, NotebookTheme.dp(this, 10), 0, NotebookTheme.dp(this, 5));
        parent.addView(tv);
    }

    private LinearLayout makeSectionCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 8),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 10));
        card.setBackground(NotebookTheme.box(this,
                NotebookTheme.withAlpha(NotebookTheme.SURFACE, 238),
                NotebookTheme.BORDER_SUBTLE, 1, 9));
        return card;
    }

    private void addSetupRow(LinearLayout card, String title, String subtitle,
                             String btnLabel, int btnColor, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, NotebookTheme.dp(this, 6), 0, NotebookTheme.dp(this, 6));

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
        s.setTextColor(NotebookTheme.INK_MUTED);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        col.addView(s);

        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(row, 8);

        TextView btn = NotebookTheme.makeChipButton(this, btnLabel,
                NotebookTheme.BLACK_PAGE, btnColor, btnColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        btn.setOnClickListener(v -> onClick.run());
        row.addView(btn);
        card.addView(row);
    }

    // =========================================================================
    // STORAGE WIZARD, EXPORTS, FONT CATALOG
    // =========================================================================

    private void maybeShowFirstStorageWizard() {
        if (!Prefs.isOnboardingDone(this)) return;
        if (SafStorageManager.hasValidSafFolder(this)) return;
        if (storageDialogOverlay != null) return;
        if (Prefs.get(this).getBoolean("storage_wizard_shown", false)) return;
        Prefs.get(this).edit().putBoolean("storage_wizard_shown", true).apply();
        if (rootFrame != null) rootFrame.postDelayed(this::showStorageWizard, 450);
    }

    private void runExport() {
        Toast.makeText(this, "Exporting " + ExportManager.enabledList(this) + "…", Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(() -> {
            String msg = ExportManager.exportAll(this);
            runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
        });
    }

    private void showStorageWizard() {
        hideKeyboard();
        dismissStorageWizard();

        int accent = NotebookTheme.getAccentColor(this);
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xE0000000);
        scrim.setClickable(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(NotebookTheme.dp(this, 16), NotebookTheme.dp(this, 14),
                NotebookTheme.dp(this, 16), NotebookTheme.dp(this, 14));
        box.setBackground(NotebookTheme.box(this, NotebookTheme.BLACK_PAGE,
                NotebookTheme.INK_WHITE, 2, 12));

        TextView title = new TextView(this);
        title.setText("STORAGE SETUP");
        title.setTextColor(NotebookTheme.INK_WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        box.addView(title);

        TextView msg = new TextView(this);
        boolean linked = SafStorageManager.hasValidSafFolder(this);
        msg.setText(linked
                ? "Folder linked: " + SafStorageManager.getSummaryLong(this)
                : "Pick a folder (Documents works well). FloatBook creates a FloatBook/ folder there with "
                + "your notes as plain .txt and .md plus .json and .pdf copies. Exports also go to "
                + "Downloads/FloatBook so any file manager can share them.");
        msg.setTextColor(NotebookTheme.INK_SECONDARY);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        msg.setPadding(0, NotebookTheme.dp(this, 6), 0, NotebookTheme.dp(this, 10));
        box.addView(msg);

        TextView formatsTitle = new TextView(this);
        formatsTitle.setText("EXPORT FORMATS");
        formatsTitle.setTextColor(accent);
        formatsTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        formatsTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        box.addView(formatsTitle);

        LinearLayout fmtRow = new LinearLayout(this);
        fmtRow.setOrientation(LinearLayout.HORIZONTAL);
        fmtRow.setPadding(0, NotebookTheme.dp(this, 6), 0, NotebookTheme.dp(this, 10));
        for (int i = 0; i < ExportManager.ALL_FORMATS.length; i++) {
            final String fmt = ExportManager.ALL_FORMATS[i];
            boolean on = ExportManager.isFormatEnabled(this, fmt);
            TextView chip = NotebookTheme.makeChipButton(this, (on ? "✓ " : "○ ") + ExportManager.label(fmt),
                    on ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_SECONDARY,
                    on ? accent : NotebookTheme.SURFACE_ELEVATED,
                    on ? accent : NotebookTheme.BORDER_SUBTLE);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            chip.setOnClickListener(v -> {
                ExportManager.setFormatEnabled(this, fmt, !on);
                showStorageWizard();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = NotebookTheme.dp(this, 5);
            fmtRow.addView(chip, lp);
        }
        box.addView(fmtRow);

        TextView choose = NotebookTheme.makeChipButton(this,
                linked ? "CHANGE FOLDER" : "CREATE / LINK FOLDER",
                NotebookTheme.BLACK_PAGE, accent, accent);
        choose.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11));
        choose.setOnClickListener(v -> {
            dismissStorageWizard();
            startActivity(new Intent(this, SafPickerActivity.class));
        });
        box.addView(choose, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View sp = new View(this);
        box.addView(sp, new LinearLayout.LayoutParams(1, NotebookTheme.dp(this, 7)));

        TextView export = NotebookTheme.makeChipButton(this, "EXPORT ALL NOW",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        export.setPadding(NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11),
                NotebookTheme.dp(this, 12), NotebookTheme.dp(this, 11));
        export.setOnClickListener(v -> {
            dismissStorageWizard();
            runExport();
        });
        box.addView(export, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View sp2 = new View(this);
        box.addView(sp2, new LinearLayout.LayoutParams(1, NotebookTheme.dp(this, 7)));

        TextView close = NotebookTheme.makeChipButton(this, "CLOSE",
                NotebookTheme.INK_SECONDARY, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
        close.setOnClickListener(v -> dismissStorageWizard());
        box.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                NotebookTheme.dp(this, 320), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        scrim.addView(box, blp);
        storageDialogOverlay = scrim;
        rootFrame.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void dismissStorageWizard() {
        if (storageDialogOverlay != null && rootFrame != null) {
            rootFrame.removeView(storageDialogOverlay);
            storageDialogOverlay = null;
        }
    }

    private void addFontCatalog(LinearLayout card) {
        int accent = NotebookTheme.getAccentColor(this);
        String current = Prefs.getFontKey(this);
        List<Fonts.Option> options = Fonts.builtins();

        LinearLayout row = null;
        int col = 0;
        for (Fonts.Option o : options) {
            if (col == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, NotebookTheme.dp(this, 4), 0, NotebookTheme.dp(this, 4));
                card.addView(row);
            }
            final String key = o.key;
            boolean sel = key.equals(current);
            TextView chip = NotebookTheme.makeChipButton(this, o.label,
                    sel ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_WHITE,
                    sel ? accent : NotebookTheme.SURFACE_ELEVATED,
                    sel ? accent : NotebookTheme.BORDER_SUBTLE);
            chip.setTypeface(Fonts.preview(this, key));
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            chip.setOnClickListener(v -> applyFont(key));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (col > 0) lp.leftMargin = NotebookTheme.dp(this, 5);
            row.addView(chip, lp);
            col = (col + 1) % 3;
        }

        List<String> custom = Fonts.customFonts(this);
        for (final String name : custom) {
            final String key = Fonts.CUSTOM_PREFIX + name;
            boolean sel = key.equals(current);
            TextView chip = NotebookTheme.makeChipButton(this, "★ " + name + (sel ? "  (active)" : ""),
                    sel ? NotebookTheme.BLACK_PAGE : NotebookTheme.ACCENT_AMBER,
                    sel ? NotebookTheme.ACCENT_AMBER : NotebookTheme.SURFACE_ELEVATED,
                    NotebookTheme.ACCENT_AMBER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            chip.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            chip.setOnClickListener(v -> applyFont(key));
            chip.setOnLongClickListener(v -> {
                Fonts.deleteCustomFont(this, name);
                renderCurrentTab();
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = NotebookTheme.dp(this, 4);
            card.addView(chip, lp);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, NotebookTheme.dp(this, 8), 0, 0);
        TextView add = NotebookTheme.makeChipButton(this, "+ ADD FONT FROM STORAGE",
                NotebookTheme.BLACK_PAGE, accent, accent);
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        add.setOnClickListener(v -> pickFont());
        actions.addView(add, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
        addHSpacer(actions, 6);

        TextView hint = new TextView(this);
        hint.setText("Long-press a custom font to remove it");
        hint.setTextColor(NotebookTheme.INK_MUTED);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(actions);
    }

    private void applyFont(String key) {
        Prefs.setFontKey(this, key);
        if (FloatBookOverlayService.isRunning()) {
            startService(new Intent(this, FloatBookOverlayService.class)
                    .setAction(FloatBookOverlayService.ACTION_REFRESH_THEME));
        }
        renderCurrentTab();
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
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FONT && resultCode == RESULT_OK && data != null && data.getData() != null) {
            String name = Fonts.importFont(this, data.getData());
            if (name != null) {
                Toast.makeText(this, "Font added: " + name, Toast.LENGTH_SHORT).show();
                if (FloatBookOverlayService.isRunning()) {
                    startService(new Intent(this, FloatBookOverlayService.class)
                            .setAction(FloatBookOverlayService.ACTION_REFRESH_THEME));
                }
                renderCurrentTab();
            } else {
                Toast.makeText(this, "Could not read that font file", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void toggleOverlayService() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Grant 'Display over other apps' first", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        Intent i = new Intent(this, FloatBookOverlayService.class);
        if (FloatBookOverlayService.isRunning()) {
            i.setAction(FloatBookOverlayService.ACTION_STOP);
            startService(i);
            bodyContainer.postDelayed(this::renderCurrentTab, 180);
        } else {
            i.setAction(FloatBookOverlayService.ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(i);
            } else {
                startService(i);
            }
            bodyContainer.postDelayed(this::renderCurrentTab, 220);
        }
    }

    private EditText makeInput(String hint, String text, boolean singleLine) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(NotebookTheme.INK_MUTED);
        et.setText(text);
        et.setTextColor(NotebookTheme.INK_WHITE);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        et.setSingleLine(singleLine);
        et.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE,
                NotebookTheme.BORDER_SUBTLE, 1, 7));
        et.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 8),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 8));
        return et;
    }

    private void hideKeyboard() {
        try {
            View v = getCurrentFocus();
            if (v != null) {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            }
        } catch (Exception ignored) {
        }
    }

    private void addHSpacer(LinearLayout parent, int dp) {
        View s = new View(this);
        parent.addView(s, new LinearLayout.LayoutParams(NotebookTheme.dp(this, dp), 1));
    }
}
