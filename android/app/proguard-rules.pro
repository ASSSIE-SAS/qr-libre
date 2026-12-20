# Release builds are minified. Diagnostic logging is stripped so a release APK
# never carries Log.d/Log.v calls or their format strings.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# Preserve line numbers and a generic source attribute so archived R8
# mapping.txt files can deobfuscate production stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Obfuscate with the app's non-dictionary identifier set instead of the
# default incremental names, so released symbols are harder to correlate.
-obfuscationdictionary obfuscation-dictionary.txt
-classobfuscationdictionary obfuscation-dictionary.txt
