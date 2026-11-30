# Keep JNI entry points and Rust -> Kotlin callback methods intact when minifying.
-keep class ninja.tyna.mp3rgain.NativeEngine { *; }
-keep interface ninja.tyna.mp3rgain.Mp3rguiCallback { *; }
-keep class * implements ninja.tyna.mp3rgain.Mp3rguiCallback {
    public void onRequestRepaint(long);
    public void onSetCursorIcon(int);
    public void onOpenUrl(java.lang.String);
    public void onSetClipboardText(java.lang.String);
    public void onCloseWindow();
    public void onSetImeVisible(boolean);
    public void onPickFiles();
    public void onPickFolder(boolean);
    public java.lang.String onRevealInFileManager(java.lang.String);
    public java.lang.String onSyncModifiedFile(java.lang.String, boolean);
    public void onFilesRemoved(java.lang.String[]);
}
