package ru.home.phototv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

/**
 * Отдельное Android TV-приложение вокруг веб-галереи.
 *
 * Ноутбук пробрасывает порт галереи на приставку через
 * `adb reverse tcp:8765 tcp:8765`, поэтому WebView ходит на localhost.
 * Фотографии и индекс остаются на ноутбуке, приложение является только оболочкой.
 */
public class MainActivity extends Activity {

    private static final String START =
            "http://127.0.0.1:8765/?tv=1&start=folders"
                    + "&path=/Shared%20Pictures/&share=Public&kind=photo";

    private WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);

        web.addJavascriptInterface(new Bridge(), "TV");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                if (request.isForMainFrame()) showOffline();
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                            WebResourceResponse response) {
                if (request.isForMainFrame()) showOffline();
            }
        });

        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true);
        }
        setContentView(web);
        web.requestFocus();
        web.loadUrl(START);
    }

    /** Экран с повторным подключением, если ноутбук или adb reverse ещё не готовы. */
    private void showOffline() {
        String html =
                "<!doctype html><html><head><meta charset='utf-8'><style>"
                        + "html,body{height:100%;margin:0;background:#111;color:#ddd;"
                        + "font:26px system-ui,sans-serif}"
                        + "body{display:flex;align-items:center;justify-content:center;text-align:center}"
                        + ".s{color:#999;font-size:20px;margin-top:14px}"
                        + "</style></head><body><div>Нет связи с фотоархивом."
                        + "<div class='s'>Проверьте, что ноутбук включён.<br>"
                        + "Повтор через 5 секунд…</div></div>"
                        + "<script>setTimeout(function(){location.replace('"
                        + START + "')},5000)</script></body></html>";
        web.loadDataWithBaseURL("http://127.0.0.1:8765/", html,
                "text/html", "utf-8", null);
    }

    private String dpadKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return "ArrowLeft";
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return "ArrowRight";
            case KeyEvent.KEYCODE_DPAD_UP:
                return "ArrowUp";
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return "ArrowDown";
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                return "Enter";
            default:
                return null;
        }
    }

    private void sendDpad(String key) {
        if (web != null) {
            web.evaluateJavascript("window.tvKey && window.tvKey('" + key + "')", null);
        }
    }

    /**
     * WebView иначе передаёт DPAD браузерному фокусу (кнопкам шапки), а не
     * плиткам галереи. Перехватываем пульт раньше WebView и отдаём события
     * нашей JS-навигации.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            String key = dpadKey(event.getKeyCode());
            if (key != null) {
                sendDpad(key);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void handleBack() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        web.evaluateJavascript("(window.tvBack && window.tvBack()) || false", value -> {
            if (!"true".equals(value)) {
                MainActivity.super.onBackPressed();
            }
        });
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            handleBack();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU
                || keyCode == KeyEvent.KEYCODE_INFO
                || keyCode == KeyEvent.KEYCODE_SETTINGS) {
            web.evaluateJavascript("window.tvMenu && window.tvMenu()", null);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /** AVI/MKV и другие тяжёлые форматы отдаём VLC. */
    public class Bridge {
        @JavascriptInterface
        public void playVideo(final String url) {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setClassName("org.videolan.vlc", "org.videolan.vlc.StartActivity");
                intent.setDataAndType(Uri.parse(url), "video/*");
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    startActivity(intent);
                } catch (Exception first) {
                    Intent fallback = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    fallback.setDataAndType(Uri.parse(url), "video/*");
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        startActivity(fallback);
                    } catch (Exception second) {
                        Toast.makeText(MainActivity.this,
                                "Не удалось открыть видео", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
    }
}
