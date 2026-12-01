package com.tokenwatch.data.web

import com.tokenwatch.domain.model.AiProvider

data class UsagePageSpec(
    val provider: AiProvider,
    val url: String,
    val allowedHosts: Set<String>,
    val extractionScript: String,
    /** Where the visible sign-in screen starts. Defaults to the usage page. */
    val signInUrl: String = url,
) {
    /**
     * Cookie domains holding this provider's own sign-in. Shared Google and Apple sign-in is left
     * out so signing out of one provider doesn't sign you out of the others; Gemini's own sign-in
     * is the Google account, so it does include google.com.
     */
    val sessionDomains: Set<String> = when (provider) {
        AiProvider.CLAUDE -> setOf("claude.ai", "anthropic.com")
        AiProvider.CODEX -> setOf("chatgpt.com", "openai.com")
        AiProvider.GEMINI -> setOf("gemini.google.com", "google.com")
        AiProvider.COPILOT -> setOf("github.com")
        // x.com stays out: it's shared X sign-in, like Google and Apple for the others.
        AiProvider.GROK -> setOf("grok.com", "x.ai")
    }

    /**
     * Whether the usage page is the site's bare home page (Grok's usage opens as a settings panel over
     * grok.com/?_s=usage). A bare home page then can't mean signed out, so the reader decides that itself.
     */
    val usageIsHomePage: Boolean = runCatching { java.net.URI(url).path.isNullOrEmpty() || java.net.URI(url).path == "/" }
        .getOrDefault(false)

    /**
     * Gemini reads whichever Google account is signed in, so it keeps its own cookie store. Otherwise a
     * "Continue with Google" for ChatGPT or Claude becomes Gemini's account too. The others stay in the
     * shared store, where their existing sign-ins already live.
     */
    val webProfile: String? = if (provider == AiProvider.GEMINI) "gemini" else null

    fun allows(url: String): Boolean = runCatching {
        val uri = java.net.URI(url)
        val host = uri.host?.lowercase() ?: return@runCatching false
        uri.scheme == "https" && (
            allowedHosts.any { host == it || host.endsWith(".$it") } ||
                GOOGLE_HOST in allowedHosts && GOOGLE_COUNTRY_HOST.matches(host)
            )
    }.getOrDefault(false)

    companion object {
        // Google sign-in ends by setting its cookies on accounts.youtube.com and then on the country's own
        // sign-in address (accounts.google.co.in in India); blocking either leaves sign-in hanging after
        // 2-step verification.
        /** What a reader answers when the page itself says nobody is signed in. */
        const val SIGNED_OUT = "signed-out"

        private const val GOOGLE_HOST = "accounts.google.com"
        private val GOOGLE_SIGN_IN = setOf(GOOGLE_HOST, "accounts.youtube.com")

        // Country forms only: google.<cc>, google.co.<cc>, google.com.<cc>, with a two-letter country code.
        // ponytail: trusts that com.<cc> and co.<cc> are registry-run in every country; list them if one isn't.
        private val GOOGLE_COUNTRY_HOST = Regex("accounts\\.google\\.(?:co\\.|com\\.)?[a-z]{2}")

        fun forProvider(provider: AiProvider): UsagePageSpec = when (provider) {
            AiProvider.CLAUDE -> UsagePageSpec(
                provider,
                "https://claude.ai/settings/usage",
                setOf("claude.ai", "auth.anthropic.com", "appleid.apple.com") + GOOGLE_SIGN_IN,
                // The plan ("Pro") sits under the "Your usage" heading, outside the quota block.
                extractionScript(
                    "section",
                    "current session|weekly|this week",
                    "Pro|Max",
                    headingPlanPattern = "your usage\\s+(pro|max)\\b",
                    accountScript = CLAUDE_ACCOUNT,
                ),
            )
            AiProvider.CODEX -> UsagePageSpec(
                provider,
                // Codex limits moved here in 2026-10 (the old /codex/cloud/settings/usage redirects to it).
                "https://chatgpt.com/settings/usage?tab=overview",
                // All of openai.com: sign-in passes through several of its subdomains, and blocking any of
                // them stalls the flow. ChatGPT's sign-in page also offers Google and Apple.
                setOf("chatgpt.com", "openai.com", "appleid.apple.com") + GOOGLE_SIGN_IN,
                // Each limit is a div block: "5-hour limit / Resets in 5h 0m / 100% left".
                extractionScript("div", "5[ -]hour limit|weekly limit", accountScript = CHATGPT_ACCOUNT),
                // Signed out, the usage page falls back to the ChatGPT home page instead of login,
                // so sign-in starts at login and returns to usage afterwards.
                signInUrl = "https://chatgpt.com/auth/login?next=%2Fsettings%2Fusage%3Ftab%3Doverview",
            )
            AiProvider.GEMINI -> UsagePageSpec(
                provider,
                "https://gemini.google.com/usage",
                setOf("gemini.google.com") + GOOGLE_SIGN_IN,
                // The plan badge ("PRO") sits under the "Usage limits" heading, outside the quota blocks, so it's read
                // from the page text, anchored to that heading so an "Upgrade to Pro" banner can't pass for the plan.
                // Labels moved from <p> to <strong> in 2026-10; both are read.
                extractionScript(
                    "p, strong",
                    "current usage|weekly limit",
                    headingPlanPattern = "usage limits\\s+(pro|ultra|plus)\\b",
                    accountScript = GOOGLE_ACCOUNT,
                ),
                // Gemini's own sign-in returns to the chat page, so sign-in starts at Google and asks to come
                // back to the usage page instead.
                signInUrl = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fgemini.google.com%2Fusage",
            )
            AiProvider.COPILOT -> UsagePageSpec(
                provider,
                // Signed out, this redirects to github.com/login and returns here afterwards.
                "https://github.com/settings/billing/ai_usage",
                // GitHub's sign-in page also offers Google and Apple.
                setOf("github.com", "appleid.apple.com") + GOOGLE_SIGN_IN,
                COPILOT_SCRIPT,
            )
            AiProvider.GROK -> UsagePageSpec(
                provider,
                // Settings → Usage. xAI documents grok.com/?_s=billing for Settings → Billing; this is the same
                // panel's Usage tab (address UNVERIFIED, 2026-11). Signed out, grok.com shows its home page here.
                "https://grok.com/?_s=usage",
                // Sign-in runs on accounts.x.ai and also offers X, Google and Apple.
                setOf("grok.com", "x.ai", "x.com", "twitter.com", "appleid.apple.com") + GOOGLE_SIGN_IN,
                GROK_SCRIPT,
            )
        }

        // Account readers: a JS expression giving the signed-in email the page itself holds, or null.
        // A reader may answer "pending" while it looks the address up; the reading then waits a poll.

        // Claude's usage page doesn't show the address, but the account data its pages load does
        // (/api/account, email_address). That lookup is asynchronous: the first poll starts it, and a
        // later poll picks it up. After a few seconds without an answer the reading goes ahead without it.
        private val CLAUDE_ACCOUNT = """
            (() => {
              const state = window.__tokenwatchAccount;
              if (state === undefined) {
                window.__tokenwatchAccount = { since: Date.now() };
                fetch("/api/account", { credentials: "include" })
                  .then(response => response.json())
                  .then(account => { window.__tokenwatchAccount = { email: account.email_address || null }; })
                  .catch(() => { window.__tokenwatchAccount = { email: null }; });
                return "pending";
              }
              if (!("email" in state)) return Date.now() - state.since < 5000 ? "pending" : null;
              return state.email;
            })()
        """

        // ChatGPT keeps the signed-in user in the page's own bootstrap JSON.
        private val CHATGPT_ACCOUNT = """
            (() => {
              try { return JSON.parse(document.getElementById("client-bootstrap").textContent).session.user.email || null; }
              catch (e) { return null; }
            })()
        """

        // Gemini's header account button is labelled "Google Account: Name (email)".
        private val GOOGLE_ACCOUNT = """
            (() => {
              const label = document.querySelector('a[href*="SignOutOptions"]')?.getAttribute("aria-label") || "";
              const match = label.match(/\(([^()\s]+@[^()\s]+)\)/);
              return match ? match[1] : null;
            })()
        """

        // Copilot counts AI credits, not percentages. Its "Included credits" card reads
        // "Included credits / Copilot Pro / 0 / 1,500 AI credits / Resets in 24 days on Dec 1, 2026" (seen 2026-11-07).
        // shortcut: the page gives only the reset date, so it's read as 00:00 UTC; take the time from the page if it ever shows one.
        // Signed out, GitHub shows a "Need to sign in?" 404 at this same address instead of redirecting to login.
        private val COPILOT_SCRIPT = """
            (() => {
              const login = document.querySelector('meta[name="user-login"]');
              if (login && !login.content) return "$SIGNED_OUT";
              const clean = value => (value || "").replace(/\s+/g, " ").trim();
              const card = [...document.querySelectorAll("div")].map(node => clean(node.innerText))
                .filter(text => /^included credits\b/i.test(text) && /ai credits/i.test(text))
                .sort((a, b) => a.length - b.length)[0];
              const amounts = card?.match(/([\d,.]+)\s*\/\s*([\d,.]+)\s*AI credits/i);
              if (!amounts) return null;
              const used = Number(amounts[1].replace(/,/g, "")), limit = Number(amounts[2].replace(/,/g, ""));
              if (!(limit > 0) || Number.isNaN(used)) return null;
              const resetDate = card.match(/resets\b.*?\bon\s+([A-Z][a-z]+\s+\d{1,2},\s*\d{4})/i)?.[1];
              const reset = resetDate ? Date.parse(resetDate + " 00:00 UTC") : NaN;
              const planName = card.match(/^included credits\s+(.{1,64}?)\s+[\d,.]+\s*\//i)?.[1] || null;
              return JSON.stringify({schemaVersion: 1, planName, accountLabel: null, windows: [{
                windowId: "monthly_credits",
                label: "Monthly credits",
                windowType: "MONTHLY",
                percent: Math.min(100, used / limit * 100),
                percentMeaning: "USED",
                resetsAt: Number.isNaN(reset) ? null : new Date(reset).toISOString()
              }]});
            })()
        """.trimIndent()

        // Turns a page's reset text ("in 4 hr 12 min", "Tue 11:00 PM", "Oct 29 at 10:07 PM") into an ISO
        // instant, or null. A JS function expression, shared by the readers below.
        private val RESET_INSTANT = """
            value => {
                const text = clean(value).replace(/^resets?\s+/i, "");
                const relative = text.match(/^in\s+(?:(\d+)\s*d(?:ays?)?)?\s*(?:(\d+)\s*h(?:r|ours?)?)?\s*(?:(\d+)\s*m(?:in(?:utes?)?)?)?/i);
                if (relative?.[0]?.trim() !== "in") {
                  const minutes = (Number(relative?.[1] || 0) * 24 + Number(relative?.[2] || 0)) * 60 + Number(relative?.[3] || 0);
                  if (minutes) return new Date(Date.now() + minutes * 60000).toISOString();
                }
                const normalized = text.replace(/\bat\b/i, " ").trim();
                let parsed = Date.parse(normalized);
                if (!Number.isNaN(parsed)) {
                  if (!/\d{4}/.test(normalized)) {
                    // Without a year Chrome assumes 2001: use this year, or next year if that date has passed.
                    const date = new Date(parsed);
                    date.setFullYear(new Date().getFullYear());
                    if (date <= Date.now()) date.setFullYear(date.getFullYear() + 1);
                    parsed = date.getTime();
                  }
                  return new Date(parsed).toISOString();
                }
                const time = normalized.match(/^(?:(Sun|Mon|Tue|Wed|Thu|Fri|Sat)[a-z]*\s+)?(\d{1,2}):(\d{2})\s*(AM|PM)$/i);
                if (!time) return null;
                const now = new Date();
                const result = new Date(now);
                let hour = Number(time[2]) % 12 + (/pm/i.test(time[4]) ? 12 : 0);
                result.setHours(hour, Number(time[3]), 0, 0);
                if (time[1]) {
                  const days = ["sun", "mon", "tue", "wed", "thu", "fri", "sat"];
                  let offset = (days.indexOf(time[1].toLowerCase()) - now.getDay() + 7) % 7;
                  if (offset === 0 && result <= now) offset = 7;
                  result.setDate(result.getDate() + offset);
                } else if (result <= now) result.setDate(result.getDate() + 1);
                return result.toISOString();
              }
        """.trim()

        // Grok has one weekly pool shared by Chat, Imagine, Voice and Build (since 2026-06). Settings → Usage shows
        // it as a percentage bar with the reset, then a per-product breakdown (xAI's Grok FAQ). The exact wording
        // is UNVERIFIED, so this reads the smallest block holding "weekly", a percent and "reset", and takes a
        // bare percent as used (it's a usage bar). Free accounts have no weekly pool and get no reading.
        private val GROK_SCRIPT = """
            (() => {
              const clean = value => (value || "").replace(/\s+/g, " ").trim();
              const resetInstant = $RESET_INSTANT;
              const block = [...document.querySelectorAll("div, section")].map(node => clean(node.innerText))
                .filter(text => text.length <= 600 && /\bweekly\b/i.test(text) && /\d+(?:\.\d+)?\s*%/.test(text) && /\bresets?\b/i.test(text))
                .sort((a, b) => a.length - b.length)[0];
              if (!block) {
                // Signed out, the page is grok.com's home with links to xAI's sign-in.
                return document.querySelector('a[href*="accounts.x.ai/sign-in"], a[href*="accounts.x.ai/sign-up"]') ? "$SIGNED_OUT" : null;
              }
              // The pool's own figure is the first percent after "weekly"; the breakdown's figures follow it.
              const percent = block.slice(block.search(/\bweekly\b/i)).match(/(\d+(?:\.\d+)?)\s*%\s*(used|remaining|left)?/i);
              if (!percent) return null;
              // The reset, up to the next figure. Longest reading first, so "Dec 3 at 5:00 PM" isn't cut to "Dec 3".
              const words = (block.match(/\bresets?\s+(?:on\s+)?(.*)/i)?.[1] || "").split(/\s*\d+(?:\.\d+)?\s*%/)[0].split(" ").slice(0, 8);
              let resetsAt = null;
              for (let n = words.length; n > 0 && !resetsAt; n--) resetsAt = resetInstant(words.slice(0, n).join(" "));
              return JSON.stringify({schemaVersion: 1, planName: null, accountLabel: null, windows: [{
                windowId: "weekly",
                label: "Weekly",
                windowType: "WEEKLY",
                percent: Math.min(100, Number(percent[1])),
                percentMeaning: percent[2] && !/used/i.test(percent[2]) ? "REMAINING" : "USED",
                resetsAt
              }]});
            })()
        """.trimIndent()

        private fun extractionScript(
            selector: String,
            labelPattern: String,
            planPattern: String? = null,
            headingPlanPattern: String? = null,
            accountScript: String? = null,
        ) = """
            (() => {
              const clean = value => (value || "").replace(/\s+/g, " ").trim();
              const resetInstant = $RESET_INSTANT;
              const candidates =[...document.querySelectorAll("$selector")]
                .filter(node => /$labelPattern/i.test(clean(node.innerText)))
                .map(node => {
                  let current = node;
                  while (current && current !== document.body) {
                    const text = clean(current.innerText);
                    if (text.length <= 500 && /\d+(?:\.\d+)?\s*%\s*(used|remaining|left)/i.test(text) && /resets?/i.test(text)) {
                      return {node: current, text};
                    }
                    current = current.parentElement;
                  }
                  return null;
                })
                .filter(Boolean);
              const labelPattern = /current session|current usage|5[ -]hour(?: usage limit)?|weekly(?: usage)? limit|weekly|this week/gi;
              // A block can hold several windows, so read each window's values only from the text between
              // its label and the next label. Otherwise one window picks up another's percent or reset.
              // Smallest blocks first, so a window is read from the tightest block that holds it.
              const blocks = [...new Map(candidates.map(item => [item.node, item])).values()]
                .sort((a, b) => a.text.length - b.text.length);
              const windows = blocks.flatMap(block => {
                const labels = [...block.text.matchAll(labelPattern)];
                return labels.map((match, i) => ({label: match[0], text: block.text.slice(match.index + match[0].length, labels[i + 1]?.index ?? block.text.length)}));
              }).map(({label, text}) => {
                const percent = text.match(/(\d+(?:\.\d+)?)\s*%\s*(used|remaining|left)/i);
                const resetText = text.match(/resets?\s+(?:in\s+(?=\d)(?:\d+\s*d(?:ays?)?\s*)?(?:\d+\s*h(?:r|ours?)?\s*)?(?:\d+\s*m(?:in(?:utes?)?)?)?|(?:at\s+)?\d{1,2}:\d{2}\s*(?:AM|PM)|(?:Sun|Mon|Tue|Wed|Thu|Fri|Sat)[a-z]*\s+\d{1,2}:\d{2}\s*(?:AM|PM)|[A-Z][a-z]{2}\s+\d{1,2}(?:,\s*\d{4})?\s+(?:at\s+)?\d{1,2}:\d{2}\s*(?:AM|PM))/i)?.[0] || "";
                return {
                  windowId: label.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_${'$'}/g, ""),
                  label: /week/i.test(label) ? "Weekly" : "Current session",
                  windowType: /week/i.test(label) ? "WEEKLY" : "ROLLING_HOURS",
                  percent: percent ? Number(percent[1]) : null,
                  percentMeaning: percent && !/used/i.test(percent[2]) ? "REMAINING" : "USED",
                  resetsAt: resetInstant(resetText)
                };
              }).filter(window => window.percent !== null);
              const uniqueWindows = windows.filter((window, i) => windows.findIndex(other => other.windowId === window.windowId) === i);
              const rawPlan = ${planPattern?.let { "candidates.map(item => item.text.match(/\\b($it)\\b/i)?.[0]).find(Boolean)" } ?: "null"} ||
                ${headingPlanPattern?.let { "clean(document.body.innerText).match(/$it/i)?.[1]" } ?: "null"};
              // Pages write the plan as "PRO" or "Pro"; show it one way.
              const planName = rawPlan ? rawPlan.charAt(0).toUpperCase() + rawPlan.slice(1).toLowerCase() : null;
              // Parenthesized so a reader starting on a new line isn't cut off by "return" (automatic semicolons).
              const accountLabel = (() => { try { return (${accountScript ?: "null"}); } catch (e) { return null; } })();
              // The account is still being looked up: report nothing this poll, so the next one includes it.
              if (accountLabel === "pending") return null;
              return JSON.stringify({schemaVersion: 1, planName, accountLabel, windows: uniqueWindows});
            })()
        """.trimIndent()
    }
}
