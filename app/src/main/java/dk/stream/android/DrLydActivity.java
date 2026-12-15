package dk.stream.android;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public final class DrLydActivity extends AppCompatActivity {
 private static final String DR_LYD = "https://www.dr.dk/lyd";
 private WebView website;

 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  LinearLayout page = new LinearLayout(this);
  page.setOrientation(LinearLayout.VERTICAL);
  page.setBackgroundColor(0xFF101010);
  setContentView(page);
  ViewCompat.setOnApplyWindowInsetsListener(page, (view, insets) -> {
   androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
    | WindowInsetsCompat.Type.displayCutout());
   view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
   return insets;
  });

  LinearLayout heading = new LinearLayout(this);
  heading.setGravity(Gravity.CENTER_VERTICAL);
  heading.setPadding(dp(16), 0, dp(8), 0);
  TextView title = new TextView(this);
  title.setText(R.string.dr_page);
  title.setTextColor(Color.WHITE);
  title.setTextSize(28);
  title.setTypeface(null, android.graphics.Typeface.BOLD);
  heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
  Button browser = new Button(this);
  browser.setText(R.string.dr_open_browser);
  browser.setOnClickListener(view -> {
   String url = website.getUrl();
   Uri current = url == null ? null : Uri.parse(url);
   openExternal(current != null && isDrWebsite(current) ? current : Uri.parse(DR_LYD));
  });
  heading.addView(browser);
  heading.addView(HomeNavigationButton.create(this,()->HomeNavigationButton.openHome(this)));
  page.addView(heading, new LinearLayout.LayoutParams(-1, -2));

  website = new WebView(this);
  website.setBackgroundColor(0xFF101010);
  website.getSettings().setJavaScriptEnabled(true);
  website.getSettings().setDomStorageEnabled(true);
  website.getSettings().setAllowFileAccess(false);
  website.getSettings().setAllowContentAccess(false);
  website.setWebViewClient(new WebViewClient() {
   @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
    Uri url = request.getUrl();
    if (isDrWebsite(url)) return false;
    if (request.isForMainFrame() && "https".equalsIgnoreCase(url.getScheme())) openExternal(url);
    return true;
   }
  });
  page.addView(website, new LinearLayout.LayoutParams(-1, 0, 1));
  if (state == null || website.restoreState(state) == null) website.loadUrl(DR_LYD);
  getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
   @Override public void handleOnBackPressed() {
    if (website.canGoBack()) website.goBack();
    else finish();
   }
  });
 }

 private static boolean isDrWebsite(Uri url) {
  String host = url.getHost();
  if (!"https".equalsIgnoreCase(url.getScheme()) || host == null) return false;
  host = host.toLowerCase(java.util.Locale.ROOT);
  return host.equals("dr.dk") || host.endsWith(".dr.dk");
 }

 private void openExternal(Uri url) {
  try {
   startActivity(new Intent(Intent.ACTION_VIEW, url));
  } catch (ActivityNotFoundException unavailable) {
   UiText.toast(this, R.string.dr_browser_unavailable, android.widget.Toast.LENGTH_SHORT).show();
  }
 }

 @Override protected void onSaveInstanceState(Bundle state) {
  super.onSaveInstanceState(state);
  website.saveState(state);
 }

 @Override protected void onDestroy() {
  ((ViewGroup) website.getParent()).removeView(website);
  website.destroy();
  super.onDestroy();
 }

 private int dp(int value) {
  return Math.round(value * getResources().getDisplayMetrics().density);
 }
}
