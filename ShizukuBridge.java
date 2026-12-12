package com.buddyapps.floatbook;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

public final class ShizukuBridge {
    public interface StatusListener {
        void onShizukuStatusChanged();
    }

    public interface StringCallback {
        void onResult(String output);
    }

    public static final int REQUEST_CODE = 4207;

    private static volatile boolean initialized = false;
    private static volatile IFloatBookShizuku userService;
    private static volatile boolean binding = false;
    private static Context appCtx;

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<StatusListener> LISTENERS = new CopyOnWriteArrayList<>();

    private static final Shizuku.OnBinderReceivedListener BINDER_RECEIVED = () -> {
        tryBindIfPermitted();
        notifyListeners();
    };

    private static final Shizuku.OnBinderDeadListener BINDER_DEAD = () -> {
        userService = null;
        binding = false;
        notifyListeners();
    };

    private static final Shizuku.OnRequestPermissionResultListener PERM_RESULT = (requestCode, grantResult) -> {
        if (requestCode == REQUEST_CODE && grantResult == PackageManager.PERMISSION_GRANTED) {
            tryBindIfPermitted();
        }
        notifyListeners();
    };

    private static final ServiceConnection USER_CONN = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            binding = false;
            if (service != null && service.pingBinder()) {
                userService = IFloatBookShizuku.Stub.asInterface(service);
                // Grant background clipboard op right away so Android 10+ clipboard works smoothly
                EXEC.execute(() -> {
                    try {
                        if (appCtx != null && userService != null) {
                            userService.grantSelfPermissions(appCtx.getPackageName());
                        }
                    } catch (Exception ignored) {
                    }
                });
            }
            notifyListeners();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binding = false;
            userService = null;
            notifyListeners();
        }
    };

    private ShizukuBridge() {}

    public static synchronized void init(Context ctx) {
        if (initialized) return;
        appCtx = ctx.getApplicationContext();
        try {
            Shizuku.addBinderReceivedListenerSticky(BINDER_RECEIVED);
            Shizuku.addBinderDeadListener(BINDER_DEAD);
            Shizuku.addRequestPermissionResultListener(PERM_RESULT);
            initialized = true;
            tryBindIfPermitted();
        } catch (Throwable ignored) {
        }
    }

    public static void addListener(StatusListener l) {
        if (l != null && !LISTENERS.contains(l)) LISTENERS.add(l);
    }

    public static void removeListener(StatusListener l) {
        LISTENERS.remove(l);
    }

    private static void notifyListeners() {
        MAIN.post(() -> {
            for (StatusListener l : LISTENERS) {
                l.onShizukuStatusChanged();
            }
        });
    }

    public static boolean isShizukuRunning() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasPermission() {
        try {
            return isShizukuRunning()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isReady() {
        return userService != null && userService.asBinder().pingBinder();
    }

    public static void requestPermission(Context ctx) {
        init(ctx);
        try {
            if (!isShizukuRunning()) return;
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                tryBindIfPermitted();
            } else {
                Shizuku.requestPermission(REQUEST_CODE);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void tryBindIfPermitted() {
        if (appCtx == null) return;
        try {
            if (!isShizukuRunning()) return;
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return;
            if (isReady() || binding) return;
            binding = true;
            Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                    new ComponentName(appCtx.getPackageName(), FloatBookShizukuService.class.getName()))
                    .daemon(false)
                    .processNameSuffix("shizuku")
                    .debuggable(BuildConfig.DEBUG)
                    .version(1);
            Shizuku.bindUserService(args, USER_CONN);
        } catch (Throwable t) {
            binding = false;
        }
    }

    public static String getStatusText() {
        if (!isShizukuRunning()) return "Shizuku: Not running (optional)";
        if (!hasPermission()) return "Shizuku: Running — tap Connect to authorize";
        if (!isReady()) return "Shizuku: Authorized — connecting service…";
        return "Shizuku: Connected (System API active)";
    }

    public static void execShellAsync(String cmd, StringCallback cb) {
        EXEC.execute(() -> {
            String out;
            if (!isReady()) {
                tryBindIfPermitted();
                out = "Shizuku UserService not connected yet.";
            } else {
                try {
                    out = userService.execShell(cmd);
                } catch (Exception e) {
                    out = "Shizuku error: " + e.getMessage();
                }
            }
            final String res = out;
            if (cb != null) MAIN.post(() -> cb.onResult(res));
        });
    }

    public static String readClipboardSync() {
        if (!isReady()) return null;
        try {
            return userService.readClipboardText();
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean writeClipboardSync(String text) {
        if (!isReady()) return false;
        try {
            return userService.writeClipboardText(text);
        } catch (Exception e) {
            return false;
        }
    }

    public static void sendPasteKeyEvent() {
        EXEC.execute(() -> {
            if (isReady()) {
                try {
                    userService.execShell("input keyevent 279");
                } catch (Exception ignored) {
                }
            }
        });
    }

    public static void grantAppOpsAsync(Context ctx, StringCallback cb) {
        final String pkg = ctx.getPackageName();
        EXEC.execute(() -> {
            String out;
            if (!isReady()) {
                out = "Connect Shizuku first.";
            } else {
                try {
                    out = userService.grantSelfPermissions(pkg);
                } catch (Exception e) {
                    out = "Error: " + e.getMessage();
                }
            }
            final String res = out;
            if (cb != null) MAIN.post(() -> cb.onResult(res));
        });
    }
}
