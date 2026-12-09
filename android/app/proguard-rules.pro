# Release builds are minified. Diagnostic logging is stripped so a release APK
# never carries Log.d/Log.v calls or their format strings.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
