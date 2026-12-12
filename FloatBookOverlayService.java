package com.buddyapps.floatbook;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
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

public class FloatBookOverlayService extends Service
        implements FloatBookDb.DataListener, ShizukuBridge.StatusListener {

    public static final String ACTION_START = "com.buddyapps.floatbook.OVERLAY_START";
    public static final String ACTION_STOP = "com.buddyapps.floatbook.OVERLAY_STOP";
    public static final String ACTION_TOGGLE_PANEL = "com.buddyapps.floatbook.OVERLAY_TOGGLE";
    public static final String ACTION_SWITCH_TRIGGER = "com.buddyapps.floatbook.OVERLAY_SWITCH_TRIGGER";
    public static final String ACTION_REFRESH_THEME = "com.buddyapps.floatbook.OVERLAY_REFRESH_THEME";

    private static final String CHANNEL_ID = "floatbook_overlay";
    private static final int NOTIF_ID = 1001;
    private static final int OVERLAY_LIST_CAP = 40;
    private static final long BG_CLIP_POLL_MS = 4500L;

    private static final int TAB_CLIPS = 0;
    private static final int TAB_PAD = 1;
    private static final int TAB_NOTES = 2;
    private static final int TAB_DEV = 3;

    private static volatile boolean running = false;

    public static boolean isRunning() {
        return running;
    }

    private WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View triggerView;
    private WindowManager.LayoutParams triggerParams;

    private FrameLayout panelRoot;
    private WindowManager.LayoutParams panelParams;
    private boolean panelVisible = false;
    private boolean panelFocusable = false;
    private boolean screenInteractive = true;

    private int activeTab = TAB_CLIPS;
    private String searchQuery = "";
    private String devOutputText = "";
    private boolean showAllClips = false;
    private boolean showAllNotes = false;

    // Active open page draft debouncer
    private OpenPage currentPadPage = null;
    private Runnable pendingDraftSave = null;
    private View closeConfirmOverlay = null;

    // Panel UI refs (cleared completely on collapse to keep RAM ultra-light)
    private TextView tabClips, tabPad, tabNotes, tabDev;
    private TextView modeSwitchBtn, focusIndicatorBtn;
    private LinearLayout panelBody;

    private final Runnable bgClipWatcher = new Runnable() {
        @Override
        public void run() {
            if (!running || !screenInteractive) return;
            try {
                if (ShizukuBridge.isReady() && Prefs.isShizukuBgWatch(FloatBookOverlayService.this)) {
                    String text = ShizukuBridge.readClipboardSync();
                    if (!TextUtils.isEmpty(text)) {
                        FloatBookDb.getInstance(FloatBookOverlayService.this).recordClip(text, "shizuku-bg");
                    }
                }
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, BG_CLIP_POLL_MS);
        }
    };

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String a = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                screenInteractive = false;
                handler.removeCallbacks(bgClipWatcher);
            } else if (Intent.ACTION_SCREEN_ON.equals(a)) {
                screenInteractive = true;
                handler.removeCallbacks(bgClipWatcher);
                handler.postDelayed(bgClipWatcher, 1500);
            }
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        screenInteractive = pm == null || pm.isInteractive();

        ShizukuBridge.init(this);
        ShizukuBridge.addListener(this);
        FloatBookDb.getInstance(this).addListener(this);
        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification());
        Prefs.setOverlayWanted(this, true);
        createTriggerView();

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenReceiver, f);
        }

        if (screenInteractive) {
            handler.postDelayed(bgClipWatcher, 2000);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            Prefs.setOverlayWanted(this, false);
            stopSelf();
            return START_NOT_STICKY;
        } else if (ACTION_TOGGLE_PANEL.equals(action)) {
            if (panelVisible) collapsePanel();
            else expandPanel();
        } else if (ACTION_SWITCH_TRIGGER.equals(action)) {
            toggleTriggerStyle();
        } else if (ACTION_REFRESH_THEME.equals(action)) {
            rebuildViews();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        flushPendingDraft();
        handler.removeCallbacksAndMessages(null);
        try {
            unregisterReceiver(screenReceiver);
        } catch (Exception ignored) {
        }
        FloatBookDb.getInstance(this).removeListener(this);
        ShizukuBridge.removeListener(this);
        removeTriggerView();
        removePanelView();
        super.onDestroy();
    }

    @Override
    public void onDataChanged() {
        if (panelVisible && (activeTab == TAB_CLIPS || activeTab == TAB_NOTES)) {
            renderPanelBody();
        }
    }

    @Override
    public void onShizukuStatusChanged() {
        if (panelVisible && activeTab == TAB_DEV) {
            renderPanelBody();
        }
    }

    private void rebuildViews() {
        boolean wasOpen = panelVisible;
        removePanelView();
        removeTriggerView();
        createTriggerView();
        if (wasOpen) expandPanel();
    }

    private void toggleTriggerStyle() {
        String next = Prefs.MODE_BUBBLE.equals(Prefs.getTriggerMode(this))
                ? Prefs.MODE_EDGE : Prefs.MODE_BUBBLE;
        Prefs.setTriggerMode(this, next);
        removeTriggerView();
        createTriggerView();
        if (modeSwitchBtn != null) {
            modeSwitchBtn.setText(Prefs.MODE_BUBBLE.equals(next) ? "EDGE" : "BUBBLE");
        }
        Toast.makeText(this,
                Prefs.MODE_BUBBLE.equals(next) ? "Switched to Floating Bubble" : "Switched to Edge Tab",
                Toast.LENGTH_SHORT).show();
    }

    private DisplayMetrics getMetrics() {
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        return dm;
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void createTriggerView() {
        if (triggerView != null || !Settings.canDrawOverlays(this)) return;
        DisplayMetrics dm = getMetrics();
        boolean isBubble = Prefs.MODE_BUBBLE.equals(Prefs.getTriggerMode(this));
        int accent = NotebookTheme.getAccentColor(this);

        if (isBubble) {
            int size = NotebookTheme.dp(this, 50);
            triggerView = new BubbleTriggerView(this, accent);
            triggerParams = new WindowManager.LayoutParams(
                    size, size, overlayType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            triggerParams.gravity = Gravity.TOP | Gravity.START;
            triggerParams.x = Prefs.getBubbleX(this, dm.widthPixels - size - NotebookTheme.dp(this, 8));
            triggerParams.y = Prefs.getTriggerY(this, dm.heightPixels / 3);
        } else {
            int w = NotebookTheme.dp(this, 20);
            int h = NotebookTheme.dp(this, 76);
            boolean rightSide = !"left".equals(Prefs.getEdgeSide(this));
            triggerView = new EdgeTriggerView(this, accent, rightSide);
            triggerParams = new WindowManager.LayoutParams(
                    w, h, overlayType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            triggerParams.gravity = Gravity.TOP | Gravity.START;
            triggerParams.x = rightSide ? (dm.widthPixels - w) : 0;
            triggerParams.y = Prefs.getTriggerY(this, dm.heightPixels / 3);
        }

        attachTriggerTouch(isBubble, dm);
        wm.addView(triggerView, triggerParams);
    }

    private void attachTriggerTouch(boolean isBubble, DisplayMetrics dm) {
        triggerView.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;
            long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = triggerParams.x;
                        startY = triggerParams.y;
                        moved = false;
                        downTime = System.currentTimeMillis();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true;
                        int newY = Math.max(NotebookTheme.dp(FloatBookOverlayService.this, 40),
                                Math.min(dm.heightPixels - triggerParams.height - NotebookTheme.dp(FloatBookOverlayService.this, 40),
                                        startY + (int) dy));
                        triggerParams.y = newY;
                        if (isBubble) {
                            triggerParams.x = Math.max(0,
                                    Math.min(dm.widthPixels - triggerParams.width, startX + (int) dx));
                        } else {
                            if (e.getRawX() < dm.widthPixels * 0.35f && !"left".equals(Prefs.getEdgeSide(FloatBookOverlayService.this))) {
                                Prefs.setEdgeSide(FloatBookOverlayService.this, "left");
                                triggerParams.x = 0;
                                if (triggerView instanceof EdgeTriggerView) {
                                    ((EdgeTriggerView) triggerView).setRightSide(false);
                                }
                            } else if (e.getRawX() > dm.widthPixels * 0.65f && "left".equals(Prefs.getEdgeSide(FloatBookOverlayService.this))) {
                                Prefs.setEdgeSide(FloatBookOverlayService.this, "right");
                                triggerParams.x = dm.widthPixels - triggerParams.width;
                                if (triggerView instanceof EdgeTriggerView) {
                                    ((EdgeTriggerView) triggerView).setRightSide(true);
                                }
                            }
                        }
                        try {
                            wm.updateViewLayout(triggerView, triggerParams);
                        } catch (Exception ignored) {
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        Prefs.setTriggerY(FloatBookOverlayService.this, triggerParams.y);
                        if (isBubble) {
                            boolean snapRight = (triggerParams.x + triggerParams.width / 2) >= dm.widthPixels / 2;
                            triggerParams.x = snapRight
                                    ? dm.widthPixels - triggerParams.width - NotebookTheme.dp(FloatBookOverlayService.this, 6)
                                    : NotebookTheme.dp(FloatBookOverlayService.this, 6);
                            Prefs.setBubbleX(FloatBookOverlayService.this, triggerParams.x);
                            try {
                                wm.updateViewLayout(triggerView, triggerParams);
                            } catch (Exception ignored) {
                            }
                        }
                        if (!moved) {
                            if (System.currentTimeMillis() - downTime > 550) {
                                toggleTriggerStyle();
                            } else {
                                expandPanel();
                            }
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void removeTriggerView() {
        if (triggerView != null) {
            try {
                wm.removeView(triggerView);
            } catch (Exception ignored) {
            }
            triggerView = null;
        }
    }

    private void expandPanel() {
        if (panelVisible || !Settings.canDrawOverlays(this)) return;

        ClipboardEngine.syncFromClipboard(this, "overlay");
        if (triggerView != null) triggerView.setVisibility(View.GONE);

        DisplayMetrics dm = getMetrics();
        int pw = Math.min(NotebookTheme.dp(this, 345), (int) (dm.widthPixels * 0.91f));
        int ph = Math.min(NotebookTheme.dp(this, 480), (int) (dm.heightPixels * 0.64f));

        panelRoot = buildPanelLayout();
        panelFocusable = false;
        panelParams = new WindowManager.LayoutParams(
                pw, ph, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        int defX = (dm.widthPixels - pw) / 2;
        int defY = Math.max(NotebookTheme.dp(this, 48), (dm.heightPixels - ph) / 3);
        panelParams.x = Math.max(0, Math.min(dm.widthPixels - pw, Prefs.getPanelX(this, defX)));
        panelParams.y = Math.max(NotebookTheme.dp(this, 24), Math.min(dm.heightPixels - ph, Prefs.getPanelY(this, defY)));

        wm.addView(panelRoot, panelParams);
        panelVisible = true;
        renderPanelBody();
    }

    private void collapsePanel() {
        if (!panelVisible) return;
        flushPendingDraft();
        hideKeyboard();
        removePanelView();
        panelVisible = false;
        panelFocusable = false;
        if (triggerView != null) triggerView.setVisibility(View.VISIBLE);
    }

    private void removePanelView() {
        if (panelRoot != null) {
            try {
                wm.removeView(panelRoot);
            } catch (Exception ignored) {
            }
            panelRoot = null;
        }
        // Release all UI references immediately so collapsed overlay uses virtually 0 RAM
        panelBody = null;
        tabClips = null;
        tabPad = null;
        tabNotes = null;
        tabDev = null;
        modeSwitchBtn = null;
        focusIndicatorBtn = null;
        closeConfirmOverlay = null;
        currentPadPage = null;
    }

    private void setPanelFocusable(boolean focusable) {
        if (!panelVisible || panelRoot == null || panelFocusable == focusable) return;
        panelFocusable = focusable;
        if (focusable) {
            panelParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        } else {
            panelParams.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            hideKeyboard();
        }
        try {
            wm.updateViewLayout(panelRoot, panelParams);
        } catch (Exception ignored) {
        }
        updateFocusBadge();
    }

    private void updateFocusBadge() {
        if (focusIndicatorBtn == null) return;
        int accent = NotebookTheme.getAccentColor(this);
        if (panelFocusable) {
            focusIndicatorBtn.setText("⌨ ON");
            focusIndicatorBtn.setTextColor(NotebookTheme.BLACK_PAGE);
            focusIndicatorBtn.setBackground(NotebookTheme.box(this, accent, accent, 1, 5));
        } else {
            focusIndicatorBtn.setText("PASTE");
            focusIndicatorBtn.setTextColor(NotebookTheme.INK_SECONDARY);
            focusIndicatorBtn.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE_ELEVATED,
                    NotebookTheme.BORDER_SUBTLE, 1, 5));
        }
    }

    private void hideKeyboard() {
        try {
            if (panelRoot != null) {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(panelRoot.getWindowToken(), 0);
            }
        } catch (Exception ignored) {
        }
    }

    private void focusInput(EditText et) {
        setPanelFocusable(true);
        et.post(() -> {
            et.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private FrameLayout buildPanelLayout() {
        int accent = NotebookTheme.getAccentColor(this);
        FrameLayout frame = new FrameLayout(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new RuledPaperDrawable(this, true, true, 28f, 22f));
        root.setPadding(NotebookTheme.dp(this, 3), NotebookTheme.dp(this, 3),
                NotebookTheme.dp(this, 3), NotebookTheme.dp(this, 3));

        // Draggable Header Bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(NotebookTheme.SURFACE);
        header.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 7),
                NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 7));

        TextView titleTv = new TextView(this);
        titleTv.setText("FloatBook");
        titleTv.setTextColor(NotebookTheme.INK_WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        titleTv.setTypeface(NotebookTheme.getHeadingTypeface(this));
        titleTv.setIncludeFontPadding(false);
        titleTv.setSingleLine(true);
        header.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        focusIndicatorBtn = NotebookTheme.makeChipButton(this, "PASTE",
                NotebookTheme.INK_SECONDARY, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        focusIndicatorBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        focusIndicatorBtn.setOnClickListener(v -> setPanelFocusable(!panelFocusable));
        header.addView(focusIndicatorBtn);
        addHSpacer(header, 5);

        modeSwitchBtn = NotebookTheme.makeChipButton(this,
                Prefs.MODE_BUBBLE.equals(Prefs.getTriggerMode(this)) ? "EDGE" : "BUBBLE",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        modeSwitchBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        modeSwitchBtn.setOnClickListener(v -> toggleTriggerStyle());
        header.addView(modeSwitchBtn);
        addHSpacer(header, 5);

        TextView appBtn = NotebookTheme.makeChipButton(this, "APP",
                accent, NotebookTheme.SURFACE_ELEVATED, accent);
        appBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        appBtn.setOnClickListener(v -> {
            collapsePanel();
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });
        header.addView(appBtn);
        addHSpacer(header, 5);

        TextView closeBtn = NotebookTheme.makeChipButton(this, "—",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        closeBtn.setOnClickListener(v -> collapsePanel());
        header.addView(closeBtn);

        attachPanelDrag(header);
        root.addView(header);

        // Tabs Bar
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        tabs.setPadding(NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 5),
                NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 5));

        tabClips = makeTab("CLIPS", TAB_CLIPS);
        tabPad = makeTab("PAD", TAB_PAD);
        tabNotes = makeTab("SAVED", TAB_NOTES);
        tabDev = makeTab("DEV", TAB_DEV);

        tabs.addView(tabClips, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(tabs, 5);
        tabs.addView(tabPad, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(tabs, 5);
        tabs.addView(tabNotes, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(tabs, 5);
        tabs.addView(tabDev, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        root.addView(tabs);

        root.addView(NotebookTheme.makeDivider(this, NotebookTheme.BORDER_SUBTLE),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        panelBody = new LinearLayout(this);
        panelBody.setOrientation(LinearLayout.VERTICAL);
        panelBody.setBackgroundColor(NotebookTheme.BLACK_PAGE);
        panelBody.setPadding(NotebookTheme.dp(this, 26), NotebookTheme.dp(this, 6),
                NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 8));
        root.addView(panelBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        frame.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        updateTabVisuals();
        updateFocusBadge();
        return frame;
    }

    private void attachPanelDrag(View dragHandle) {
        final DisplayMetrics dm = getMetrics();
        dragHandle.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = panelParams.x;
                        startY = panelParams.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int nx = Math.max(0, Math.min(dm.widthPixels - panelParams.width,
                                startX + (int) (e.getRawX() - downX)));
                        int ny = Math.max(NotebookTheme.dp(FloatBookOverlayService.this, 20),
                                Math.min(dm.heightPixels - panelParams.height,
                                        startY + (int) (e.getRawY() - downY)));
                        panelParams.x = nx;
                        panelParams.y = ny;
                        try {
                            wm.updateViewLayout(panelRoot, panelParams);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        Prefs.setPanelPos(FloatBookOverlayService.this, panelParams.x, panelParams.y);
                        return true;
                }
                return false;
            }
        });
    }

    private TextView makeTab(String title, int tabIdx) {
        TextView tv = NotebookTheme.makeChipButton(this, title,
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setOnClickListener(v -> {
            flushPendingDraft();
            activeTab = tabIdx;
            if (tabIdx == TAB_CLIPS || tabIdx == TAB_NOTES) {
                setPanelFocusable(false);
            }
            updateTabVisuals();
            renderPanelBody();
        });
        return tv;
    }

    private void updateTabVisuals() {
        int accent = NotebookTheme.getAccentColor(this);
        styleTab(tabClips, activeTab == TAB_CLIPS, accent);
        styleTab(tabPad, activeTab == TAB_PAD, accent);
        styleTab(tabNotes, activeTab == TAB_NOTES, accent);
        styleTab(tabDev, activeTab == TAB_DEV, accent);
    }

    private void styleTab(TextView tv, boolean active, int accent) {
        if (tv == null) return;
        if (active) {
            tv.setTextColor(NotebookTheme.BLACK_PAGE);
            tv.setBackground(NotebookTheme.box(this, accent, accent, 1, 6));
        } else {
            tv.setTextColor(NotebookTheme.INK_WHITE);
            tv.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE_ELEVATED,
                    NotebookTheme.BORDER_SUBTLE, 1, 6));
        }
    }

    private void renderPanelBody() {
        if (panelBody == null) return;
        panelBody.removeAllViews();

        if (activeTab == TAB_CLIPS) {
            renderClipsTab();
        } else if (activeTab == TAB_PAD) {
            renderPadTab();
        } else if (activeTab == TAB_NOTES) {
            renderSavedNotesTab();
        } else if (activeTab == TAB_DEV) {
            renderDevTab();
        }
    }

    // =========================================================================
    // PAD TAB: MULTI-PAGE PERSISTENT NOTEBOOK WITH CLOSE-SAVE PROMPT
    // =========================================================================

    private void renderPadTab() {
        int accent = NotebookTheme.getAccentColor(this);
        FloatBookDb db = FloatBookDb.getInstance(this);
        List<OpenPage> pages = db.getOpenPages();
        if (pages.isEmpty()) {
            currentPadPage = db.ensureAtLeastOneOpenPage();
            pages = db.getOpenPages();
        } else {
            long activeId = Prefs.getActiveTabId(this);
            currentPadPage = null;
            for (OpenPage p : pages) {
                if (p.tabId == activeId) {
                    currentPadPage = p;
                    break;
                }
            }
            if (currentPadPage == null) {
                currentPadPage = pages.get(0);
                Prefs.setActiveTabId(this, currentPadPage.tabId);
            }
        }

        // Horizontal Page Tab Strip
        HorizontalScrollView hScroll = new HorizontalScrollView(this);
        hScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabStrip = new LinearLayout(this);
        tabStrip.setOrientation(LinearLayout.HORIZONTAL);
        tabStrip.setGravity(Gravity.CENTER_VERTICAL);

        for (int i = 0; i < pages.size(); i++) {
            final OpenPage p = pages.get(i);
            final boolean active = p.tabId == currentPadPage.tabId;

            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(NotebookTheme.dp(this, 7), NotebookTheme.dp(this, 4),
                    NotebookTheme.dp(this, 5), NotebookTheme.dp(this, 4));
            chip.setBackground(NotebookTheme.box(this,
                    active ? accent : NotebookTheme.SURFACE_ELEVATED,
                    active ? accent : NotebookTheme.BORDER_SUBTLE, 1, 6));

            TextView lbl = new TextView(this);
            lbl.setText(p.displayLabel(i + 1));
            lbl.setTextColor(active ? NotebookTheme.BLACK_PAGE : NotebookTheme.INK_WHITE);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            lbl.setTypeface(Typeface.DEFAULT_BOLD);
            lbl.setOnClickListener(v -> {
                flushPendingDraft();
                Prefs.setActiveTabId(this, p.tabId);
                renderPanelBody();
            });
            chip.addView(lbl);

            addHSpacer(chip, 5);

            TextView xBtn = new TextView(this);
            xBtn.setText("×");
            xBtn.setTextColor(active ? NotebookTheme.BLACK_PAGE : NotebookTheme.ACCENT_CRIMSON);
            xBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            xBtn.setTypeface(Typeface.DEFAULT_BOLD);
            xBtn.setPadding(NotebookTheme.dp(this, 3), 0, NotebookTheme.dp(this, 2), 0);
            xBtn.setOnClickListener(v -> handleClosePageRequest(p));
            chip.addView(xBtn);

            tabStrip.addView(chip);
            addHSpacer(tabStrip, 4);
        }

        TextView addPageBtn = NotebookTheme.makeChipButton(this, "+",
                NotebookTheme.BLACK_PAGE, NotebookTheme.INK_WHITE, NotebookTheme.INK_WHITE);
        addPageBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        addPageBtn.setPadding(NotebookTheme.dp(this, 9), NotebookTheme.dp(this, 4),
                NotebookTheme.dp(this, 9), NotebookTheme.dp(this, 4));
        addPageBtn.setOnClickListener(v -> {
            flushPendingDraft();
            db.openNoteInTab(null);
            renderPanelBody();
        });
        tabStrip.addView(addPageBtn);

        hScroll.addView(tabStrip);
        panelBody.addView(hScroll);

        // Folder + From Clip row
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        metaRow.setPadding(0, NotebookTheme.dp(this, 5), 0, 0);

        final OpenPage activePage = currentPadPage;
        final String[] folders = {"Notes", "Snippets", "Debug", "Scratch"};
        TextView folderBtn = NotebookTheme.makeChipButton(this, activePage.folder,
                accent, NotebookTheme.SURFACE_ELEVATED, accent);
        folderBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        folderBtn.setOnClickListener(v -> {
            int idx = 0;
            for (int i = 0; i < folders.length; i++) {
                if (folders[i].equals(activePage.folder)) {
                    idx = (i + 1) % folders.length;
                    break;
                }
            }
            activePage.folder = folders[idx];
            activePage.dirty = true;
            folderBtn.setText(activePage.folder);
            db.updateOpenPageDraft(activePage);
        });
        metaRow.addView(folderBtn);
        addHSpacer(metaRow, 6);

        TextView pinBtn = NotebookTheme.makeChipButton(this, activePage.pinned ? "★ PIN" : "☆ PIN",
                activePage.pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_MUTED,
                NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        pinBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        pinBtn.setOnClickListener(v -> {
            activePage.pinned = !activePage.pinned;
            activePage.dirty = true;
            pinBtn.setText(activePage.pinned ? "★ PIN" : "☆ PIN");
            pinBtn.setTextColor(activePage.pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_MUTED);
            db.updateOpenPageDraft(activePage);
        });
        metaRow.addView(pinBtn);

        View sp = new View(this);
        metaRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView fromClipBtn = NotebookTheme.makeChipButton(this, "+ CLIP IN",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        fromClipBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        metaRow.addView(fromClipBtn);
        panelBody.addView(metaRow);

        EditText titleEt = makeOverlayInput("Page title…", activePage.title, 1);
        titleEt.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = NotebookTheme.dp(this, 5);
        panelBody.addView(titleEt, tlp);

        RuledEditText bodyEt = new RuledEditText(this);
        bodyEt.notebookStyle(17f, true, false);
        bodyEt.setHint("Write here (auto-persists across reboots)…");
        bodyEt.setHintTextColor(NotebookTheme.INK_MUTED);
        bodyEt.setText(activePage.content);
        bodyEt.setTextColor(NotebookTheme.INK_WHITE);
        bodyEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.getBodyTextSize(this));
        bodyEt.setTypeface(NotebookTheme.getBodyTypeface(this));
        bodyEt.setLineSpacing(NotebookTheme.dp(this, 3), 1.0f);
        bodyEt.setGravity(Gravity.TOP | Gravity.START);
        bodyEt.setSingleLine(false);
        bodyEt.setPadding(NotebookTheme.dp(this, 21), NotebookTheme.dp(this, 4),
                NotebookTheme.dp(this, 4), NotebookTheme.dp(this, 6));
        bodyEt.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                focusInput(bodyEt);
            }
            return false;
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        blp.topMargin = NotebookTheme.dp(this, 5);
        panelBody.addView(bodyEt, blp);

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                activePage.title = titleEt.getText().toString();
                activePage.content = bodyEt.getText().toString();
                activePage.dirty = true;
                scheduleDraftSave(activePage);
            }
        };
        titleEt.addTextChangedListener(watcher);
        bodyEt.addTextChangedListener(watcher);

        fromClipBtn.setOnClickListener(v -> {
            String cur = ClipboardEngine.readCurrentClipboard(this);
            if (!TextUtils.isEmpty(cur)) {
                bodyEt.append(cur);
            } else {
                Toast.makeText(this, "Clipboard empty — tap +GRAB in Clips", Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, NotebookTheme.dp(this, 6), 0, 0);

        TextView saveBtn = NotebookTheme.makeChipButton(this, "SAVE",
                NotebookTheme.BLACK_PAGE, accent, accent);
        saveBtn.setOnClickListener(v -> {
            flushPendingDraft();
            activePage.title = titleEt.getText().toString();
            activePage.content = bodyEt.getText().toString();
            db.saveOpenPageToNotes(activePage);
            setPanelFocusable(false);
            renderPanelBody();
            Toast.makeText(this, "Saved ✓", Toast.LENGTH_SHORT).show();
        });
        bottom.addView(saveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(bottom, 5);

        TextView copyBtn = NotebookTheme.makeChipButton(this, "COPY",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        copyBtn.setOnClickListener(v ->
                ClipboardEngine.copyToClipboard(this, bodyEt.getText().toString(), "pad", true));
        bottom.addView(copyBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(bottom, 5);

        TextView pasteBtn = NotebookTheme.makeChipButton(this, "PASTE OUT",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, accent);
        pasteBtn.setOnClickListener(v -> {
            String text = bodyEt.getText().toString();
            if (!text.isEmpty()) {
                ClipboardEngine.pasteIntoTargetApp(this, text,
                        Prefs.isAutoCollapseOnPaste(this) ? this::collapsePanel : () -> setPanelFocusable(false));
            }
        });
        bottom.addView(pasteBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f));
        panelBody.addView(bottom);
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
            closeTabAndRefresh(page.tabId);
            return;
        }
        showOverlayCloseConfirm(page);
    }

    private void showOverlayCloseConfirm(OpenPage page) {
        if (panelRoot == null) return;
        dismissOverlayCloseConfirm();
        setPanelFocusable(false);

        int accent = NotebookTheme.getAccentColor(this);
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xD8000000);
        scrim.setClickable(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(NotebookTheme.dp(this, 14), NotebookTheme.dp(this, 14),
                NotebookTheme.dp(this, 14), NotebookTheme.dp(this, 14));
        box.setBackground(NotebookTheme.box(this, NotebookTheme.BLACK_PAGE,
                NotebookTheme.INK_WHITE, 2, 10));

        TextView title = new TextView(this);
        title.setText("Close Unsaved Page?");
        title.setTextColor(NotebookTheme.INK_WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);

        TextView msg = new TextView(this);
        msg.setText("Save \"" + page.displayLabel(1) + "\" to Notes before closing, or delete this draft?");
        msg.setTextColor(NotebookTheme.INK_SECONDARY);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        msg.setPadding(0, NotebookTheme.dp(this, 6), 0, NotebookTheme.dp(this, 12));
        box.addView(msg);

        TextView saveCloseBtn = NotebookTheme.makeChipButton(this, "SAVE & CLOSE",
                NotebookTheme.BLACK_PAGE, accent, accent);
        saveCloseBtn.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9));
        saveCloseBtn.setOnClickListener(v -> {
            FloatBookDb.getInstance(this).saveOpenPageToNotes(page);
            dismissOverlayCloseConfirm();
            closeTabAndRefresh(page.tabId);
            Toast.makeText(this, "Saved & closed ✓", Toast.LENGTH_SHORT).show();
        });
        box.addView(saveCloseBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View sp1 = new View(this);
        box.addView(sp1, new LinearLayout.LayoutParams(1, NotebookTheme.dp(this, 6)));

        TextView discardBtn = NotebookTheme.makeChipButton(this, "DELETE WITHOUT SAVING",
                NotebookTheme.INK_WHITE, NotebookTheme.ACCENT_CRIMSON, NotebookTheme.ACCENT_CRIMSON);
        discardBtn.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 9));
        discardBtn.setOnClickListener(v -> {
            dismissOverlayCloseConfirm();
            closeTabAndRefresh(page.tabId);
        });
        box.addView(discardBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View sp2 = new View(this);
        box.addView(sp2, new LinearLayout.LayoutParams(1, NotebookTheme.dp(this, 6)));

        TextView cancelBtn = NotebookTheme.makeChipButton(this, "KEEP OPEN",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        cancelBtn.setPadding(NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 8),
                NotebookTheme.dp(this, 10), NotebookTheme.dp(this, 8));
        cancelBtn.setOnClickListener(v -> dismissOverlayCloseConfirm());
        box.addView(cancelBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                NotebookTheme.dp(this, 260), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        scrim.addView(box, blp);

        closeConfirmOverlay = scrim;
        panelRoot.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void dismissOverlayCloseConfirm() {
        if (closeConfirmOverlay != null && panelRoot != null) {
            panelRoot.removeView(closeConfirmOverlay);
            closeConfirmOverlay = null;
        }
    }

    private void closeTabAndRefresh(long tabId) {
        FloatBookDb db = FloatBookDb.getInstance(this);
        db.closeOpenPage(tabId);
        db.ensureAtLeastOneOpenPage();
        renderPanelBody();
    }

    // =========================================================================
    // CLIPS TAB
    // =========================================================================

    private void renderClipsTab() {
        int accent = NotebookTheme.getAccentColor(this);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        EditText searchEt = makeOverlayInput("Filter clips…", searchQuery, 1);
        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s.toString();
                populateClipsList();
            }
        });
        bar.addView(searchEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(bar, 6);

        TextView grabBtn = NotebookTheme.makeChipButton(this, "+ GRAB",
                NotebookTheme.BLACK_PAGE, accent, accent);
        grabBtn.setOnClickListener(v -> {
            String cur = ClipboardEngine.readCurrentClipboard(this);
            if (!TextUtils.isEmpty(cur)) {
                FloatBookDb.getInstance(this).recordClip(cur, "grab");
                Toast.makeText(this, "Clipboard captured ✓", Toast.LENGTH_SHORT).show();
            } else {
                Intent i = new Intent(this, ClipboardSyncActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        });
        bar.addView(grabBtn);
        panelBody.addView(bar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setTag("clips_list");
        list.setPadding(0, NotebookTheme.dp(this, 6), 0, NotebookTheme.dp(this, 6));
        scroll.addView(list);
        panelBody.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        populateClipsList();
    }

    private void populateClipsList() {
        LinearLayout list = panelBody != null ? panelBody.findViewWithTag("clips_list") : null;
        if (list == null) return;
        list.removeAllViews();

        FloatBookDb db = FloatBookDb.getInstance(this);
        List<ClipItem> clips = db.getClips(searchQuery, false);
        if (clips.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No clips yet. Copy anything or tap + GRAB.");
            empty.setTextColor(NotebookTheme.INK_MUTED);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.setPadding(0, NotebookTheme.dp(this, 16), 0, 0);
            list.addView(empty);
            return;
        }

        int accent = NotebookTheme.getAccentColor(this);
        int limit = showAllClips ? clips.size() : Math.min(clips.size(), OVERLAY_LIST_CAP);
        for (int i = 0; i < limit; i++) {
            ClipItem c = clips.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 7),
                    NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 7));
            card.setBackground(NotebookTheme.box(this,
                    NotebookTheme.withAlpha(NotebookTheme.SURFACE_ELEVATED, 230),
                    c.pinned ? accent : NotebookTheme.BORDER_SUBTLE, 1, 7));

            TextView contentTv = new TextView(this);
            contentTv.setText(c.content);
            contentTv.setTextColor(NotebookTheme.INK_WHITE);
            contentTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            contentTv.setTypeface(NotebookTheme.getBodyTypeface(this));
            contentTv.setMaxLines(3);
            contentTv.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(contentTv);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            actions.setPadding(0, NotebookTheme.dp(this, 6), 0, 0);

            TextView pasteBtn = NotebookTheme.makeChipButton(this, "PASTE",
                    NotebookTheme.BLACK_PAGE, accent, accent);
            pasteBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            pasteBtn.setOnClickListener(v -> {
                db.bumpClipUsed(c.id);
                ClipboardEngine.pasteIntoTargetApp(this, c.content,
                        Prefs.isAutoCollapseOnPaste(this) ? this::collapsePanel : () -> setPanelFocusable(false));
            });
            actions.addView(pasteBtn);
            addHSpacer(actions, 5);

            TextView copyBtn = NotebookTheme.makeChipButton(this, "COPY",
                    NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            copyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            copyBtn.setOnClickListener(v -> {
                db.bumpClipUsed(c.id);
                ClipboardEngine.copyToClipboard(this, c.content, "overlay", true);
            });
            actions.addView(copyBtn);
            addHSpacer(actions, 5);

            TextView toPadBtn = NotebookTheme.makeChipButton(this, "→PAD",
                    NotebookTheme.INK_SECONDARY, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            toPadBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            toPadBtn.setOnClickListener(v -> {
                OpenPage p = db.openNoteInTab(null);
                p.content = c.content;
                p.dirty = true;
                db.updateOpenPageDraft(p);
                activeTab = TAB_PAD;
                updateTabVisuals();
                renderPanelBody();
            });
            actions.addView(toPadBtn);

            View sp = new View(this);
            actions.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

            TextView pinBtn = NotebookTheme.makeChipButton(this, c.pinned ? "★" : "☆",
                    c.pinned ? NotebookTheme.ACCENT_AMBER : NotebookTheme.INK_MUTED,
                    NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            pinBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            pinBtn.setOnClickListener(v -> db.toggleClipPin(c.id));
            actions.addView(pinBtn);
            addHSpacer(actions, 4);

            TextView delBtn = NotebookTheme.makeChipButton(this, "×",
                    NotebookTheme.ACCENT_CRIMSON, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            delBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            delBtn.setOnClickListener(v -> db.deleteClip(c.id));
            actions.addView(delBtn);

            card.addView(actions);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = NotebookTheme.dp(this, 6);
            list.addView(card, lp);
        }

        if (!showAllClips && clips.size() > OVERLAY_LIST_CAP) {
            TextView more = NotebookTheme.makeChipButton(this,
                    "Show all " + clips.size() + " clips",
                    NotebookTheme.INK_SECONDARY, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
            more.setOnClickListener(v -> {
                showAllClips = true;
                populateClipsList();
            });
            list.addView(more);
        }
    }

    // =========================================================================
    // SAVED NOTES TAB (opens into PAD tabs)
    // =========================================================================

    private void renderSavedNotesTab() {
        EditText searchEt = makeOverlayInput("Search saved notes…", searchQuery, 1);
        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s.toString();
                populateNotesList();
            }
        });
        panelBody.addView(searchEt);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setTag("notes_list");
        list.setPadding(0, NotebookTheme.dp(this, 6), 0, NotebookTheme.dp(this, 6));
        scroll.addView(list);
        panelBody.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        populateNotesList();
    }

    private void populateNotesList() {
        LinearLayout list = panelBody != null ? panelBody.findViewWithTag("notes_list") : null;
        if (list == null) return;
        list.removeAllViews();

        FloatBookDb db = FloatBookDb.getInstance(this);
        List<NoteItem> notes = db.getNotes(searchQuery, "All");
        if (notes.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No saved notes yet. Open PAD to write & save.");
            empty.setTextColor(NotebookTheme.INK_MUTED);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.setPadding(0, NotebookTheme.dp(this, 16), 0, 0);
            list.addView(empty);
            return;
        }

        int accent = NotebookTheme.getAccentColor(this);
        int limit = showAllNotes ? notes.size() : Math.min(notes.size(), OVERLAY_LIST_CAP);
        for (int i = 0; i < limit; i++) {
            NoteItem n = notes.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(NotebookTheme.dp(this, 9), NotebookTheme.dp(this, 8),
                    NotebookTheme.dp(this, 9), NotebookTheme.dp(this, 8));
            card.setBackground(NotebookTheme.box(this,
                    NotebookTheme.withAlpha(NotebookTheme.SURFACE_ELEVATED, 230),
                    n.pinned ? accent : NotebookTheme.BORDER_SUBTLE, 1, 7));

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            TextView titleTv = new TextView(this);
            titleTv.setText((n.pinned ? "★ " : "") + n.title);
            titleTv.setTextColor(NotebookTheme.INK_WHITE);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            titleTv.setTypeface(Typeface.DEFAULT_BOLD);
            titleTv.setMaxLines(1);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tagTv = new TextView(this);
            tagTv.setText(n.folder);
            tagTv.setTextColor(accent);
            tagTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            top.addView(tagTv);
            card.addView(top);

            TextView bodyTv = new TextView(this);
            bodyTv.setText(n.content);
            bodyTv.setTextColor(NotebookTheme.INK_SECONDARY);
            bodyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            bodyTv.setTypeface(NotebookTheme.getBodyTypeface(this));
            bodyTv.setMaxLines(2);
            bodyTv.setEllipsize(TextUtils.TruncateAt.END);
            bodyTv.setPadding(0, NotebookTheme.dp(this, 3), 0, NotebookTheme.dp(this, 6));
            card.addView(bodyTv);

            LinearLayout rowBtns = new LinearLayout(this);
            rowBtns.setOrientation(LinearLayout.HORIZONTAL);

            TextView pasteBtn = NotebookTheme.makeChipButton(this, "PASTE",
                    NotebookTheme.BLACK_PAGE, accent, accent);
            pasteBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            pasteBtn.setOnClickListener(v -> ClipboardEngine.pasteIntoTargetApp(this, n.content,
                    Prefs.isAutoCollapseOnPaste(this) ? this::collapsePanel : () -> setPanelFocusable(false)));
            rowBtns.addView(pasteBtn);
            addHSpacer(rowBtns, 5);

            TextView copyBtn = NotebookTheme.makeChipButton(this, "COPY",
                    NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            copyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            copyBtn.setOnClickListener(v -> ClipboardEngine.copyToClipboard(this, n.content, "note", true));
            rowBtns.addView(copyBtn);
            addHSpacer(rowBtns, 5);

            TextView openTabBtn = NotebookTheme.makeChipButton(this, "OPEN TAB",
                    NotebookTheme.INK_WHITE, NotebookTheme.BLACK_PAGE, NotebookTheme.BORDER_SUBTLE);
            openTabBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            openTabBtn.setOnClickListener(v -> {
                db.openNoteInTab(n);
                activeTab = TAB_PAD;
                updateTabVisuals();
                renderPanelBody();
            });
            rowBtns.addView(openTabBtn);
            card.addView(rowBtns);

            card.setOnClickListener(v -> {
                db.openNoteInTab(n);
                activeTab = TAB_PAD;
                updateTabVisuals();
                renderPanelBody();
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = NotebookTheme.dp(this, 6);
            list.addView(card, lp);
        }

        if (!showAllNotes && notes.size() > OVERLAY_LIST_CAP) {
            TextView more = NotebookTheme.makeChipButton(this,
                    "Show all " + notes.size() + " notes",
                    NotebookTheme.INK_SECONDARY, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
            more.setOnClickListener(v -> {
                showAllNotes = true;
                populateNotesList();
            });
            list.addView(more);
        }
    }

    // =========================================================================
    // DEV TAB
    // =========================================================================

    private void renderDevTab() {
        int accent = NotebookTheme.getAccentColor(this);

        TextView status = new TextView(this);
        status.setText(ShizukuBridge.getStatusText());
        status.setTextColor(ShizukuBridge.isReady() ? NotebookTheme.ACCENT_GREEN : NotebookTheme.ACCENT_AMBER);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        status.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        panelBody.addView(status);

        if (!ShizukuBridge.isReady()) {
            TextView connectBtn = NotebookTheme.makeChipButton(this,
                    ShizukuBridge.isShizukuRunning() ? "Authorize Shizuku" : "Open Main App / Shizuku",
                    NotebookTheme.BLACK_PAGE, accent, accent);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = NotebookTheme.dp(this, 6);
            connectBtn.setOnClickListener(v -> {
                if (ShizukuBridge.isShizukuRunning() && !ShizukuBridge.hasPermission()) {
                    ShizukuBridge.requestPermission(this);
                } else {
                    collapsePanel();
                    Intent i = new Intent(this, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                }
            });
            panelBody.addView(connectBtn, clp);
        }

        LinearLayout quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickRow.setPadding(0, NotebookTheme.dp(this, 8), 0, NotebookTheme.dp(this, 6));

        TextView logcatBtn = NotebookTheme.makeChipButton(this, "Logcat 60L",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        logcatBtn.setOnClickListener(v -> runDevCmd("logcat -d -t 60"));
        quickRow.addView(logcatBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(quickRow, 4);

        TextView topActBtn = NotebookTheme.makeChipButton(this, "Top Activity",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        topActBtn.setOnClickListener(v -> runDevCmd("dumpsys activity activities | grep -E 'ResumedActivity|topResumedActivity' | head -n 5"));
        quickRow.addView(topActBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(quickRow, 4);

        TextView sysBtn = NotebookTheme.makeChipButton(this, "Sys Info",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        sysBtn.setOnClickListener(v -> runDevCmd("uname -a && getprop ro.build.version.release && ip -brief addr 2>/dev/null || id"));
        quickRow.addView(sysBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        panelBody.addView(quickRow);

        LinearLayout cmdRow = new LinearLayout(this);
        cmdRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText cmdEt = makeOverlayInput("Shell cmd (e.g. dumpsys battery)…", "", 1);
        cmdEt.setTypeface(Typeface.MONOSPACE);
        cmdRow.addView(cmdEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(cmdRow, 5);

        TextView runBtn = NotebookTheme.makeChipButton(this, "RUN",
                NotebookTheme.BLACK_PAGE, accent, accent);
        runBtn.setOnClickListener(v -> {
            setPanelFocusable(false);
            runDevCmd(cmdEt.getText().toString());
        });
        cmdRow.addView(runBtn);
        panelBody.addView(cmdRow);

        ScrollView outScroll = new ScrollView(this);
        TextView outTv = new TextView(this);
        outTv.setTag("dev_output");
        outTv.setText(TextUtils.isEmpty(devOutputText)
                ? "Output appears here. Copy or save directly to a Debug note."
                : devOutputText);
        outTv.setTextColor(NotebookTheme.INK_SECONDARY);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        outTv.setTypeface(Typeface.MONOSPACE);
        outTv.setPadding(NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 6),
                NotebookTheme.dp(this, 6), NotebookTheme.dp(this, 6));
        outScroll.addView(outTv);
        outScroll.setBackground(NotebookTheme.box(this, NotebookTheme.SURFACE,
                NotebookTheme.BORDER_SUBTLE, 1, 6));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        olp.topMargin = NotebookTheme.dp(this, 6);
        panelBody.addView(outScroll, olp);

        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setPadding(0, NotebookTheme.dp(this, 6), 0, 0);

        TextView copyOut = NotebookTheme.makeChipButton(this, "COPY OUT",
                NotebookTheme.INK_WHITE, NotebookTheme.SURFACE_ELEVATED, NotebookTheme.BORDER_SUBTLE);
        copyOut.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(devOutputText)) {
                ClipboardEngine.copyToClipboard(this, devOutputText, "dev", true);
            }
        });
        actRow.addView(copyOut, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addHSpacer(actRow, 6);

        TextView saveOut = NotebookTheme.makeChipButton(this, "SAVE → DEBUG",
                NotebookTheme.BLACK_PAGE, accent, accent);
        saveOut.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(devOutputText)) {
                NoteItem n = new NoteItem();
                n.title = "Debug Capture";
                n.content = devOutputText;
                n.folder = "Debug";
                FloatBookDb.getInstance(this).saveNote(n);
                Toast.makeText(this, "Saved to Debug folder ✓", Toast.LENGTH_SHORT).show();
            }
        });
        actRow.addView(saveOut, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panelBody.addView(actRow);
    }

    private void runDevCmd(String cmd) {
        if (TextUtils.isEmpty(cmd)) return;
        devOutputText = "$ " + cmd + "\nRunning via Shizuku…";
        TextView outTv = panelBody != null ? panelBody.findViewWithTag("dev_output") : null;
        if (outTv != null) outTv.setText(devOutputText);

        ShizukuBridge.execShellAsync(cmd, res -> {
            devOutputText = "$ " + cmd + "\n" + (res == null ? "" : res.trim());
            TextView tv = panelBody != null ? panelBody.findViewWithTag("dev_output") : null;
            if (tv != null) tv.setText(devOutputText);
        });
    }

    private EditText makeOverlayInput(String hint, String initial, int maxLines) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(NotebookTheme.INK_MUTED);
        et.setText(initial);
        et.setTextColor(NotebookTheme.INK_WHITE);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        et.setBackground(NotebookTheme.box(this,
                NotebookTheme.withAlpha(NotebookTheme.SURFACE_ELEVATED, 235),
                NotebookTheme.BORDER_SUBTLE, 1, 6));
        et.setPadding(NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 7),
                NotebookTheme.dp(this, 8), NotebookTheme.dp(this, 7));
        if (maxLines == 1) {
            et.setSingleLine(true);
        } else {
            et.setMaxLines(maxLines);
        }
        et.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                focusInput(et);
            }
            return false;
        });
        return et;
    }

    private void addHSpacer(LinearLayout parent, int dp) {
        View s = new View(this);
        parent.addView(s, new LinearLayout.LayoutParams(NotebookTheme.dp(this, dp), 1));
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "FloatBook Floating Overlay", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Keeps the FloatBook floating edge tab / bubble active over other apps");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        Intent toggle = new Intent(this, FloatBookOverlayService.class).setAction(ACTION_TOGGLE_PANEL);
        PendingIntent togglePi = PendingIntent.getService(this, 1, toggle, PendingIntent.FLAG_IMMUTABLE);

        Intent sw = new Intent(this, FloatBookOverlayService.class).setAction(ACTION_SWITCH_TRIGGER);
        PendingIntent swPi = PendingIntent.getService(this, 2, sw, PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, FloatBookOverlayService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 3, stop, PendingIntent.FLAG_IMMUTABLE);

        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 4, openApp, PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return b.setSmallIcon(R.drawable.ic_tile)
                .setContentTitle("FloatBook Active")
                .setContentText("Tap to toggle floating inverted notebook")
                .setContentIntent(togglePi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Open App", openPi).build())
                .addAction(new Notification.Action.Builder(null, "Edge/Bubble", swPi).build())
                .addAction(new Notification.Action.Builder(null, "Stop", stopPi).build())
                .build();
    }

    private static class BubbleTriggerView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);

        BubbleTriggerView(Context ctx, int accent) {
            super(ctx);
            bg.setColor(NotebookTheme.BLACK_PAGE);
            bg.setStyle(Paint.Style.FILL);

            border.setColor(NotebookTheme.INK_WHITE);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(NotebookTheme.dp(ctx, 1.8f));

            accentRing.setColor(accent);
            accentRing.setStyle(Paint.Style.STROKE);
            accentRing.setStrokeWidth(NotebookTheme.dp(ctx, 1.8f));

            txt.setColor(NotebookTheme.INK_WHITE);
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setTypeface(Typeface.MONOSPACE);
            txt.setFakeBoldText(true);
            txt.setTextSize(NotebookTheme.dp(ctx, 14));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - 4f;
            canvas.drawCircle(cx, cy, r, bg);
            canvas.drawCircle(cx, cy, r, border);
            canvas.drawCircle(cx, cy, r - 4f, accentRing);
            Paint.FontMetrics fm = txt.getFontMetrics();
            float ty = cy - (fm.ascent + fm.descent) / 2f;
            canvas.drawText("FB", cx, ty, txt);
        }
    }

    private static class EdgeTriggerView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private boolean rightSide;
        private final float radius;

        EdgeTriggerView(Context ctx, int accentColor, boolean rightSide) {
            super(ctx);
            this.rightSide = rightSide;
            this.radius = NotebookTheme.dp(ctx, 8);
            bg.setColor(NotebookTheme.BLACK_PAGE);
            bg.setStyle(Paint.Style.FILL);

            border.setColor(NotebookTheme.INK_WHITE);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(NotebookTheme.dp(ctx, 1.5f));

            accent.setColor(accentColor);
            accent.setStyle(Paint.Style.FILL);
        }

        void setRightSide(boolean right) {
            this.rightSide = right;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (rightSide) {
                rf.set(2f, 2f, w + radius, h - 2f);
            } else {
                rf.set(-radius, 2f, w - 2f, h - 2f);
            }
            canvas.drawRoundRect(rf, radius, radius, bg);
            canvas.drawRoundRect(rf, radius, radius, border);

            float barW = Math.max(4f, w * 0.22f);
            float bx = rightSide ? (w * 0.28f) : (w - w * 0.28f - barW);
            RectF bar = new RectF(bx, h * 0.22f, bx + barW, h * 0.78f);
            canvas.drawRoundRect(bar, barW / 2f, barW / 2f, accent);
        }
    }
}
