-keepattributes *Annotation*, InnerClasses
-dontwarn org.slf4j.**

# pdfbox-android
-dontwarn com.gemalto.jp2.**
-dontwarn org.apache.pdfbox.**
-keep class com.tom_roush.pdfbox.** { *; }

# Tesseract4Android: the Maven group is cz.adaptech.*, but the Java package is com.googlecode.tesseract.android; JNI calls back by name
-keep class com.googlecode.tesseract.android.** { *; }
