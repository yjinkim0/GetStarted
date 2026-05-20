package com.cobopay.doorapp

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.cobopay.doorapp.databinding.ActivityMainBinding
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val main = Handler(Looper.getMainLooper())

    private val baseUrl = "https://partner.cobopay.co.kr/"
    private val username = "rowell02b"
    private val password = "rowell02b7456"

    private enum class State {
        IDLE,
        LOADING,
        AUTOMATION_READY,
        FILLING_LOGIN,
        WAIT_POST_LOGIN,
        WAIT_OTP_INPUT,
        SUBMITTING_OTP,
        ON_DASHBOARD,
        OPENING_MENU,
        CLICKING_DOOR_MENU,
        WAIT_DOOR_DIALOG,
        WAIT_DOOR_INPUT,
        SUBMITTING_DOOR,
        WAIT_SUCCESS,
        DONE,
        ERROR
    }

    private var state: State = State.IDLE
    private var automationInjected = false
    private var postLoginPolls = 0
    private var dashboardPolls = 0
    private var doorDialogPolls = 0
    private var successPolls = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        val ws: WebSettings = binding.webView.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.databaseEnabled = true
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.userAgentString = ws.userAgentString + " CobopayDoorApp/1.0"

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(binding.webView, true)

        binding.webView.addJavascriptInterface(Bridge(), "AndroidBridge")
        binding.webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                automationInjected = false
                injectAutomationScript {
                    onAutomationReady(url ?: "")
                }
            }
        }

        binding.openDoorButton.setOnClickListener { start() }
        binding.resetButton.setOnClickListener { restart() }

        setStatus(getString(R.string.status_idle))
    }

    override fun onDestroy() {
        binding.webView.removeJavascriptInterface("AndroidBridge")
        binding.webView.destroy()
        super.onDestroy()
    }

    private fun start() {
        binding.openDoorButton.isEnabled = false
        binding.progressBar.visibility = View.VISIBLE
        state = State.LOADING
        setStatus(getString(R.string.status_loading))
        binding.webView.loadUrl(baseUrl)
    }

    private fun restart() {
        state = State.IDLE
        postLoginPolls = 0
        dashboardPolls = 0
        doorDialogPolls = 0
        successPolls = 0
        binding.openDoorButton.isEnabled = true
        binding.progressBar.visibility = View.GONE
        CookieManager.getInstance().removeAllCookies(null)
        binding.webView.clearCache(true)
        binding.webView.clearHistory()
        binding.webView.loadUrl("about:blank")
        setStatus(getString(R.string.status_idle))
    }

    private fun setStatus(text: String) {
        binding.statusText.text = text
    }

    private fun injectAutomationScript(after: () -> Unit) {
        try {
            val js = assets.open("automation.js").bufferedReader().use { it.readText() }
            binding.webView.evaluateJavascript(js) {
                automationInjected = true
                after()
            }
        } catch (e: Exception) {
            Log.e(TAG, "inject failed", e)
            errorOut(e.message ?: "스크립트 주입 실패")
        }
    }

    private fun onAutomationReady(url: String) {
        Log.d(TAG, "automation ready @ $url state=$state")
        when (state) {
            State.LOADING -> {
                state = State.FILLING_LOGIN
                setStatus(getString(R.string.status_login))
                fillAndSubmitLogin()
            }
            State.WAIT_POST_LOGIN -> {
                // Page navigated after login submit — keep polling
                pollPostLogin()
            }
            State.SUBMITTING_OTP -> {
                state = State.WAIT_POST_LOGIN
                postLoginPolls = 0
                pollPostLogin()
            }
            else -> {
                // Re-inject on navigations; pollers will pick up next steps.
            }
        }
    }

    private fun fillAndSubmitLogin() {
        val js = "JSON.stringify(window.__cobopay.fillLogin(${quote(username)}, ${quote(password)}))"
        binding.webView.evaluateJavascript(js) { result ->
            val r = parse(result)
            if (r.optBoolean("ok", false)) {
                binding.webView.evaluateJavascript(
                    "JSON.stringify(window.__cobopay.submitLogin())"
                ) { submitRes ->
                    val s = parse(submitRes)
                    if (s.optBoolean("ok", false)) {
                        state = State.WAIT_POST_LOGIN
                        postLoginPolls = 0
                        main.postDelayed({ pollPostLogin() }, 1200)
                    } else {
                        errorOut("로그인 버튼을 찾지 못했습니다 (${s.optString("reason")})")
                    }
                }
            } else {
                errorOut("로그인 입력 필드를 찾지 못했습니다 (${r.optString("reason")})")
            }
        }
    }

    private fun pollPostLogin() {
        if (state != State.WAIT_POST_LOGIN) return
        postLoginPolls++
        binding.webView.evaluateJavascript(
            "JSON.stringify(window.__cobopay && window.__cobopay.checkPostLogin ? window.__cobopay.checkPostLogin() : {state:'pending'})"
        ) { raw ->
            val r = parse(raw)
            when (r.optString("state")) {
                "logged_in" -> {
                    state = State.ON_DASHBOARD
                    dashboardPolls = 0
                    setStatus(getString(R.string.status_dashboard))
                    main.postDelayed({ openUserMenu() }, 600)
                }
                "otp_required" -> {
                    state = State.WAIT_OTP_INPUT
                    setStatus(getString(R.string.status_otp))
                    askOtp()
                }
                "error" -> {
                    errorOut(r.optString("message", "로그인 실패"))
                }
                else -> {
                    if (postLoginPolls > 30) {
                        errorOut("로그인 결과를 확인할 수 없습니다.")
                    } else {
                        main.postDelayed({ pollPostLogin() }, 800)
                    }
                }
            }
        }
    }

    private fun askOtp() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "인증코드"
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.otp_dialog_title)
            .setMessage(R.string.otp_dialog_message)
            .setView(input)
            .setCancelable(false)
            .setPositiveButton(R.string.ok) { _, _ ->
                val code = input.text.toString().trim()
                if (code.isEmpty()) {
                    askOtp()
                    return@setPositiveButton
                }
                submitOtp(code)
            }
            .setNegativeButton(R.string.cancel) { _, _ -> restart() }
            .show()
    }

    private fun submitOtp(code: String) {
        state = State.SUBMITTING_OTP
        setStatus(getString(R.string.status_otp_submit))
        val js = "JSON.stringify(window.__cobopay.submitOtp(${quote(code)}))"
        binding.webView.evaluateJavascript(js) { raw ->
            val r = parse(raw)
            if (r.optBoolean("ok", false)) {
                state = State.WAIT_POST_LOGIN
                postLoginPolls = 0
                main.postDelayed({ pollPostLogin() }, 1500)
            } else {
                errorOut("인증코드 제출 실패 (${r.optString("reason")})")
            }
        }
    }

    private fun openUserMenu() {
        state = State.OPENING_MENU
        setStatus(getString(R.string.status_open_menu))
        binding.webView.evaluateJavascript(
            "JSON.stringify(window.__cobopay.openUserMenu())"
        ) { raw ->
            val r = parse(raw)
            if (r.optBoolean("ok", false)) {
                clickDoorMenu()
            } else {
                dashboardPolls++
                if (dashboardPolls > 10) {
                    errorOut("우측 상단 사용자 메뉴를 열지 못했습니다.")
                } else {
                    main.postDelayed({ openUserMenu() }, 700)
                }
            }
        }
    }

    private fun clickDoorMenu() {
        state = State.CLICKING_DOOR_MENU
        setStatus(getString(R.string.status_click_door_menu))
        main.postDelayed({
            binding.webView.evaluateJavascript(
                "JSON.stringify(window.__cobopay.clickStoreDoorMenu())"
            ) { raw ->
                val r = parse(raw)
                if (r.optBoolean("ok", false)) {
                    state = State.WAIT_DOOR_DIALOG
                    doorDialogPolls = 0
                    main.postDelayed({ waitDoorDialog() }, 500)
                } else {
                    errorOut("\"매장문 열기\" 메뉴를 찾지 못했습니다.")
                }
            }
        }, 400)
    }

    private fun waitDoorDialog() {
        if (state != State.WAIT_DOOR_DIALOG) return
        doorDialogPolls++
        binding.webView.evaluateJavascript(
            "JSON.stringify(window.__cobopay.isDoorDialogOpen())"
        ) { raw ->
            val r = parse(raw)
            if (r.optBoolean("open", false)) {
                state = State.WAIT_DOOR_INPUT
                setStatus(getString(R.string.status_select_door))
                askDoor()
            } else if (doorDialogPolls > 15) {
                errorOut("매장문 열기 대화상자가 표시되지 않았습니다.")
            } else {
                main.postDelayed({ waitDoorDialog() }, 500)
            }
        }
    }

    private fun askDoor() {
        val labels = arrayOf(getString(R.string.door1), getString(R.string.door2))
        AlertDialog.Builder(this)
            .setTitle(R.string.door_dialog_title)
            .setMessage(R.string.door_dialog_message)
            .setCancelable(false)
            .setItems(labels) { _, which ->
                submitDoor(labels[which])
            }
            .setNegativeButton(R.string.cancel) { _, _ -> restart() }
            .show()
    }

    private fun submitDoor(door: String) {
        state = State.SUBMITTING_DOOR
        setStatus(getString(R.string.status_submit_door))
        binding.webView.evaluateJavascript(
            "JSON.stringify(window.__cobopay.selectDoor(${quote(door)}))"
        ) { selRaw ->
            val s = parse(selRaw)
            if (!s.optBoolean("ok", false)) {
                errorOut("출입문을 선택하지 못했습니다 (${s.optString("reason")})")
                return@evaluateJavascript
            }
            main.postDelayed({
                binding.webView.evaluateJavascript(
                    "JSON.stringify(window.__cobopay.confirmOpenDoor())"
                ) { confRaw ->
                    val c = parse(confRaw)
                    if (c.optBoolean("ok", false)) {
                        state = State.WAIT_SUCCESS
                        successPolls = 0
                        main.postDelayed({ pollSuccess() }, 1000)
                    } else {
                        errorOut("출입문 열기 버튼을 클릭하지 못했습니다 (${c.optString("reason")})")
                    }
                }
            }, 400)
        }
    }

    private fun pollSuccess() {
        if (state != State.WAIT_SUCCESS) return
        successPolls++
        binding.webView.evaluateJavascript(
            "JSON.stringify(window.__cobopay.detectSuccess())"
        ) { raw ->
            val r = parse(raw)
            if (r.optBoolean("ok", false) || successPolls >= 3) {
                state = State.DONE
                binding.progressBar.visibility = View.GONE
                binding.openDoorButton.isEnabled = true
                setStatus(getString(R.string.status_done))
            } else {
                main.postDelayed({ pollSuccess() }, 800)
            }
        }
    }

    private fun errorOut(msg: String) {
        state = State.ERROR
        binding.progressBar.visibility = View.GONE
        binding.openDoorButton.isEnabled = true
        setStatus(getString(R.string.status_error, msg))
    }

    private fun parse(raw: String?): JSONObject {
        if (raw.isNullOrBlank() || raw == "null") return JSONObject()
        return try {
            val unquoted = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"_\":$raw}").getString("_")
            } else raw
            JSONObject(unquoted)
        } catch (e: Exception) {
            JSONObject()
        }
    }

    private fun quote(s: String): String {
        val escaped = s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        return "\"$escaped\""
    }

    inner class Bridge {
        @JavascriptInterface
        fun log(msg: String) {
            Log.d(TAG, "JS: $msg")
        }

        @JavascriptInterface
        fun onEvent(event: String, data: String) {
            Log.d(TAG, "JS event: $event $data")
        }
    }

    companion object {
        private const val TAG = "CobopayDoor"
    }
}
