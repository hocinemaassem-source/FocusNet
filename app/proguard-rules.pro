# FocusNet ProGuard / R8 Rules

# Keep Android service and activity entry points registered in AndroidManifest.xml
-keep public class com.focusnet.app.MainActivity { *; }
-keep public class com.focusnet.app.core.BlackholeVpnService { *; }
-keep public class com.focusnet.app.core.FocusNetTileService { *; }
-keep public class * extends android.net.VpnService { *; }
-keep public class * extends android.service.quicksettings.TileService { *; }

# Keep FocusNet core and DataStore settings models intact
-keep class com.focusnet.app.core.** { *; }
-keep class com.focusnet.app.data.** { *; }

# Keep Jetpack DataStore Preferences and protobuf-lite generated classes
-keep class androidx.datastore.preferences.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
