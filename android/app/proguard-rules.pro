# Narrow R8 keep rules for JNI native methods and Rust -> Kotlin callbacks.
-keepclasseswithmembernames class ninja.tyna.mp3rgain.NativeEngine {
    native <methods>;
}

-keepclassmembers interface ninja.tyna.mp3rgain.Mp3rguiCallback {
    public void onEngineDirty();
    public java.lang.String onRevealInFileManager(java.lang.String);
    public java.lang.String onSyncModifiedFile(java.lang.String, boolean);
    public void onFilesRemoved(java.lang.String[]);
}

-keepclassmembers class * implements ninja.tyna.mp3rgain.Mp3rguiCallback {
    public void onEngineDirty();
    public java.lang.String onRevealInFileManager(java.lang.String);
    public java.lang.String onSyncModifiedFile(java.lang.String, boolean);
    public void onFilesRemoved(java.lang.String[]);
}
