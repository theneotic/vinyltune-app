package com.theneotic.vinyltune.data.remote.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import com.theneotic.vinyltune.core.logcat.GlobalLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * GoogleAuthManager handles seamless Google & YouTube Music authentication.
 * It launches an interactive, phone-optimized native dialog hosting a secure Chromium WebView,
 * captures authentication cookies (SAPISID, SSID, SID, __Secure-3PSID), VISITOR_DATA,
 * and extracts the user's Google profile information (name, avatar, channel).
 */
class GoogleAuthManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "vinyltune_google_auth"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_COOKIES = "auth_cookies"
        private const val KEY_VISITOR_DATA = "visitor_data"
        private const val KEY_DATASYNC_ID = "datasync_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_AVATAR = "user_avatar"

        private const val DEFAULT_LOGIN_URL =
            "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private const val SCRIPT_VISITOR_EXTRACTION =
            "(function(){try{var c=window.ytcfg;var y=window.yt&&window.yt.config_;var s=document.querySelectorAll('script');var v=c&&c.get&&c.get('VISITOR_DATA')||y&&y.VISITOR_DATA;var d=c&&c.get&&c.get('DATASYNC_ID')||y&&y.DATASYNC_ID;for(var i=0;i<s.length&&(!v||!d);i++){var x=s[i].textContent;if(!v){var vm=x.match(/[\"']VISITOR_DATA[\"']\\s*:\\s*[\"']([^\"']+)[\"']/);if(vm)v=vm[1]}if(!d){var dm=x.match(/[\"'](?:DATASYNC_ID|dataSyncId)[\"']\\s*:\\s*[\"']([^\"']+)[\"']/);if(dm)d=dm[1]}}if(v)AndroidBridge.onRetrieveVisitorData(v);if(d)AndroidBridge.onRetrieveDataSyncId(d)}catch(e){}})();"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val httpClient: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(Dispatchers.Main)

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getAccountInfo(): JSONObject {
        return JSONObject().apply {
            put("isLoggedIn", isLoggedIn())
            put("userName", prefs.getString(KEY_USER_NAME, "Google User") ?: "Google User")
            put("userEmail", prefs.getString(KEY_USER_EMAIL, "") ?: "")
            put("userAvatar", prefs.getString(KEY_USER_AVATAR, "") ?: "")
            put("hasCookies", !prefs.getString(KEY_COOKIES, "").isNullOrBlank())
        }
    }

    fun getCookies(): String? = prefs.getString(KEY_COOKIES, null)
    fun getVisitorData(): String? = prefs.getString(KEY_VISITOR_DATA, null)
    fun getDataSyncId(): String? = prefs.getString(KEY_DATASYNC_ID, null)

    fun logout() {
        prefs.edit().clear().apply()
        try {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        } catch (ignored: Exception) {}
        GlobalLog.append(android.util.Log.INFO, "GoogleAuth", "Google account session disconnected.")
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun launchLoginDialog(activity: Activity, onComplete: (Boolean, JSONObject) -> Unit) {
        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_Light_NoActionBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#14161A"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Header bar
        val header = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#1D2026"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                140
            ).apply { gravity = Gravity.TOP }
            setPadding(32, 48, 32, 16)
        }

        val title = TextView(activity).apply {
            text = "Google & YouTube Music Sign-In"
            setTextColor(Color.WHITE)
            textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.START }
        }

        val closeBtn = TextView(activity).apply {
            text = "✕ Cancel"
            setTextColor(Color.parseColor("#E4795F"))
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END }
            setOnClickListener {
                dialog.dismiss()
                onComplete(false, getAccountInfo())
            }
        }

        header.addView(title)
        header.addView(closeBtn)

        // Progress bar
        val progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                10
            ).apply {
                gravity = Gravity.TOP
                topMargin = 140
            }
        }

        var captured = false
        var visitorData: String? = null
        var datasyncId: String? = null

        val webView = WebView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { topMargin = 150 }

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                userAgentString = USER_AGENT
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
            }

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onRetrieveVisitorData(v: String?) {
                    visitorData = v
                }

                @JavascriptInterface
                fun onRetrieveDataSyncId(d: String?) {
                    datasyncId = d
                }
            }, "AndroidBridge")

            fun checkAndCaptureCookies(url: String?) {
                if (captured || url == null) return
                val cookies = cookieManager.getCookie(url) ?: return

                val hasSapisid = cookies.contains("SAPISID=") || cookies.contains("__Secure-3PAPISID=")
                val hasSsid = cookies.contains("SSID=") || cookies.contains("SID=")

                if (hasSapisid && hasSsid) {
                    captured = true
                    cookieManager.flush()
                    GlobalLog.append(android.util.Log.INFO, "GoogleAuth", "Google auth cookies captured successfully!")

                    prefs.edit()
                        .putBoolean(KEY_IS_LOGGED_IN, true)
                        .putString(KEY_COOKIES, cookies)
                        .putString(KEY_VISITOR_DATA, visitorData ?: "")
                        .putString(KEY_DATASYNC_ID, datasyncId ?: "")
                        .apply()

                    // Try to resolve Google / YouTube profile name & avatar in background
                    scope.launch(Dispatchers.IO) {
                        resolveUserProfile(cookies)
                        withContext(Dispatchers.Main) {
                            dialog.dismiss()
                            onComplete(true, getAccountInfo())
                        }
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    progressBar.visibility = android.view.View.VISIBLE
                    checkAndCaptureCookies(url)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    progressBar.visibility = android.view.View.GONE
                    evaluateJavascript(SCRIPT_VISITOR_EXTRACTION, null)
                    checkAndCaptureCookies(url)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val targetUrl = request?.url?.toString()
                    checkAndCaptureCookies(targetUrl)
                    return false
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (newProgress >= 100) {
                        progressBar.visibility = android.view.View.GONE
                    } else {
                        progressBar.visibility = android.view.View.VISIBLE
                    }
                }
            }

            loadUrl(DEFAULT_LOGIN_URL)
        }

        root.addView(webView)
        root.addView(header)
        root.addView(progressBar)

        dialog.setContentView(root)
        dialog.show()
    }

    private suspend fun resolveUserProfile(cookies: String) {
        try {
            val req = Request.Builder()
                .url("https://music.youtube.com")
                .header("User-Agent", USER_AGENT)
                .header("Cookie", cookies)
                .build()

            val res = httpClient.newCall(req).execute()
            val body = res.body?.string().orEmpty()

            var extractedName = "Google Music User"
            var extractedAvatar = ""

            val avatarMatch = Regex("""\"avatar\":\{.*?\"url\":\"([^\"]+)\"""").find(body)
            if (avatarMatch != null) {
                extractedAvatar = avatarMatch.groupValues[1].replace("\\u0026", "&")
            }

            val nameMatch = Regex("""\"accountName\":\{.*?\"text\":\"([^\"]+)\"""").find(body)
            if (nameMatch != null) {
                extractedName = nameMatch.groupValues[1]
            }

            prefs.edit()
                .putString(KEY_USER_NAME, extractedName)
                .putString(KEY_USER_AVATAR, extractedAvatar)
                .apply()

            GlobalLog.append(android.util.Log.INFO, "GoogleAuth", "Resolved profile: $extractedName")
        } catch (e: Exception) {
            GlobalLog.append(android.util.Log.WARN, "GoogleAuth", "Profile extraction fallback: ${e.message}")
        }
    }
}
