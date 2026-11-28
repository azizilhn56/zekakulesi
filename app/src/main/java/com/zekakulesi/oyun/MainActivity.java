package com.zekakulesi.oyun;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.window.OnBackInvokedDispatcher;

import androidx.annotation.NonNull;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.ConsumeParams;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends Activity {

    // Play Console > Uygulama içi ürünler'de BU KİMLİKLERLE ürün oluştur
    private static final String P_REMOVE_ADS = "remove_ads";   // tek seferlik (tüketilmez)
    private static final String P_BULBS_10   = "bulbs_10";     // tüketilebilir
    private static final String P_BULBS_40   = "bulbs_40";     // tüketilebilir

    private WebView webView;
    private boolean pageReady = false;

    // ---- Reklam ----
    private final AtomicBoolean adsStarted = new AtomicBoolean(false);
    private ConsentInformation consent;
    private RewardedAd rewardedAd;
    private InterstitialAd interstitialAd;
    private boolean loadingRewarded = false, loadingInterstitial = false;

    // ---- Satın alma ----
    private BillingClient billing;
    private final Map<String, ProductDetails> products = new HashMap<>();

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0E0B24"));
        webView.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        webView.addJavascriptInterface(new Bridge(), "AndroidBridge");
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                pageReady = true;
                sendPricesToJs();
                queryOwnedPurchases();
            }
        });

        if (Build.VERSION.SDK_INT >= 35) {
            webView.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                return insets;
            });
        }
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }

        setupConsentAndAds();
        setupBilling();
    }

    // ========== JS köprüsü ==========
    class Bridge {
        @JavascriptInterface public void showRewarded(String placement) { runOnUiThread(() -> doShowRewarded(placement)); }
        @JavascriptInterface public void showInterstitial() { runOnUiThread(MainActivity.this::doShowInterstitial); }
        @JavascriptInterface public void buy(String productId) { runOnUiThread(() -> launchPurchase(productId)); }
    }

    private void js(String type, String a, String b) {
        String code = "window.nativeCb && window.nativeCb(" + JSONObject.quote(type) + "," + a + "," + b + ")";
        runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript(code, null); });
    }

    // ========== İzin (GDPR/UMP) + AdMob ==========
    private void setupConsentAndAds() {
        consent = UserMessagingPlatform.getConsentInformation(this);
        ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
        consent.requestConsentInfoUpdate(this, params,
                () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(this, formError -> {
                    if (consent.canRequestAds()) startAds();
                }),
                requestError -> { if (consent.canRequestAds()) startAds(); });
        if (consent.canRequestAds()) startAds();
    }

    private void startAds() {
        if (adsStarted.getAndSet(true)) return;
        new Thread(() -> MobileAds.initialize(this, status -> runOnUiThread(() -> {
            loadRewarded();
            loadInterstitial();
        }))).start();
    }

    private void loadRewarded() {
        if (!adsStarted.get() || rewardedAd != null || loadingRewarded) return;
        loadingRewarded = true;
        RewardedAd.load(this, BuildConfig.REWARDED_ID, new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
            @Override public void onAdLoaded(@NonNull RewardedAd ad) { rewardedAd = ad; loadingRewarded = false; }
            @Override public void onAdFailedToLoad(@NonNull LoadAdError e) { rewardedAd = null; loadingRewarded = false; }
        });
    }

    private void loadInterstitial() {
        if (!adsStarted.get() || interstitialAd != null || loadingInterstitial) return;
        loadingInterstitial = true;
        InterstitialAd.load(this, BuildConfig.INTERSTITIAL_ID, new AdRequest.Builder().build(), new InterstitialAdLoadCallback() {
            @Override public void onAdLoaded(@NonNull InterstitialAd ad) { interstitialAd = ad; loadingInterstitial = false; }
            @Override public void onAdFailedToLoad(@NonNull LoadAdError e) { interstitialAd = null; loadingInterstitial = false; }
        });
    }

    private void doShowRewarded(String placement) {
        String p = JSONObject.quote(placement);
        if (rewardedAd == null) { js("rewarded", p, "false"); loadRewarded(); return; }
        final boolean[] earned = {false};
        RewardedAd ad = rewardedAd;
        rewardedAd = null;
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() { js("rewarded", p, earned[0] ? "true" : "false"); loadRewarded(); }
            @Override public void onAdFailedToShowFullScreenContent(@NonNull AdError e) { js("rewarded", p, "false"); loadRewarded(); }
        });
        ad.show(this, reward -> earned[0] = true);
    }

    private void doShowInterstitial() {
        if (interstitialAd == null) { js("interstitialDone", "null", "null"); loadInterstitial(); return; }
        InterstitialAd ad = interstitialAd;
        interstitialAd = null;
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() { js("interstitialDone", "null", "null"); loadInterstitial(); }
            @Override public void onAdFailedToShowFullScreenContent(@NonNull AdError e) { js("interstitialDone", "null", "null"); loadInterstitial(); }
        });
        ad.show(this);
    }

    // ========== Play Billing ==========
    private void setupBilling() {
        billing = BillingClient.newBuilder(this)
                .setListener((result, purchases) -> {
                    if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
                        for (Purchase pu : purchases) handlePurchase(pu);
                    } else if (result.getResponseCode() != BillingClient.BillingResponseCode.USER_CANCELED) {
                        js("purchaseFailed", "null", "null");
                    }
                })
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build();
        billing.startConnection(new BillingClientStateListener() {
            @Override public void onBillingSetupFinished(@NonNull BillingResult r) {
                if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    queryProducts();
                    queryOwnedPurchases();
                }
            }
            @Override public void onBillingServiceDisconnected() { /* otomatik yeniden bağlanır */ }
        });
    }

    private void queryProducts() {
        List<QueryProductDetailsParams.Product> list = new ArrayList<>();
        for (String pid : new String[]{P_REMOVE_ADS, P_BULBS_10, P_BULBS_40}) {
            list.add(QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(pid).setProductType(BillingClient.ProductType.INAPP).build());
        }
        billing.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(list).build(),
                (r, result) -> {
                    if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) return;
                    for (ProductDetails pd : result.getProductDetailsList()) products.put(pd.getProductId(), pd);
                    sendPricesToJs();
                });
    }

    private void sendPricesToJs() {
        if (!pageReady || products.isEmpty()) return;
        try {
            JSONObject o = new JSONObject();
            for (ProductDetails pd : products.values()) {
                ProductDetails.OneTimePurchaseOfferDetails d = pd.getOneTimePurchaseOfferDetails();
                if (d != null) o.put(pd.getProductId(), d.getFormattedPrice());
            }
            js("prices", JSONObject.quote(o.toString()), "null");
        } catch (Exception ignored) {}
    }

    // Uygulama açılışında: reklamsız paketi geri yükle, yarım kalmış tüketilebilirleri teslim et
    private void queryOwnedPurchases() {
        // Sayfa yüklenmeden teslim edersek JS kaçırır; tüketilmiş ürün kaybolur
        if (!pageReady || billing == null || !billing.isReady()) return;
        billing.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
                (r, purchases) -> { for (Purchase pu : purchases) handlePurchase(pu); });
    }

    private void launchPurchase(String pid) {
        ProductDetails pd = products.get(pid);
        if (pd == null || billing == null || !billing.isReady()) { js("purchaseFailed", "null", "null"); return; }
        List<BillingFlowParams.ProductDetailsParams> l = new ArrayList<>();
        l.add(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build());
        billing.launchBillingFlow(this, BillingFlowParams.newBuilder().setProductDetailsParamsList(l).build());
    }

    private void handlePurchase(Purchase pu) {
        if (pu.getPurchaseState() != Purchase.PurchaseState.PURCHASED) return;
        for (String pid : pu.getProducts()) {
            if (P_REMOVE_ADS.equals(pid)) {
                if (!pu.isAcknowledged()) {
                    billing.acknowledgePurchase(
                            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(pu.getPurchaseToken()).build(),
                            r -> { if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) js("purchase", JSONObject.quote(pid), "null"); });
                } else {
                    js("adFree", "true", "null");   // geri yükleme
                }
            } else {
                // Tüketilebilir: önce tüket, başarılıysa ampulleri ver (çift teslimi önler)
                billing.consumeAsync(
                        ConsumeParams.newBuilder().setPurchaseToken(pu.getPurchaseToken()).build(),
                        (r, token) -> { if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) js("purchase", JSONObject.quote(pid), "null"); });
            }
        }
    }

    // ========== Geri tuşu ==========
    private void handleBack() {
        webView.evaluateJavascript(
                "(window.handleBack && window.handleBack()) ? 'yes' : 'no'",
                result -> { if (!"\"yes\"".equals(result)) finish(); });
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() { handleBack(); }

    @Override
    protected void onDestroy() {
        if (billing != null) billing.endConnection();
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
