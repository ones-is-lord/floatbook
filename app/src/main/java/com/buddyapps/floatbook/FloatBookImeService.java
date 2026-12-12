package com.buddyapps.floatbook;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class FloatBookImeService extends InputMethodService implements FloatBookDb.DataListener {
    private static final int TAB_CLIPS = 0;
    private static final int TAB_PINNED = 1;
    private static final int TAB_NOTES = 2;

    private int activeTab = TAB_CLIPS;
    private String noteFolder = "All";

    private LinearLayout rootView;
    private LinearLayout listContainer;
    private LinearLayout folderBar;
    private TextView tabClipsBtn, tabPinnedBtn, tabNotesBtn;
    private TextView statusText;

    @Override
    public void onCreate() {
        super.onCreate();
        FloatBookDb.getInstance(this).addListener(this);
        ShizukuBridge.init(this);
    }

    @Override
    public void onDestroy() {
        FloatBookDb.getInstance(this).removeListener(this);
        super.onDestroy();
    }

    @Override
    public View onCreateInputView() {
        int accent = NotebookTheme.getAccentColor(this);

        rootView = new LinearLayout(this);
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        rootView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, NotebookTheme.dp(this, 310)));

        // Top accent hairline
        rootView.addView(NotebookTheme.makeDivider(this, accent),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, NotebookTheme.dp(this, 2)));

        // Top bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 6),
                NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 6));
        topBar.setBackgroundColor(NotebookTheme.SURFACE);

        TextView switchImeBtn = NotebookTheme.makeChipButton(this, "⌨",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        switchImeBtn.setOnClickListener(v -> switchKeyboard());
        topBar.addView(switchImeBtn);

        addHSpacer(topBar, 6);

        tabClipsBtn = makeTabButton("CLIPS", TAB_CLIPS);
        tabPinnedBtn = makeTabButton("PINNED", TAB_PINNED);
        tabNotesBtn = makeTabButton("NOTES", TAB_NOTES);
        topBar.addView(tabClipsBtn);
        addHSpacer(topBar, 5);
        topBar.addView(tabPinnedBtn);
        addHSpacer(topBar, 5);
        topBar.addView(tabNotesBtn);

        View flex = new View(this);
        topBar.addView(flex, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView grabBtn = NotebookTheme.makeChipButton(this, "+CLIP",
                NotebookTheme.BLACK_PAGE, accent, accent);
        grabBtn.setOnClickListener(v -> {
            boolean added = ClipboardEngine.syncFromClipboard(this, "ime");
            refreshList();
            if (added) {
                statusText.setText("Captured current clipboard ✓");
            } else {
                String cur = ClipboardEngine.readCurrentClipboard(this);
                statusText.setText(TextUtils.isEmpty(cur) ? "Clipboard empty" : "Clipboard up to date");
            }
        });
        topBar.addView(grabBtn);

        addHSpacer(topBar, 5);

        TextView appBtn = NotebookTheme.makeChipButton(this, "APP",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        appBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });
        topBar.addView(appBtn);

        rootView.addView(topBar);
        rootView.addView(NotebookTheme.makeDivider(this, NotebookTheme.BORDER_SUBTLE),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        // Optional folder filter row for Notes tab
        folderBar = new LinearLayout(this);
        folderBar.setOrientation(LinearLayout.HORIZONTAL);
        folderBar.setPadding(NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 4),
                NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 4));
        folderBar.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        String[] folders = {"All", "Notes", "Snippets", "Debug", "Scratch"};
        for (String f : folders) {
            TextView fb = NotebookTheme.makeChipButton(this, f,
                    NotebookTheme.INK_SECONDARY, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
            fb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            fb.setOnClickListener(v -> {
                noteFolder = f;
                refreshList();
            });
            folderBar.addView(fb);
            addHSpacer(folderBar, 5);
        }
        folderBar.setVisibility(View.GONE);
        rootView.addView(folderBar);

        // Status micro line
        statusText = new TextView(this);
        statusText.setText("Tap any item to insert directly into active field");
        statusText.setTextColor(NotebookTheme.INK_MUTED);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        statusText.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 3),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 3));
        rootView.addView(statusText);

        // Ruled notebook scroll area
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(new RuledPaperDrawable(this, false, false, 30f, 18f));
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(NotebookTheme.dp(this, 24), NotebookTheme.dp(this, 6),
                NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 8));
        scroll.addView(listContainer);
        rootView.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, NotebookTheme.dp(this, 185)));

        rootView.addView(NotebookTheme.makeDivider(this, NotebookTheme.BORDER_SUBTLE),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        // Bottom ergonomic control strip
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(NotebookTheme.SURFACE);
        bottomBar.setPadding(NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 6),
                NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 6));

        addBottomAction(bottomBar, "SEL ALL", 1f, () -> performContextAction(android.R.id.selectAll));
        addHSpacer(bottomBar, 4);
        addBottomAction(bottomBar, "COPY", 0.9f, () -> performContextAction(android.R.id.copy));
        addHSpacer(bottomBar, 4);
        addBottomAction(bottomBar, "PASTE", 0.9f, () -> performContextAction(android.R.id.paste));
        addHSpacer(bottomBar, 4);
        addBottomAction(bottomBar, "SPACE", 1.1f, () -> commitText(" "));
        addHSpacer(bottomBar, 4);
        addBottomAction(bottomBar, "↵", 0.7f, () -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER));
        addHSpacer(bottomBar, 4);
        addBottomAction(bottomBar, "⌫", 0.7f, () -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL));

        rootView.addView(bottomBar);

        updateTabStyles();
        refreshList();
        return rootView;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        ClipboardEngine.syncFromClipboard(this, "ime");
        refreshList();
    }

    @Override
    public void onDataChanged() {
        if (listContainer != null) {
            refreshList();
        }
    }

    private TextView makeTabButton(String label, int tab) {
        TextView tv = NotebookTheme.makeChipButton(this, label,
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        tv.setOnClickListener(v -> {
            activeTab = tab;
            updateTabStyles();
            refreshList();
        });
        return tv;
    }

    private void updateTabStyles() {
        if (tabClipsBtn == null) return;
        int accent = NotebookTheme.getAccentColor(this);
        styleTab(tabClipsBtn, activeTab == TAB_CLIPS, accent);
        styleTab(tabPinnedBtn, activeTab == TAB_PINNED, accent);
        styleTab(tabNotesBtn, activeTab == TAB_NOTES, accent);
        if (folderBar != null) {
            folderBar.setVisibility(activeTab == TAB_NOTES ? View.VISIBLE : View.GONE);
        }
    }

    private void styleTab(TextView tv, boolean active, int accent) {
        if (active) {
            tv.setTextColor(NotebookTheme.BLACK_PAGE);
            tv.setBackground(NotebookTheme.box(this, accent, accent, 1, 6));
        } else {
            tv.setTextColor(NotebookTheme.INK_WHITE);
            tv.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE_ELEVATED,
                    NotebookTheme.BORDER_SUBTLE, 1, 6));
        }
    }

    private void refreshList() {
        if (listContainer == null) return;
        listContainer.removeAllViews();
        FloatBookDb db = FloatBookDb.getInstance(this);

        if (activeTab == TAB_NOTES) {
            List<NoteItem> notes = db.getNotes(null, noteFolder);
            if (notes.isEmpty()) {
                addEmptyRow("No notes in " + noteFolder + " yet.");
                return;
            }
            for (NoteItem n : notes) {
                addItemRow(n.title, n.content, n.pinned, () -> db.toggleNotePin(n.id));
            }
        } else {
            List<ClipItem> clips = db.getClips(null, activeTab == TAB_PINNED);
            if (clips.isEmpty()) {
                addEmptyRow(activeTab == TAB_PINNED
                        ? "No pinned clips yet — tap ★ on any clip."
                        : "Clipboard history empty — tap +CLIP above.");
                return;
            }
            for (ClipItem c : clips) {
                String label = c.pinned ? "★ CLIP" : "CLIP";
                addItemRow(label, c.content, c.pinned, () -> db.toggleClipPin(c.id));
            }
        }
    }

    private void addEmptyRow(String msg) {
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextColor(NotebookTheme.INK_MUTED);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setPadding(NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 16),
                NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 16));
        listContainer.addView(tv);
    }

    private void addItemRow(String header, String body, boolean pinned, Runnable onPinToggle) {
        int accent = NotebookTheme.getAccentColor(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 7),
                NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 7));
        row.setBackground(NotebookTheme.box(this,
                NotebookTheme.withAlpha(NotebookTheme.SURFACE_ELEVATED, 220),
                pinned ? accent : NotebookTheme.BORDER_SUBTLE, 1, 7));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText(header);
        titleTv.setTextColor(pinned ? accent : NotebookTheme.INK_MUTED);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(titleTv);

        TextView bodyTv = new TextView(this);
        bodyTv.setText(body);
        bodyTv.setTextColor(NotebookTheme.INK_WHITE);
        bodyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        bodyTv.setTypeface(NotebookTheme.getBodyTypeface(this));
        bodyTv.setMaxLines(2);
        bodyTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(bodyTv);

        textCol.setOnClickListener(v -> commitText(body));
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView nlBtn = NotebookTheme.makeChipButton(this, "↵",
                NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
        nlBtn.setOnClickListener(v -> commitText(body + "\n"));
        row.addView(nlBtn);

        addHSpacer(row, 4);

        TextView copyBtn = NotebookTheme.makeChipButton(this, "CP",
                NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
        copyBtn.setOnClickListener(v -> {
            ClipboardEngine.copyToClipboard(this, body, "ime", false);
            statusText.setText("Copied ✓");
        });
        row.addView(copyBtn);

        addHSpacer(row, 4);

        TextView pinBtn = NotebookTheme.makeChipButton(this, pinned ? "★" : "☆",
                pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_MUTED,
                NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
        pinBtn.setOnClickListener(v -> onPinToggle.run());
        row.addView(pinBtn);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = NotebookTheme.dp(this, 6);
        listContainer.addView(row, lp);
    }

    private void commitText(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            Toast.makeText(this, "No active text field", Toast.LENGTH_SHORT).show();
            return;
        }
        ic.commitText(text, 1);
        if (statusText != null) {
            statusText.setText("Inserted ✓");
        }
    }

    private void performContextAction(int id) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.performContextMenuAction(id);
        }
    }

    private void switchKeyboard() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                if (switchToPreviousInputMethod()) return;
            }
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showInputMethodPicker();
            }
        } catch (Exception e) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        }
    }

    private void addBottomAction(LinearLayout bar, String label, float weight, Runnable action) {
        TextView btn = NotebookTheme.makeChipButton(this, label,
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        btn.setPadding(NotebookTheme.dp(this, 4), NotebookTheme.dp(this, 8),
                NotebookTheme.dp(this, 4), NotebookTheme.dp(this, 8));
        btn.setOnClickListener(v -> action.run());
        bar.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight));
    }

    private void addHSpacer(LinearLayout parent, int dp) {
        View s = new View(this);
        parent.addView(s, new LinearLayout.LayoutParams(NotebookTheme.dp(this, dp), 1));
    }
}
