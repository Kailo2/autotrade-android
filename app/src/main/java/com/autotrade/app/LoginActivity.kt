package com.autotrade.app

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Native first screen of the AutoTrade app.
 * First the user picks the account type (dealer or customer); the two panels
 * and accounts are fully separate. Login and signup use a mobile number and an
 * SMS one-time code sent by the live server. No web page is loaded here.
 */
class LoginActivity : AppCompatActivity() {

    private enum class Step { ROLE, PHONE, CODE, SIGNUP, DONE }
    private enum class Role { DEALER, CUSTOMER }
    private enum class Mode { LOGIN, SIGNUP }

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val fonts = HashMap<String, Typeface>()

    private lateinit var scroll: ScrollView
    private lateinit var formTitle: TextView
    private lateinit var formSubtitle: TextView
    private lateinit var stepRole: View
    private lateinit var stepPhone: View
    private lateinit var stepCode: View
    private lateinit var stepSignup: View
    private lateinit var roleDealerBtn: Button
    private lateinit var roleCustomerBtn: Button
    private lateinit var phoneInput: EditText
    private lateinit var phoneError: TextView
    private lateinit var getCodeBtn: Button
    private lateinit var codeSentTo: TextView
    private lateinit var codeInput: EditText
    private lateinit var codeError: TextView
    private lateinit var verifyBtn: Button
    private lateinit var resendBtn: TextView
    private lateinit var changePhoneBtn: TextView
    private lateinit var signupForm: View
    private lateinit var customerSignupForm: View
    private lateinit var signupDone: View
    private lateinit var dealerNameInput: EditText
    private lateinit var ownerNameInput: EditText
    private lateinit var nationalIdInput: EditText
    private lateinit var senfCodeInput: EditText
    private lateinit var licenseNumberInput: EditText
    private lateinit var signupError: TextView
    private lateinit var submitSignupBtn: Button
    private lateinit var customerNameInput: EditText
    private lateinit var customerCityInput: EditText
    private lateinit var customerSignupError: TextView
    private lateinit var submitCustomerSignupBtn: Button
    private lateinit var signupDoneText: TextView
    private lateinit var backToLoginBtn: Button
    private lateinit var switchPrompt: TextView
    private lateinit var switchModeBtn: TextView
    private lateinit var changeRoleBtn: TextView
    private lateinit var progress: ProgressBar

    private var step = Step.ROLE
    private var role = Role.DEALER
    private var mode = Mode.LOGIN
    private var phone = ""
    private var resendLeft = 0
    private var signupToken = ""
    private var busy = false
    private var signupCompleted = false

