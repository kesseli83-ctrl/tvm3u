package com.tvretro.m3u;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {

    private WebView web;
    private boolean erro = false;
    private ValueCallback<Uri[]> arquivoCallback;
    private static final int REQ_ARQUIVO = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        // Lista M3U tem muito canal http: sem isto a página https bloqueia o stream.
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        // Ponte pra página: TVApp.sair() fecha o app (Voltar no canal chama isto).
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void sair() {
                runOnUiThread(() -> finish());
            }
        }, "TVApp");

        web.setWebChromeClient(new WebChromeClient() {
            // Botão "abrir arquivo" da tela inicial (lista .m3u do aparelho).
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (arquivoCallback != null) arquivoCallback.onReceiveValue(null);
                arquivoCallback = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                try {
                    startActivityForResult(Intent.createChooser(i, "Escolher lista"), REQ_ARQUIVO);
                } catch (Exception e) {
                    arquivoCallback = null;
                    return false;
                }
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @SuppressWarnings("deprecation")
            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (failingUrl != null && failingUrl.startsWith(getString(R.string.start_url))) {
                    erro = true;
                    String html = "<html><body style='background:#000;color:#46ff6a;font-family:monospace;"
                            + "display:flex;align-items:center;justify-content:center;height:100vh;"
                            + "font-size:4vw;text-align:center'>SEM SINAL<br><br>"
                            + "<span style='font-size:2.5vw;color:#ddd'>Verifique a internet e o endereço do site.<br>"
                            + "Aperte OK para tentar de novo.</span></body></html>";
                    view.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
                }
            }
        });

        hideSystemUi();
        web.requestFocus();
        web.loadUrl(getString(R.string.start_url));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ARQUIVO && arquivoCallback != null) {
            Uri[] resultado = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                resultado = new Uri[]{data.getData()};
            }
            arquivoCallback.onReceiveValue(resultado);
            arquivoCallback = null;
        }
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    /** Traduz as teclas do controle remoto para as teclas que a página entende. */
    private String mapKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return "ArrowUp";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "ArrowDown";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "ArrowLeft";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "ArrowRight";
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER: return "Enter";
            case KeyEvent.KEYCODE_BACK: return "Escape";
            case KeyEvent.KEYCODE_MENU: return "ContextMenu";
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE: return "MediaPlayPause";
            case KeyEvent.KEYCODE_CHANNEL_UP: return "ChannelUp";
            case KeyEvent.KEYCODE_CHANNEL_DOWN: return "ChannelDown";
            default:
                if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
                    return String.valueOf(code - KeyEvent.KEYCODE_0);
                }
                if (code == KeyEvent.KEYCODE_L) return "l";
                return null;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent ev) {
        int code = ev.getKeyCode();
        String key = mapKey(code);
        if (key == null) {
            return super.dispatchKeyEvent(ev);
        }
        if (erro) {                                       // tela de "sem sinal"
            if (ev.getAction() == KeyEvent.ACTION_DOWN) {
                if (code == KeyEvent.KEYCODE_BACK) {
                    finish();
                } else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                    erro = false;
                    web.loadUrl(getString(R.string.start_url));
                }
            }
            return true;
        }
        // A página usa keydown E keyup (toque curto no OK abre a grade/sintoniza;
        // segurar OK favorita). Repassar os dois, com repeat, senão o OK quebra.
        String tipo = (ev.getAction() == KeyEvent.ACTION_UP) ? "keyup" : "keydown";
        boolean repeat = ev.getRepeatCount() > 0;
        web.evaluateJavascript(
                "document.dispatchEvent(new KeyboardEvent('" + tipo + "',{key:'" + key
                        + "',repeat:" + repeat + ",bubbles:true,cancelable:true}));", null);
        return true;                                      // tecla tratada por aqui
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();                                    // para o som ao sair do app
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        hideSystemUi();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
