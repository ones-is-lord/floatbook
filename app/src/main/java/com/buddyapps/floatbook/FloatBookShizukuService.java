package com.buddyapps.floatbook;

import android.content.ClipData;
import android.os.IBinder;
import android.os.RemoteException;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public class FloatBookShizukuService extends IFloatBookShizuku.Stub {

    @Override
    public void destroy() throws RemoteException {
        System.exit(0);
    }

    @Override
    public String execShell(String command) throws RemoteException {
        if (command == null || command.trim().isEmpty()) return "";
        Process p = null;
        try {
            p = new ProcessBuilder("sh", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            final Process proc = p;
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            Thread reader = new Thread(() -> {
                try (InputStream is = proc.getInputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    int total = 0;
                    while ((n = is.read(buf)) != -1) {
                        if (total < 65536) {
                            int take = Math.min(n, 65536 - total);
                            bos.write(buf, 0, take);
                            total += take;
                        }
                    }
                } catch (Exception ignored) {
                }
            });
            reader.start();
            boolean finished = p.waitFor(6, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                reader.join(500);
                return bos.toString("UTF-8") + "\n[Timed out after 6s]";
            }
            reader.join(1000);
            return bos.toString("UTF-8");
        } catch (Exception e) {
            return "Shell error: " + e.getMessage();
        } finally {
            if (p != null) {
                try { p.destroy(); } catch (Exception ignored) {}
            }
        }
    }

    @Override
    public String readClipboardText() throws RemoteException {
        try {
            Object clipboard = getIClipboard();
            if (clipboard == null) return null;
            ClipData cd = invokeGetPrimaryClip(clipboard);
            if (cd != null && cd.getItemCount() > 0) {
                CharSequence cs = cd.getItemAt(0).getText();
                return cs != null ? cs.toString() : null;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @Override
    public boolean writeClipboardText(String text) throws RemoteException {
        if (text == null) return false;
        try {
            Object clipboard = getIClipboard();
            if (clipboard == null) return false;
            ClipData cd = ClipData.newPlainText("FloatBook", text);
            return invokeSetPrimaryClip(clipboard, cd);
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public String grantSelfPermissions(String packageName) throws RemoteException {
        if (packageName == null || !packageName.matches("[a-zA-Z0-9._]+")) {
            return "Invalid package";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("READ_CLIPBOARD_IN_BACKGROUND: ")
                .append(execShell("cmd appops set " + packageName + " READ_CLIPBOARD_IN_BACKGROUND allow").trim())
                .append("\n");
        sb.append("SYSTEM_ALERT_WINDOW: ")
                .append(execShell("cmd appops set " + packageName + " SYSTEM_ALERT_WINDOW allow").trim())
                .append("\n");
        sb.append("READ_LOGS: ")
                .append(execShell("pm grant " + packageName + " android.permission.READ_LOGS 2>&1").trim());
        return sb.toString().trim();
    }

    private Object getIClipboard() throws Exception {
        Class<?> smClass = Class.forName("android.os.ServiceManager");
        Method getService = smClass.getMethod("getService", String.class);
        IBinder binder = (IBinder) getService.invoke(null, "clipboard");
        if (binder == null) return null;
        Class<?> stubClass = Class.forName("android.content.IClipboard$Stub");
        Method asInterface = stubClass.getMethod("asInterface", IBinder.class);
        return asInterface.invoke(null, binder);
    }

    private ClipData invokeGetPrimaryClip(Object clipboard) {
        Class<?> cls = clipboard.getClass();
        String pkg = "com.android.shell";
        for (Method m : cls.getMethods()) {
            if (!"getPrimaryClip".equals(m.getName())) continue;
            Class<?>[] pt = m.getParameterTypes();
            try {
                if (pt.length == 2 && pt[0] == String.class && pt[1] == int.class) {
                    return (ClipData) m.invoke(clipboard, pkg, 0);
                } else if (pt.length == 3 && pt[0] == String.class && pt[1] == String.class && pt[2] == int.class) {
                    return (ClipData) m.invoke(clipboard, pkg, null, 0);
                } else if (pt.length == 4 && pt[0] == String.class && pt[1] == String.class
                        && pt[2] == int.class && pt[3] == int.class) {
                    return (ClipData) m.invoke(clipboard, pkg, null, 0, 0);
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private boolean invokeSetPrimaryClip(Object clipboard, ClipData cd) {
        Class<?> cls = clipboard.getClass();
        String pkg = "com.android.shell";
        for (Method m : cls.getMethods()) {
            if (!"setPrimaryClip".equals(m.getName())) continue;
            Class<?>[] pt = m.getParameterTypes();
            try {
                if (pt.length == 3 && pt[0] == ClipData.class && pt[1] == String.class && pt[2] == int.class) {
                    m.invoke(clipboard, cd, pkg, 0);
                    return true;
                } else if (pt.length == 4 && pt[0] == ClipData.class && pt[1] == String.class
                        && pt[2] == String.class && pt[3] == int.class) {
                    m.invoke(clipboard, cd, pkg, null, 0);
                    return true;
                } else if (pt.length == 5 && pt[0] == ClipData.class && pt[1] == String.class
                        && pt[2] == String.class && pt[3] == int.class && pt[4] == int.class) {
                    m.invoke(clipboard, cd, pkg, null, 0, 0);
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }
}
