# kotlinx.serialization: keep generated serializers for DTOs and navigation routes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class dev.waypoint.**$$serializer { *; }
-keepclassmembers class dev.waypoint.** { *** Companion; }
# Ktor/OkHttp optional dependencies
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
