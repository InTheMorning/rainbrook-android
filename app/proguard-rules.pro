# UniFFI uses reflection for native structures and callbacks.
-keep class uniffi.** { *; }

# JNA loads native libraries and reads its classes through reflection.
-keep class com.sun.jna.** { *; }

# JNA invokes callback implementations through reflection.
-keep class * implements com.sun.jna.Callback { *; }

# JNA reads structure fields through reflection.
-keep class * extends com.sun.jna.Structure { *; }

# R8 reports this desktop class in JNA. Android does not use the AWT functions.
-dontwarn java.awt.Component

# R8 reports this desktop class in JNA. Android does not use the AWT functions.
-dontwarn java.awt.GraphicsEnvironment

# R8 reports this desktop class in JNA. Android does not use the AWT functions.
-dontwarn java.awt.HeadlessException

# R8 reports this desktop class in JNA. Android does not use the AWT functions.
-dontwarn java.awt.Window

# The UnifiedPush connector writes a decryption error with bytes of the push message to the log (MessagingReceiver.kt).
# musicindex ADR 0172 R-PUSH-9 item 7 does not permit that. R8 cannot select one caller, so this removes each
# Log.w call with two parameters from the release build.
-assumenosideeffects class android.util.Log {
    public static int w(java.lang.String, java.lang.String);
}
