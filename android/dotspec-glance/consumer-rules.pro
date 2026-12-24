# TextClock setters are called by name through RemoteViews.
-keepclassmembers class android.widget.TextClock { public *; }
# Glance makes ActionCallbacks by name when a home-screen button is pressed, so their classes and
# no-argument constructors must survive shrinking (JsActionCallback runs a widget's actions).
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
# Glance finds placed widgets by their GlanceAppWidget class name (getGlanceIds) and keeps that
# name across app updates; a renamed class after a minified update loses the placed widgets.
-keepnames class * extends androidx.glance.appwidget.GlanceAppWidget
