package com.buddyapps.floatbook;

interface IFloatBookShizuku {
    void destroy() = 16777114;
    String execShell(String command) = 1;
    String readClipboardText() = 2;
    boolean writeClipboardText(String text) = 3;
    String grantSelfPermissions(String packageName) = 4;
}
