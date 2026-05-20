(function () {
    if (window.__CobopayAutomation__) return;
    window.__CobopayAutomation__ = true;

    const log = function (msg) {
        try { if (window.AndroidBridge && AndroidBridge.log) AndroidBridge.log(String(msg)); } catch (e) {}
    };

    const post = function (event, data) {
        try {
            if (window.AndroidBridge && AndroidBridge.onEvent) {
                AndroidBridge.onEvent(event, data ? JSON.stringify(data) : "");
            }
        } catch (e) {}
    };

    function isVisible(el) {
        if (!el) return false;
        const rect = el.getBoundingClientRect();
        if (rect.width === 0 && rect.height === 0) return false;
        const style = window.getComputedStyle(el);
        if (style.display === "none" || style.visibility === "hidden" || style.opacity === "0") return false;
        return true;
    }

    function getText(el) {
        return ((el.innerText || el.textContent) || "").replace(/\s+/g, " ").trim();
    }

    function findClickableByText(text, root) {
        root = root || document;
        const exact = [];
        const partial = [];
        const all = root.querySelectorAll('button, a, [role="button"], li, span, div, p');
        for (const el of all) {
            if (!isVisible(el)) continue;
            const t = getText(el);
            if (!t) continue;
            if (t === text) exact.push(el);
            else if (t.indexOf(text) !== -1) partial.push(el);
        }
        const pickShortest = function (arr) {
            arr.sort(function (a, b) { return getText(a).length - getText(b).length; });
            return arr[0] || null;
        };
        return pickShortest(exact) || pickShortest(partial);
    }

    function setNativeValue(el, value) {
        const proto = el instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
        const setter = Object.getOwnPropertyDescriptor(proto, "value").set;
        setter.call(el, value);
        el.dispatchEvent(new Event("input", { bubbles: true }));
        el.dispatchEvent(new Event("change", { bubbles: true }));
    }

    function findLoginInputs() {
        const inputs = Array.from(document.querySelectorAll("input")).filter(isVisible);
        let idInput = null, pwInput = null;
        for (const el of inputs) {
            const type = (el.getAttribute("type") || "text").toLowerCase();
            if (type === "password" && !pwInput) pwInput = el;
        }
        for (const el of inputs) {
            if (el === pwInput) continue;
            const type = (el.getAttribute("type") || "text").toLowerCase();
            if (type === "hidden" || type === "submit") continue;
            const hint = ((el.name || "") + " " + (el.id || "") + " " + (el.placeholder || "") + " " + (el.getAttribute("aria-label") || "")).toLowerCase();
            if (hint.indexOf("pass") !== -1) continue;
            if (!idInput) idInput = el;
        }
        return { idInput: idInput, pwInput: pwInput };
    }

    function findOtpInput() {
        const inputs = Array.from(document.querySelectorAll("input")).filter(isVisible);
        for (const el of inputs) {
            const type = (el.getAttribute("type") || "text").toLowerCase();
            if (type === "password" || type === "hidden" || type === "submit") continue;
            const hint = ((el.name || "") + " " + (el.id || "") + " " + (el.placeholder || "") + " " + (el.getAttribute("aria-label") || "")).toLowerCase();
            if (hint.indexOf("otp") !== -1 || hint.indexOf("auth") !== -1 || hint.indexOf("code") !== -1 ||
                hint.indexOf("인증") !== -1 || el.placeholder && el.placeholder.indexOf("인증") !== -1) {
                return el;
            }
        }
        // fallback: only one text input on page after login attempt
        const visibleText = inputs.filter(function (el) {
            const t = (el.getAttribute("type") || "text").toLowerCase();
            return t !== "password" && t !== "hidden" && t !== "submit";
        });
        if (visibleText.length === 1) return visibleText[0];
        return null;
    }

    function isLoggedIn() {
        // Heuristic: dashboard-only indicators. Avoid generic words that may appear on the login page.
        const body = (document.body && document.body.innerText) || "";
        if (body.indexOf("로그아웃") !== -1) return true;
        if (body.indexOf("헬프센터") !== -1) return true;
        if (body.indexOf("와우플 연동") !== -1) return true;
        if (body.indexOf("마스터QR코드") !== -1) return true;
        if (body.indexOf("키오스크 재부팅") !== -1) return true;
        // Password input gone is a strong signal we left login page.
        const stillHasPw = !!document.querySelector("input[type='password']");
        if (!stillHasPw && body.indexOf("로그인") === -1) return true;
        return false;
    }

    function detectLoginError() {
        const body = (document.body && document.body.innerText) || "";
        if (body.indexOf("비밀번호가 일치") !== -1 || body.indexOf("아이디 또는 비밀번호") !== -1 ||
            body.indexOf("로그인 정보") !== -1) {
            return "로그인 정보가 올바르지 않습니다.";
        }
        return null;
    }

    function detectOtpPage() {
        const body = (document.body && document.body.innerText) || "";
        const indicators = ["인증코드", "인증 코드", "OTP", "인증번호", "본인 인증", "이메일 인증", "SMS 인증"];
        for (const w of indicators) if (body.indexOf(w) !== -1) return true;
        return !!findOtpInput();
    }

    // --- Actions exposed to Android ---

    window.__cobopay = {
        log: log,
        ping: function () { return "ok"; },

        fillLogin: function (id, pw) {
            const found = findLoginInputs();
            if (!found.idInput || !found.pwInput) return { ok: false, reason: "input_not_found" };
            setNativeValue(found.idInput, id);
            setNativeValue(found.pwInput, pw);
            return { ok: true };
        },

        submitLogin: function () {
            const btn = findClickableByText("로그인");
            if (btn) { btn.click(); return { ok: true, method: "click" }; }
            // fallback: submit nearest form
            const found = findLoginInputs();
            if (found.pwInput && found.pwInput.form) {
                found.pwInput.form.submit();
                return { ok: true, method: "submit" };
            }
            return { ok: false, reason: "login_btn_not_found" };
        },

        checkPostLogin: function () {
            if (isLoggedIn()) return { state: "logged_in" };
            if (detectOtpPage()) return { state: "otp_required" };
            const err = detectLoginError();
            if (err) return { state: "error", message: err };
            return { state: "pending" };
        },

        submitOtp: function (code) {
            const otpInput = findOtpInput();
            if (!otpInput) return { ok: false, reason: "otp_input_not_found" };
            setNativeValue(otpInput, code);
            const btn = findClickableByText("확인") ||
                        findClickableByText("인증") ||
                        findClickableByText("제출") ||
                        findClickableByText("로그인");
            if (btn) { btn.click(); return { ok: true }; }
            if (otpInput.form) { otpInput.form.submit(); return { ok: true, method: "submit" }; }
            return { ok: false, reason: "submit_btn_not_found" };
        },

        openUserMenu: function () {
            // Try to find the user chip in the top-right that contains the user's name parentheses + person icon.
            // Heuristic: clickable element near top-right containing user-icon/avatar or text matching "(...)".
            const candidates = [];
            const all = document.querySelectorAll("button, [role='button'], a, div, span, img, svg");
            for (const el of all) {
                if (!isVisible(el)) continue;
                const rect = el.getBoundingClientRect();
                if (rect.top > 200) continue; // top region only
                if (rect.right < window.innerWidth - 400) continue; // right side only
                const t = getText(el);
                const ariaLabel = (el.getAttribute("aria-label") || "").toLowerCase();
                if (ariaLabel.indexOf("user") !== -1 || ariaLabel.indexOf("menu") !== -1 ||
                    ariaLabel.indexOf("profile") !== -1) {
                    candidates.push({ el: el, score: 10 });
                    continue;
                }
                if (el.tagName === "IMG" || el.tagName === "SVG") {
                    candidates.push({ el: el, score: 5 });
                    continue;
                }
                if (t && t.length < 50 && /\(.+\)/.test(t)) {
                    candidates.push({ el: el, score: 8 });
                }
            }
            // Pick the one closest to the top-right corner with highest score
            candidates.sort(function (a, b) {
                if (b.score !== a.score) return b.score - a.score;
                const ra = a.el.getBoundingClientRect();
                const rb = b.el.getBoundingClientRect();
                return (window.innerWidth - rb.right) - (window.innerWidth - ra.right);
            });
            for (const c of candidates) {
                // Walk up to a clickable ancestor if needed
                let target = c.el;
                let walker = target;
                for (let i = 0; i < 5 && walker; i++) {
                    if (walker.tagName === "BUTTON" || walker.getAttribute("role") === "button" ||
                        window.getComputedStyle(walker).cursor === "pointer") {
                        target = walker;
                        break;
                    }
                    walker = walker.parentElement;
                }
                try { target.click(); } catch (e) {}
                // If after click "매장문 열기" appears, success
                if (findClickableByText("매장문 열기")) {
                    return { ok: true };
                }
            }
            // last resort: maybe menu is already open
            if (findClickableByText("매장문 열기")) return { ok: true };
            return { ok: false, reason: "user_menu_not_found" };
        },

        clickStoreDoorMenu: function () {
            const btn = findClickableByText("매장문 열기");
            if (!btn) return { ok: false, reason: "store_door_menu_not_found" };
            btn.click();
            return { ok: true };
        },

        isDoorDialogOpen: function () {
            // Detect the modal — look for "출입문" label and the dropdown
            const body = (document.body && document.body.innerText) || "";
            if (body.indexOf("출입문") === -1) return { open: false };
            // Look for combobox/select
            const sel = document.querySelector("select") || document.querySelector("[role='combobox']");
            return { open: true, hasSelect: !!sel };
        },

        selectDoor: function (doorLabel) {
            // doorLabel: "출입문1" or "출입문2"
            // Native <select>
            const select = document.querySelector("select");
            if (select) {
                for (const opt of select.options) {
                    if ((opt.text || "").trim() === doorLabel || (opt.value || "").indexOf(doorLabel) !== -1) {
                        select.value = opt.value;
                        select.dispatchEvent(new Event("change", { bubbles: true }));
                        return { ok: true, method: "select" };
                    }
                }
            }
            // Custom dropdown (e.g., Ant/Material): click trigger, then click matching option
            const triggers = document.querySelectorAll("[role='combobox'], .ant-select, .MuiSelect-root, [class*='select' i]");
            for (const trig of triggers) {
                if (!isVisible(trig)) continue;
                try { trig.click(); } catch (e) {}
            }
            // Wait a tick and find option element by text
            const opt = findClickableByText(doorLabel);
            if (opt) {
                opt.click();
                return { ok: true, method: "click_option" };
            }
            return { ok: false, reason: "door_option_not_found" };
        },

        confirmOpenDoor: function () {
            const btn = findClickableByText("출입문 열기");
            if (!btn) return { ok: false, reason: "confirm_btn_not_found" };
            btn.click();
            return { ok: true };
        },

        detectSuccess: function () {
            const body = (document.body && document.body.innerText) || "";
            if (body.indexOf("열렸") !== -1 || body.indexOf("열림") !== -1 ||
                body.indexOf("성공") !== -1 || body.indexOf("완료") !== -1) {
                return { ok: true };
            }
            return { ok: false };
        }
    };

    post("ready", { url: location.href });
})();
