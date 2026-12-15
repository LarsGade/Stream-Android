package dk.stream.android;

import android.app.AlertDialog;
import android.net.Uri;
import android.view.WindowManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.util.UUID;

final class PcloudOAuth {
 static final String CLIENT_ID="kOQrgkwdToH";
 static final String REDIRECT="http://localhost/stream-pcloud";

 interface Result {
  void authorized(String host,String token);
  void failed();
 }

 static void open(MainActivity activity,Result result){
  String state=UUID.randomUUID().toString();
  WebView browser=new WebView(activity);
  browser.getSettings().setJavaScriptEnabled(true);
  browser.getSettings().setDomStorageEnabled(true);
  browser.getSettings().setAllowFileAccess(false);
  browser.getSettings().setAllowContentAccess(false);
  AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("pCloud")
   .setView(browser).setNegativeButton(android.R.string.cancel,null).create();
  browser.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
    Uri url=request.getUrl();
    if(request.isForMainFrame()&&REDIRECT.equals(url.buildUpon().clearQuery().fragment(null).build().toString())){
     Uri reply=url.getEncodedFragment()==null?url:
      Uri.parse("https://localhost/?"+url.getEncodedFragment());
     String token=reply.getQueryParameter("access_token");
     String host=reply.getQueryParameter("hostname");
     String returnedState=reply.getQueryParameter("state");
     dialog.dismiss();
     // pCloud's Android flow can return a fragment without state. The callback
     // is confined to this WebView and is never registered as an Android link.
     if(token==null||token.isEmpty()||!PcloudApi.validHost(host)
       ||returnedState!=null&&!state.equals(returnedState))result.failed();
     else result.authorized(host,token);
     return true;
    }
    String host=url.getHost();
    return !"https".equals(url.getScheme())||host==null
     ||!(host.equals("pcloud.com")||host.endsWith(".pcloud.com"));
   }
  });
  dialog.setOnDismissListener(ignored->{browser.stopLoading();browser.destroy();});
  dialog.show();
  // AlertDialog evaluates text editors before the page's email field exists.
  var window=dialog.getWindow();
  window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
  window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
   |WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
  browser.loadUrl(Uri.parse("https://my.pcloud.com/oauth2/authorize").buildUpon()
   .appendQueryParameter("client_id",CLIENT_ID).appendQueryParameter("response_type","token")
   .appendQueryParameter("redirect_uri",REDIRECT).appendQueryParameter("state",state).build().toString());
 }

 private PcloudOAuth(){}
}
