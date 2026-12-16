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
