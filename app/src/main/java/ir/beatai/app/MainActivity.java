package ir.beatai.app;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;

/** نمایش beatai.ir در WebView با صفحه‌ی آفلاین شیشه‌ای */
public class MainActivity extends Activity {
    private static final String HOME = "https://beatai.ir/";
    private WebView web;
    private View offline;
    private ProgressBar progress;
    private ValueCallback<Uri[]> picker;
    private boolean failed;
    private ConnectivityManager network;
    private ConnectivityManager.NetworkCallback watcher;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF140B2E);
        getWindow().setNavigationBarColor(0xFF140B2E);
        network = getSystemService(ConnectivityManager.class);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF140B2E);
        web = new WebView(this);
        web.setBackgroundColor(0xFF140B2E);
        root.addView(web);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        root.addView(progress, new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP));
        offline = offlineScreen();
        root.addView(offline);
        setContentView(root);
        setup();

        watcher = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network n) {
                // با برگشتن اینترنت خودکار دوباره تلاش می‌کند
                web.postDelayed(() -> {
                    if (failed) retry();
                }, 1200);
            }
        };
        network.registerDefaultNetworkCallback(watcher);

        if (state == null || web.restoreState(state) == null) retry();
    }

    private void setup() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String host = u.getHost();
                boolean ours = host != null && (host.equals("beatai.ir") || host.endsWith(".beatai.ir"));
                if (!r.isForMainFrame() || (ours && u.getScheme().startsWith("http"))) return false;
                external(u);
                return true;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) showOffline();
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (!failed) offline.setVisibility(View.GONE);
                CookieManager.getInstance().flush();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (picker != null) picker.onReceiveValue(null);
                picker = callback;
                try {
                    startActivityForResult(params.createIntent(), 1);
                } catch (Exception e) {
                    picker = null;
                    return false;
                }
                return true;
            }
        });

        web.setDownloadListener((url, agent, disposition, mime, length) -> {
            if (!url.startsWith("http")) return;
            if (Build.VERSION.SDK_INT < 29
                    && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 2);
                return;
            }
            String name = URLUtil.guessFileName(url, disposition, mime);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) r.addRequestHeader("Cookie", cookie);
            r.addRequestHeader("User-Agent", agent);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            getSystemService(DownloadManager.class).enqueue(r);
            Toast.makeText(this, "دانلود شروع شد", Toast.LENGTH_SHORT).show();
        });
    }

    private void external(Uri u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (Exception e) {
            Toast.makeText(this, "برنامه‌ای برای باز کردن این لینک نیست", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean online() {
        NetworkCapabilities c = network.getNetworkCapabilities(network.getActiveNetwork());
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void showOffline() {
        failed = true;
        offline.setVisibility(View.VISIBLE);
        offline.setAlpha(0);
        offline.animate().alpha(1).setDuration(300).start();
    }

    private void retry() {
        if (!online()) {
            showOffline();
            return;
        }
        failed = false;
        offline.setVisibility(View.GONE);
        String url = web.getUrl();
        if (url != null && url.startsWith("http")) web.reload();
        else web.loadUrl(HOME);
    }

    private GradientDrawable glass(int top, int bottom, int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, bottom});
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), 0x66FFFFFF);
        return g;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private View offlineScreen() {
        FrameLayout screen = new FrameLayout(this);
        screen.setClickable(true);
        screen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF4C1D95, 0xFF140B2E, 0xFF1E3A8A}));
        int[] colors = {0x99DB2777, 0x993B82F6};
        for (int i = 0; i < 2; i++) {
            View orb = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g.setGradientRadius(dp(150));
            g.setColors(new int[]{colors[i], 0});
            orb.setBackground(g);
            screen.addView(orb, new FrameLayout.LayoutParams(dp(300), dp(300),
                    i == 0 ? Gravity.TOP | Gravity.START : Gravity.BOTTOM | Gravity.END));
            orb.animate().translationY(dp(i == 0 ? 90 : -90)).setDuration(5000).start();
        }
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24), dp(32), dp(24), dp(28));
        card.setBackground(glass(0x40FFFFFF, 0x12FFFFFF, 34));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_error);
        card.addView(icon, new LinearLayout.LayoutParams(dp(120), dp(120)));
        TextView title = text("اینترنت نیست", 24);
        title.setPadding(0, dp(18), 0, dp(6));
        card.addView(title);
        card.addView(text("اتصال خود را بررسی کنید و دوباره تلاش کنید", 14));
        TextView button = text("↻  تلاش مجدد", 17);
        button.setBackground(glass(0xE6A855F7, 0xCC7C3AED, 30));
        button.setOnClickListener(v -> {
            v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90)
                    .withEndAction(() -> v.animate().scaleX(1).scaleY(1).setDuration(150).start()).start();
            v.postDelayed(this::retry, 250);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        lp.topMargin = dp(24);
        card.addView(button, lp);
        FrameLayout.LayoutParams center = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        center.setMargins(dp(28), 0, dp(28), 0);
        screen.addView(card, center);
        screen.setVisibility(View.GONE);
        return screen;
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == 1 && picker != null) {
            picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            picker = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (!failed && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        network.unregisterNetworkCallback(watcher);
        web.destroy();
        super.onDestroy();
    }
}