    private val ticker = object : Runnable {
        override fun run() {
            if (resendLeft > 0) {
                resendLeft--
                updateResend()
                if (resendLeft > 0) main.postDelayed(this, 1000)
            } else {
                updateResend()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        scroll = findViewById(R.id.loginRoot)
        formTitle = findViewById(R.id.formTitle)
        formSubtitle = findViewById(R.id.formSubtitle)
        stepRole = findViewById(R.id.stepRole)
        stepPhone = findViewById(R.id.stepPhone)
        stepCode = findViewById(R.id.stepCode)
        stepSignup = findViewById(R.id.stepSignup)
        roleDealerBtn = findViewById(R.id.roleDealerBtn)
        roleCustomerBtn = findViewById(R.id.roleCustomerBtn)
        phoneInput = findViewById(R.id.phoneInput)
        phoneError = findViewById(R.id.phoneError)
        getCodeBtn = findViewById(R.id.getCodeBtn)
        codeSentTo = findViewById(R.id.codeSentTo)
        codeInput = findViewById(R.id.codeInput)
        codeError = findViewById(R.id.codeError)
        verifyBtn = findViewById(R.id.verifyBtn)
        resendBtn = findViewById(R.id.resendBtn)
        changePhoneBtn = findViewById(R.id.changePhoneBtn)
        signupForm = findViewById(R.id.signupForm)
        customerSignupForm = findViewById(R.id.customerSignupForm)
        signupDone = findViewById(R.id.signupDone)
        dealerNameInput = findViewById(R.id.dealerNameInput)
        ownerNameInput = findViewById(R.id.ownerNameInput)
        nationalIdInput = findViewById(R.id.nationalIdInput)
        senfCodeInput = findViewById(R.id.senfCodeInput)
        licenseNumberInput = findViewById(R.id.licenseNumberInput)
        signupError = findViewById(R.id.signupError)
        submitSignupBtn = findViewById(R.id.submitSignupBtn)
        customerNameInput = findViewById(R.id.customerNameInput)
        customerCityInput = findViewById(R.id.customerCityInput)
        customerSignupError = findViewById(R.id.customerSignupError)
        submitCustomerSignupBtn = findViewById(R.id.submitCustomerSignupBtn)
        signupDoneText = findViewById(R.id.signupDoneText)
        backToLoginBtn = findViewById(R.id.backToLoginBtn)
        switchPrompt = findViewById(R.id.switchPrompt)
        switchModeBtn = findViewById(R.id.switchModeBtn)
        changeRoleBtn = findViewById(R.id.changeRoleBtn)
        progress = findViewById(R.id.loginProgress)

        applyFonts(findViewById(android.R.id.content))
        bold(
            findViewById(R.id.brandTitle),
            formTitle, getCodeBtn, verifyBtn, submitSignupBtn, submitCustomerSignupBtn,
            roleDealerBtn, roleCustomerBtn, backToLoginBtn, switchModeBtn, resendBtn
        )

        roleDealerBtn.setOnClickListener { chooseRole(Role.DEALER, true) }
        roleCustomerBtn.setOnClickListener { chooseRole(Role.CUSTOMER, true) }
        getCodeBtn.setOnClickListener { requestCode() }
        verifyBtn.setOnClickListener { verifyCode() }
        resendBtn.setOnClickListener {
            if (resendLeft == 0 && !busy) sendOtp(phone, fromResend = true)
        }
        changePhoneBtn.setOnClickListener { resetToPhone() }
        switchModeBtn.setOnClickListener {
            mode = if (mode == Mode.LOGIN) Mode.SIGNUP else Mode.LOGIN
            resetToPhone()
        }
        changeRoleBtn.setOnClickListener {
            main.removeCallbacks(ticker)
            resendLeft = 0
            signupToken = ""
            showStep(Step.ROLE)
        }
        backToLoginBtn.setOnClickListener {
            mode = Mode.LOGIN
            resetToPhone()
        }
        submitSignupBtn.setOnClickListener { submitDealerSignup() }
        submitCustomerSignupBtn.setOnClickListener { submitCustomerSignup() }
        phoneInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                requestCode()
                true
            } else false
        }
        codeInput.addTextChangedListener(SimpleWatcher { if (codeError.visibility == View.VISIBLE) codeError.visibility = View.GONE })
        phoneInput.addTextChangedListener(SimpleWatcher { if (phoneError.visibility == View.VISIBLE) phoneError.visibility = View.INVISIBLE })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (busy) return
                when (step) {
                    Step.ROLE -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                    Step.PHONE -> showStep(Step.ROLE)
                    else -> resetToPhone()
                }
            }
        })

        resetToPhone()
        resumeSavedSession()
    }

    // ==================== STARTUP ====================
    /** If a valid session is already stored, skip the login screen. */
    private fun resumeSavedSession() {
        if (SessionStore.read(this) == null) return
        val token = SessionStore.token(this)
        if (token.isEmpty()) {
            SessionStore.clear(this)
            return
        }
        setBusy(true)
        apiCall({ ApiClient.getJson("/api/auth/me", token) }) { res ->
            setBusy(false)
            if (res.status == 401 || res.status == 403) {
                SessionStore.clear(this)
            } else {
                goToApp()
            }
        }
    }

    private fun goToApp() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    // ==================== ROLE ====================
    private fun chooseRole(r: Role, login: Boolean) {
        role = r
        mode = if (login) Mode.LOGIN else Mode.SIGNUP
        showStep(Step.PHONE)
    }

    private fun isCustomer(): Boolean = role == Role.CUSTOMER

    // ==================== PHONE ====================
    private fun requestCode() {
        if (busy) return
        val p = normalizePhone(phoneInput.text.toString())
        if (!isValidPhone(p)) {
            showPhoneError("شماره موبایل نامعتبر است؛ نمونه: ۰۹۱۲۳۴۵۶۷۸۹")
            return
        }
        phone = p
        sendOtp(p, fromResend = false)
    }

    private fun sendOtp(targetPhone: String, fromResend: Boolean) {
        if (busy) return
        phoneError.visibility = View.INVISIBLE
        codeError.visibility = View.GONE
        setBusy(true)
        val payload = JSONObject().put("phone", targetPhone).put("role", if (isCustomer()) "customer" else "dealer")
        apiCall({ ApiClient.postJson("/api/auth/otp/request", payload) }) { res ->
            setBusy(false)
            val data = parse(res.body)
            if (res.status == 200 && data != null && data.optBoolean("ok")) {
                resendLeft = data.optInt("resendIn", 60).coerceAtLeast(15)
                codeInput.setText("")
                val masked = data.optString("maskedPhone", targetPhone)
                codeSentTo.text = "کد ۶ رقمی به شماره $masked پیامک شد. آن را وارد کنید."
                showStep(Step.CODE)
                main.removeCallbacks(ticker)
                updateResend()
                if (resendLeft > 0) main.postDelayed(ticker, 1000)
                codeInput.requestFocus()
            } else {
                val retry = data?.optInt("retryAfter", 0) ?: 0
                val msg = data?.optString("error")?.takeIf { it.isNotEmpty() } ?: networkError(res.status)
                if (fromResend && res.status == 429 && retry > 0) {
                    resendLeft = retry
                    updateResend()
                    if (codeError.visibility != View.VISIBLE) {
                        codeError.text = msg
                        codeError.visibility = View.VISIBLE
                    }
                    main.removeCallbacks(ticker)
                    main.postDelayed(ticker, 1000)
                } else if (step == Step.CODE) {
                    codeError.text = msg
                    codeError.visibility = View.VISIBLE
                } else {
                    showPhoneError(msg)
                }
            }
        }
    }

    // ==================== CODE ====================
    private fun verifyCode() {
        if (busy) return
        val code = toEnglishDigits(codeInput.text.toString()).filter { it.isDigit() }
        if (code.length != 6) {
            showCodeError("کد تایید باید ۶ رقم باشد.")
            return
        }
        codeError.visibility = View.GONE
        setBusy(true)
        val payload = JSONObject()
            .put("phone", phone)
            .put("code", code)
            .put("role", if (isCustomer()) "customer" else "dealer")
        apiCall({ ApiClient.postJson("/api/auth/otp/verify", payload) }) { res ->
            setBusy(false)
            val data = parse(res.body)
            if (res.status == 200 && data != null && data.optBoolean("ok")) {
                val token = data.optString("token")
                if (token.isNotEmpty()) {
                    if (isCustomer()) {
                        val customer = data.optJSONObject("customer")
                        if (customer != null) {
                            SessionStore.save(this, token, "customer", customer)
                            goToApp()
                            return@apiCall
                        }
                    } else {
                        val dealer = data.optJSONObject("dealer")
                        if (dealer != null) {
                            SessionStore.save(this, token, "dealer", dealer)
                            goToApp()
                            return@apiCall
                        }
                    }
                }
                val st = data.optString("signupToken")
                if (st.isNotEmpty()) {
                    signupToken = st
                    openSignup()
                    return@apiCall
                }
            }
            val msg = data?.optString("error")?.takeIf { it.isNotEmpty() } ?: networkError(res.status)
            showCodeError(msg)
        }
    }

    // ==================== SIGNUP ====================
    private fun openSignup() {
        signupForm.visibility = if (isCustomer()) View.GONE else View.VISIBLE
        customerSignupForm.visibility = if (isCustomer()) View.VISIBLE else View.GONE
        signupDone.visibility = View.GONE
        signupError.visibility = View.GONE
        customerSignupError.visibility = View.GONE
        signupCompleted = false
        if (isCustomer()) {
            customerNameInput.setText("")
            customerCityInput.setText("")
        } else {
            dealerNameInput.setText("")
            ownerNameInput.setText("")
            nationalIdInput.setText("")
            senfCodeInput.setText("")
            licenseNumberInput.setText("")
        }
        showStep(Step.SIGNUP)
        if (isCustomer()) {
            formTitle.text = "تکمیل ثبت‌نام مشتری"
            formSubtitle.text = "شماره موبایل شما تایید شد. نام خود را وارد کنید تا حساب مشتری ساخته شود."
        } else {
            formTitle.text = "تکمیل ثبت‌نام نمایشگاه"
            formSubtitle.text = "شماره موبایل شما تایید شد. اطلاعات نمایشگاه را وارد کنید تا برای تأیید مدیر ارسال شود."
        }
    }

    private fun submitDealerSignup() {
        if (busy) return
        val dealerName = dealerNameInput.text.toString().trim()
        val ownerName = ownerNameInput.text.toString().trim()
        val nationalId = toEnglishDigits(nationalIdInput.text.toString()).trim()
        val senfCode = toEnglishDigits(senfCodeInput.text.toString()).replace(Regex("[\\s-]"), "").trim()
        val licenseNumber = toEnglishDigits(licenseNumberInput.text.toString()).replace(Regex("[\\s-]"), "").trim()
        val err = when {
            signupToken.isEmpty() -> "زمان تایید شماره موبایل به پایان رسیده است؛ دوباره کد تایید بگیرید."
            dealerName.length < 3 -> "نام نمایشگاه را کامل وارد کنید."
            ownerName.length < 3 -> "نام و نام خانوادگی مالک را وارد کنید."
            !isValidNationalId(nationalId) -> "کد ملی نامعتبر است؛ باید ۱۰ رقم با رقم کنترلی صحیح باشد."
            !isValidSenfCode(senfCode) -> "کد اصناف نامعتبر است؛ باید ۱۰ رقم باشد و با رقم ۱ تا ۹ شروع شود (مثال: ۱۲۳۴۵۶۷۸۹۱)."
            !isValidLicenseNumber(licenseNumber) -> "شماره پروانه کسب نامعتبر است؛ باید ۵ تا ۱۰ رقم باشد و با رقم ۱ تا ۹ شروع شود (مثال: ۱۲۳۴۵۶)."
            else -> ""
        }
        if (err.isNotEmpty()) {
            showSignupError(signupError, err)
            return
        }
        signupError.visibility = View.GONE
        setBusy(true)
        val payload = JSONObject()
            .put("dealerName", dealerName)
            .put("ownerName", ownerName)
            .put("country", "ایران")
            .put("city", "مشهد")
            .put("address", "")
            .put("dealerPhone", "")
            .put("nationalId", nationalId)
            .put("senfCode", senfCode)
            .put("licenseNumber", licenseNumber)
            .put("phone", phone)
            .put("signupToken", signupToken)
        apiCall({ ApiClient.postJson("/api/auth/register", payload) }) { res ->
            setBusy(false)
            val data = parse(res.body)
            if ((res.status == 200 || res.status == 201) && data != null && data.optBoolean("ok")) {
                signupCompleted = true
                signupForm.visibility = View.GONE
                customerSignupForm.visibility = View.GONE
                signupDone.visibility = View.VISIBLE
                showStep(Step.DONE)
                formTitle.text = "ثبت‌نام انجام شد"
                formSubtitle.text = "درخواست ثبت‌نام نمایشگاه شما دریافت شد."
                val msg = data.optString("message").takeIf { it.isNotEmpty() }
                    ?: "ثبت‌نام ثبت شد و در انتظار تأیید مدیر است."
                signupDoneText.text = "$msg\n\nپس از تأیید مدیر، با همین شماره موبایل و کد تایید وارد پنل نمایشگاه‌دار شوید."
            } else {
                val msg = data?.optString("error")?.takeIf { it.isNotEmpty() } ?: networkError(res.status)
                showSignupError(signupError, msg)
            }
        }
    }

    private fun submitCustomerSignup() {
        if (busy) return
        val name = customerNameInput.text.toString().trim()
        val city = customerCityInput.text.toString().trim()
        val err = when {
            signupToken.isEmpty() -> "زمان تایید شماره موبایل به پایان رسیده است؛ دوباره کد تایید بگیرید."
            name.length < 2 -> "نام و نام خانوادگی را وارد کنید."
            else -> ""
        }
        if (err.isNotEmpty()) {
            showSignupError(customerSignupError, err)
            return
        }
        customerSignupError.visibility = View.GONE
        setBusy(true)
        val payload = JSONObject()
            .put("name", name)
            .put("city", city)
            .put("signupToken", signupToken)
        apiCall({ ApiClient.postJson("/api/auth/customer/register", payload) }) { res ->
            setBusy(false)
            val data = parse(res.body)
            if ((res.status == 200 || res.status == 201) && data != null && data.optBoolean("ok")) {
                val token = data.optString("token")
                val customer = data.optJSONObject("customer")
                if (token.isNotEmpty() && customer != null) {
                    SessionStore.save(this, token, "customer", customer)
                    goToApp()
                    return@apiCall
                }
            }
            val msg = data?.optString("error")?.takeIf { it.isNotEmpty() } ?: networkError(res.status)
            showSignupError(customerSignupError, msg)
        }
    }

    // ==================== UI HELPERS ====================
    private fun resetToPhone() {
        main.removeCallbacks(ticker)
        resendLeft = 0
        signupToken = ""
        signupCompleted = false
        codeError.visibility = View.GONE
        phoneError.visibility = View.INVISIBLE
        showStep(Step.PHONE)
    }

    private fun showStep(s: Step) {
        step = s
        stepRole.visibility = if (s == Step.ROLE) View.VISIBLE else View.GONE
        stepPhone.visibility = if (s == Step.PHONE) View.VISIBLE else View.GONE
        stepCode.visibility = if (s == Step.CODE) View.VISIBLE else View.GONE
        stepSignup.visibility = if (s == Step.SIGNUP || s == Step.DONE) View.VISIBLE else View.GONE
        if (s == Step.SIGNUP || s == Step.DONE) {
            signupForm.visibility = if (s == Step.DONE || isCustomer()) View.GONE else View.VISIBLE
            customerSignupForm.visibility = if (s == Step.DONE || !isCustomer()) View.GONE else View.VISIBLE
            signupDone.visibility = if (s == Step.DONE) View.VISIBLE else View.GONE
        }
        when (s) {
            Step.ROLE -> {
                formTitle.text = "نمایشگاه‌دار هستید یا مشتری؟"
                formSubtitle.text = "حساب و پنل هر گروه جداست. نوع حساب خود را انتخاب کنید."
            }
            Step.PHONE -> updateModeUi()
            Step.CODE -> {
                formTitle.text = "کد تایید را وارد کنید"
                formSubtitle.text = "کد ۶ رقمی که برای شما پیامک شد را وارد کنید."
            }
            else -> {}
        }
        scroll.post { scroll.scrollTo(0, 0) }
    }

    private fun updateModeUi() {
        val panel = if (isCustomer()) "مشتری" else "نمایشگاه‌دار"
        if (mode == Mode.LOGIN) {
            formTitle.text = "ورود به پنل $panel"
            formSubtitle.text = "شماره موبایل خود را وارد کنید تا کد تایید برایتان پیامک شود. اگر حساب ندارید، همان‌جا ثبت‌نام کنید."
            getCodeBtn.text = "دریافت کد تایید"
            switchPrompt.text = "حساب $panel ندارید؟"
            switchModeBtn.text = "ثبت‌نام"
        } else {
            formTitle.text = "ثبت‌نام $panel"
            formSubtitle.text = "برای شروع ثبت‌نام، شماره موبایل خود را وارد کنید تا کد تایید برایتان پیامک شود."
            getCodeBtn.text = "دریافت کد ثبت‌نام"
            switchPrompt.text = "قبلاً ثبت‌نام کرده‌اید؟"
            switchModeBtn.text = "ورود به حساب"
        }
    }

    private fun updateResend() {
        if (resendLeft > 0) {
            resendBtn.text = "ارسال مجدد کد تا ${toPersianDigits(resendLeft.toString())} ثانیه"
            resendBtn.alpha = 0.45f
            resendBtn.isEnabled = false
        } else {
            resendBtn.text = "ارسال مجدد کد"
            resendBtn.alpha = if (busy) 0.45f else 1f
            resendBtn.isEnabled = !busy
        }
    }

    private fun setBusy(b: Boolean) {
        busy = b
        progress.visibility = if (b) View.VISIBLE else View.GONE
        getCodeBtn.isEnabled = !b
        verifyBtn.isEnabled = !b
        submitSignupBtn.isEnabled = !b
        submitCustomerSignupBtn.isEnabled = !b
        getCodeBtn.alpha = if (b) 0.6f else 1f
        verifyBtn.alpha = if (b) 0.6f else 1f
        submitSignupBtn.alpha = if (b) 0.6f else 1f
        submitCustomerSignupBtn.alpha = if (b) 0.6f else 1f
        updateResend()
    }

    private fun showPhoneError(msg: String) {
        phoneError.text = msg
        phoneError.visibility = if (msg.isEmpty()) View.INVISIBLE else View.VISIBLE
    }

    private fun showCodeError(msg: String) {
        codeError.text = msg
        codeError.visibility = View.VISIBLE
    }

    private fun showSignupError(el: TextView, msg: String) {
        el.text = msg
        el.visibility = View.VISIBLE
    }

    private fun networkError(status: Int): String {
        return if (status <= 0) "ارتباط با سرور برقرار نشد؛ اینترنت خود را بررسی کنید."
        else "خطا در سرور (کد $status)؛ کمی بعد دوباره تلاش کنید."
    }

    private fun parse(body: String): JSONObject? {
        return try {
            if (body.isBlank()) null else JSONObject(body)
        } catch (e: Exception) {
            null
        }
    }

    private fun apiCall(work: () -> ApiClient.Result, onDone: (ApiClient.Result) -> Unit) {
        io.execute {
            val res = try {
                work()
            } catch (e: Exception) {
                ApiClient.Result(0, "")
            }
            main.post { onDone(res) }
        }
    }

    // ==================== INPUT / TEXT ====================
    private fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val out = when (ch) {
                in '۰'..'۹' -> '0' + (ch - '۰')
                in '٠'..'٩' -> '0' + (ch - '٠')
                else -> ch
            }
            sb.append(out)
        }
        return sb.toString()
    }

    private fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(if (ch in '0'..'9') '۰' + (ch - '0') else ch)
        }
        return sb.toString()
    }

    private fun normalizePhone(raw: String): String {
        var s = toEnglishDigits(raw).filter { it.isDigit() }
        if (s.startsWith("0098")) s = "0" + s.substring(4)
        else if (s.startsWith("98") && s.length == 12) s = "0" + s.substring(2)
        else if (s.startsWith("9") && s.length == 10) s = "0" + s
        return s
    }

    private fun isValidPhone(p: String): Boolean = Regex("^09\\d{9}$").matches(p)

    // Iranian guild code (کد اصناف / شناسه صنفی): exactly 10 digits, first digit 1-9. Format check only.
    private fun isValidSenfCode(code: String): Boolean = Regex("^[1-9]\\d{9}$").matches(code)

    // Iranian business license number (شماره پروانه کسب): 5 to 10 digits, first digit 1-9. Format check only.
    private fun isValidLicenseNumber(num: String): Boolean = Regex("^[1-9]\\d{4,9}$").matches(num)

    private fun isValidNationalId(raw: String): Boolean {
        val s = toEnglishDigits(raw).trim()
        if (!Regex("^\\d{10}$").matches(s)) return false
        if (Regex("^(\\d)\\1{9}$").matches(s)) return false
        var sum = 0
        for (i in 0..8) sum += (s[i] - '0') * (10 - i)
        val rem = sum % 11
        val check = s[9] - '0'
        return if (rem < 2) check == rem else check == 11 - rem
    }

    // ==================== FONTS ====================
    private fun font(weight: String): Typeface? {
        fonts[weight]?.let { return it }
        return try {
            val tf = Typeface.createFromAsset(assets, "fonts/Vazirmatn-$weight.ttf")
            fonts[weight] = tf
            tf
        } catch (e: Exception) {
            null
        }
    }

    private fun applyFonts(v: View) {
        if (v is TextView) {
            font("Regular")?.let { v.typeface = it }
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) applyFonts(v.getChildAt(i))
        }
    }

    private fun bold(vararg views: TextView) {
        for (v in views) font("Bold")?.let { v.typeface = it }
    }

    private class SimpleWatcher(private val onChange: () -> Unit) : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onChange()
        override fun afterTextChanged(s: android.text.Editable?) {}
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }
}
