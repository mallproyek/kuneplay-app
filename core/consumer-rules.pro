# Consumer proguard rules for :core module
-keep class kotlin.coroutines.jvm.internal.SpillingKt { *; }
-keep class com.dokar.quickjs.** { *; }
-keep class com.kuneplay.app.core.sync.supabase.** { *; }
-keepclassmembers class com.kuneplay.app.core.sync.supabase.** { *; }
-keep class com.kuneplay.app.core.gifts.** { *; }
-keepclassmembers class com.kuneplay.app.core.gifts.** { *; }
