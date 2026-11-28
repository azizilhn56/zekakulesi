# JS köprüsü küçültmede silinmesin
-keepclassmembers class com.zekakulesi.oyun.MainActivity$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
