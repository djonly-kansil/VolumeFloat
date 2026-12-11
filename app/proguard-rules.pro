# Keep service, receiver, and activity entry points
-keep class com.volumefloat.FloatingService { *; }
-keep class com.volumefloat.BootReceiver { *; }
-keep class com.volumefloat.MainActivity { *; }

# Keep native methods if any (none currently)
-keepclasseswithmembernames class * {
    native <methods>;
}
