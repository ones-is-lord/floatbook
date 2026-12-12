package com.buddyapps.floatbook;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * About & license page: who made FloatBook, the company, licensing,
 * third-party credits, privacy and what is coming next.
 */
public class AboutActivity extends Activity {

    private static final String LICENSE_TEXT =
            "MIT License\n\n"
            + "Copyright (c) 2026 Donnie Dukes — Black Tiger Computing\n\n"
            + "Permission is hereby granted, free of charge, to any person obtaining a copy\n"
            + "of this software and associated documentation files (the \"Software\"), to deal\n"
            + "in the Software without restriction, including without limitation the rights\n"
            + "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell\n"
            + "copies of the Software, and to permit persons to whom the Software is\n"
            + "furnished to do so, subject to the following conditions:\n\n"
            + "The above copyright notice and this permission notice shall be included in all\n"
            + "copies or substantial portions of the Software.\n\n"
            + "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR\n"
            + "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,\n"
            + "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE\n"
            + "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER\n"
            + "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,\n"
            + "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE\n"
            + "SOFTWARE.";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(NotebookTheme.BLACK_PAGE);
        w.setNavigationBarColor(NotebookTheme.BLACK_PAGE);

        int accent = NotebookTheme.getAccentColor(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(NotebookTheme.BLACK_PAGE);

        // Top margin wordmark, same as the pad.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        header.setPadding(NotebookTheme.dp(this, 18), NotebookTheme.dp(this, 12),
                NotebookTheme.dp(this, 14), NotebookTheme.dp(this, 6));

        TextView wordmark = new TextView(this);
        wordmark.setText("FloatBook");
        wordmark.setTextColor(NotebookTheme.INK_WHITE);
        wordmark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40);
        wordmark.setTypeface(NotebookTheme.getHeadingTypeface(this));
        wordmark.setIncludeFontPadding(false);
        header.addView(wordmark, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView version = new TextView(this);
        version.setText("v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
        version.setTextColor(accent);
        version.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        version.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        header.addView(version);

        root.addView(header);
        root.addView(NotebookTheme.makeDivider(this, accent),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, NotebookTheme.dp(this, 1.5f)));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(new RuledPaperDrawable(this, false, true, 30f, 24f));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(NotebookTheme.dp(this, 30), NotebookTheme.dp(this, 10),
                NotebookTheme.dp(this, 14), NotebookTheme.dp(this, 26));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ABOUT
        addSectionTitle(content, "ABOUT FLOATBOOK");
        LinearLayout about = addCard(content);
        addBody(about, "A dark, inverted notebook for everything you write — quick notes, "
                + "lists, drafts, journal entries and snippets — with a floating pad that "
                + "works over any app and an optional clipboard vault. Every word is ruled "
                + "onto the paper, saved as you type, and exportable to .txt, .md, .json "
                + "and .pdf whenever you want it.");

        // CREDITS
        addSectionTitle(content, "CREDITS");
        LinearLayout credits = addCard(content);
        addInfoRow(credits, "CREATED FOR", "Donnie Dukes");
        addInfoRow(credits, "COMPANY", "Black Tiger Computing");
        addInfoRow(credits, "DESIGN & CODE", "Buddy — on-device AI coding agent\nOpenCode · Big Pickle model");
        addInfoRow(credits, "PROJECT", "FloatBook — inverted ruled notebook");

        // LICENSE
        addSectionTitle(content, "LICENSE");
        LinearLayout lic = addCard(content);
        addBody(lic, "FloatBook is released under the MIT License.");
        addBodyMuted(lic, "Copyright (c) 2026 Donnie Dukes — Black Tiger Computing. "
                + "Free to use, copy, modify and share; keep the copyright notice.");
        TextView viewLicense = NotebookTheme.makeChipButton(this, "READ FULL LICENSE",
                NotebookTheme.BLACK_PAGE, accent, accent);
        viewLicense.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9));
        viewLicense.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("MIT License")
                .setMessage(LICENSE_TEXT)
                .setPositiveButton("CLOSE", null)
                .show());
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = NotebookTheme.dp(this, 8);
        lic.addView(viewLicense, vlp);

        // THIRD PARTY
        addSectionTitle(content, "THIRD-PARTY NOTICES");
        LinearLayout third = addCard(content);
        addBody(third, "Bundled fonts are used under the SIL Open Font License 1.1:");
        addBodyMuted(third, "• Caveat — Impallari Type\n"
                + "• Dancing Script — TypeSETit / Impallari Type\n"
                + "• UnifrakturMaguntia — Unifraktur project\n"
                + "• UnifrakturCook — Unifraktur project");
        addBodyMuted(third, "PDF export uses Android's built-in PdfDocument and StaticLayout. "
                + "Shizuku API (optional) is provided by Rikka under its own license.");

        // PRIVACY
        addSectionTitle(content, "PRIVACY & DATA");
        LinearLayout priv = addCard(content);
        addBody(priv, "No accounts, no analytics, no network calls for your notes. "
                + "Everything is stored in the app's private database on this phone; "
                + "files leave only when you export them, and only to the folder you pick.");
        addBodyMuted(priv, "Optional permissions: overlay (floating pad), accessibility "
                + "(paste into fields), keyboard (IME), notifications and storage access "
                + "for exports.");

        // UPCOMING
        addSectionTitle(content, "UPCOMING");
        LinearLayout next = addCard(content);
        addBody(next, "Two additions are on the way:");
        addBodyMuted(next, "1. Search across every page and tab, with tags and filters.\n"
                + "2. Home-screen quick-note widget and print-ready PDF page layouts.");

        addSectionTitle(content, "PROJECT FILES");
        LinearLayout files = addCard(content);
        addBodyMuted(files, "Source code, README, docs, changelog and full license are kept "
                + "together in the floatbook-repo folder in your Downloads, and bundled with "
                + "this build's documentation set.");

        TextView back = NotebookTheme.makeChipButton(this, "BACK TO FLOATBOOK",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        back.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 12),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 12));
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = NotebookTheme.dp(this, 18);
        content.addView(back, blp);

        setContentView(root);
    }

    private void addSectionTitle(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(NotebookTheme.getAccentColor(this));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(0, NotebookTheme.dp(this, 16), 0, NotebookTheme.dp(this, 5));
        parent.addView(tv);
    }

    private LinearLayout addCard(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE,
                NotebookTheme.BORDER_SUBTLE, 1, 10));
        card.setPadding(NotebookTheme.dp(this, 13), NotebookTheme.dp(this, 12),
                NotebookTheme.dp(this, 13), NotebookTheme.dp(this, 12));
        parent.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private void addBody(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(NotebookTheme.INK_WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setLineSpacing(NotebookTheme.dp(this, 2), 1.0f);
        parent.addView(tv);
    }

    private void addBodyMuted(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(NotebookTheme.INK_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setLineSpacing(NotebookTheme.dp(this, 2), 1.0f);
        tv.setPadding(0, NotebookTheme.dp(this, 6), 0, 0);
        parent.addView(tv);
    }

    private void addInfoRow(LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, NotebookTheme.dp(this, 5), 0, NotebookTheme.dp(this, 5));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(NotebookTheme.INK_MUTED);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        l.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        row.addView(l);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(NotebookTheme.INK_WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        v.setLineSpacing(NotebookTheme.dp(this, 2), 1.0f);
        row.addView(v);

        parent.addView(row);
    }
}
