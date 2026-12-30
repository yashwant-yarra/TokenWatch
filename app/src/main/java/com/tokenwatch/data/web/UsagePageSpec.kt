package com.tokenwatch.data.web

import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider

data class UsagePageSpec(
    val provider: AiProvider,
    val url: String,
    val allowedHosts: Set<String>,
    val extractionScript: String,
    /** Where the visible sign-in screen starts. Defaults to the usage page. */
    val signInUrl: String = url,
    val accountNumber: Int = 1,
) {
    /**
     * Cookie domains holding this provider's own sign-in. Shared Google and Apple sign-in is left
     * out so signing out of one provider doesn't sign you out of the others (X too, for Grok); Gemini's and
     * Antigravity's own sign-in is the Google account, so theirs do include google.com.
     */
    val sessionDomains: Set<String> = when (provider) {
        AiProvider.CLAUDE -> setOf("claude.ai", "anthropic.com")
        AiProvider.CODEX -> setOf("chatgpt.com", "openai.com")
        AiProvider.GEMINI -> setOf("gemini.google.com", "google.com")
        AiProvider.COPILOT -> setOf("github.com")
        AiProvider.GROK -> setOf("grok.com", "x.ai")
        AiProvider.ANTIGRAVITY, AiProvider.ANTIGRAVITY_CLAUDE -> setOf("antigravity.google.com", "google.com")
    }

    /**
     * Gemini and Antigravity read whichever Google account is signed in, so each keeps its own cookie store.
     * Otherwise a "Continue with Google" for ChatGPT or Claude becomes their account too, and signing out of
     * one signs out the other. The others' first accounts
     * stay in the shared store, where their existing sign-ins already live; every further account gets its own.
     */
    val webProfile: String? = when {
        accountNumber > 1 -> "${provider.name.lowercase()}-$accountNumber"
        provider == AiProvider.GEMINI || provider == AiProvider.ANTIGRAVITY -> provider.name.lowercase()
        else -> null
    }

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

        fun forAccount(account: AccountKey): UsagePageSpec = forProvider(account.provider).copy(accountNumber = account.number)

        fun forProvider(provider: AiProvider): UsagePageSpec = when (provider) {
            AiProvider.CLAUDE -> UsagePageSpec(
                provider,
                "https://claude.ai/settings/usage",
                setOf("claude.ai", "auth.anthropic.com", "appleid.apple.com") + GOOGLE_SIGN_IN,
                // The plan ("Pro") sits under the "Your usage" heading, outside the quota block.
                // Since 2026-12 each bar shows a bare percent ("Current session / Resets Thu 3:40 AM / 45%"), which is
                // used: the page calls 10% of the week "on track ... with room to spare". Blocks may be divs, not sections.
                extractionScript(
                    "section, div",
                    "current session|weekly|this week",
                    "Pro|Max",
                    headingPlanPattern = "your usage\\s+(pro|max)\\b",
                    accountScript = CLAUDE_ACCOUNT,
                    barePercentIsUsed = true,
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
                // UNVERIFIED: xAI documents grok.com/?_s=billing for this Settings panel; the usage tab's address is inferred
                // from it. The panel opens over the home page, so the reader itself reports signed out (see GROK_SCRIPT).
                "https://grok.com/?_s=usage",
                // Sign-in runs on accounts.x.ai and offers X, Google and Apple.
                setOf("grok.com", "x.ai", "x.com", "appleid.apple.com") + GOOGLE_SIGN_IN,
                GROK_SCRIPT,
            )
            AiProvider.ANTIGRAVITY -> UsagePageSpec(
                provider,
                // Opens the web app's Settings > Usage panel directly (seen 2026-12-30; the limits were under Models before).
                "https://antigravity.google.com/remote?settingsOpen=true&settingsScreen=Usage",
                setOf("antigravity.google.com") + GOOGLE_SIGN_IN,
                ANTIGRAVITY_SCRIPT,
                // Signed out, the page stays put with only a "Sign in" link, so sign-in starts at Google.
                signInUrl = "https://accounts.google.com/ServiceLogin?continue=" +
                    "https%3A%2F%2Fantigravity.google.com%2Fremote%3FsettingsOpen%3Dtrue%26settingsScreen%3DUsage",
            )
            AiProvider.ANTIGRAVITY_CLAUDE -> forProvider(provider.source)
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

        // Google's header account button (Gemini, Antigravity) is labelled "Google Account: Name (email)".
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

        // Shared by the readers: clean(), resetInstant() for one "Resets ..." phrase, and resetFrom() for the first
        // such phrase in a block of text. Declared above GROK_SCRIPT, which uses it: companion vals initialize in order.
        private val RESET_INSTANT = """
              const clean = value => (value || "").replace(/\s+/g, " ").trim();
              const resetInstant = value => {
                const text = clean(value).replace(/^resets?\s+/i, "");
                const relative = text.match(/^in\s+(?:(\d+)\s*d(?:ays?)?)?\s*(?:(\d+)\s*h(?:r|ours?)?)?\s*(?:(\d+)\s*m(?:in(?:utes?)?)?)?/i);
                if (relative?.[0]?.trim() !== "in") {
                  const minutes = (Number(relative?.[1] || 0) * 24 + Number(relative?.[2] || 0)) * 60 + Number(relative?.[3] || 0);
                  if (minutes) return new Date(Date.now() + minutes * 60000).toISOString();
                }
                const normalized = text.replace(/\b(?:on|at)\b/gi, " ").replace(/([ap])\.m\b/i, "$1m").trim();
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
                const time = normalized.match(/^(?:(Sun|Mon|Tue|Wed|Thu|Fri|Sat)[a-z]*,?\s+)?(\d{1,2}):(\d{2})\s*(AM|PM)?$/i);
                if (!time) return null;
                const now = new Date();
                const result = new Date(now);
                // Without AM or PM the page is using a 24-hour clock.
                const hour = time[4] ? Number(time[2]) % 12 + (/pm/i.test(time[4]) ? 12 : 0) : Number(time[2]);
                result.setHours(hour, Number(time[3]), 0, 0);
                if (time[1]) {
                  const days = ["sun", "mon", "tue", "wed", "thu", "fri", "sat"];
                  let offset = (days.indexOf(time[1].toLowerCase()) - now.getDay() + 7) % 7;
                  if (offset === 0 && result <= now) offset = 7;
                  result.setDate(result.getDate() + offset);
                } else if (result <= now) result.setDate(result.getDate() + 1);
                return result.toISOString();
              };
              const resetFrom = text => resetInstant(text.match(/resets?\s+(?:in\s+(?=\d)(?:\d+\s*d(?:ays?)?\s*)?(?:\d+\s*h(?:r|ours?)?\s*)?(?:\d+\s*m(?:in(?:utes?)?)?)?|(?:on\s+)?(?:(?:Sun|Mon|Tue|Wed|Thu|Fri|Sat)[a-z]*,?\s+)?(?:(?:[A-Z][a-z]{2,8}\.?\s+\d{1,2}|\d{1,2}\s+[A-Z][a-z]{2,8}\.?)(?:,?\s*\d{4})?\s+)?(?:at\s+)?\d{1,2}:\d{2}(?:\s*[AP]\.?M\b)?)/i)?.[0] || "");
        """

        // Seen signed in (Dec 2026): "Weekly Plus Limit 1% used Resets December 4, 2026 at 1:13 PM", later
        // "Resets Fri, Dec 18 at 1:13 PM". The smallest block
        // with "weekly", a percent and a reset. A bare percent is read as used; "left" or "remaining" as what's left.
        // The plan is the word(s) the page puts between "Weekly" and "Limit"; without that phrase, no plan name.
        // The usage panel opens over the home page, so signed out is read from the page: accounts.x.ai sign-in links.
        private val GROK_SCRIPT = """
            (() => {
              if (document.querySelector('a[href*="accounts.x.ai/sign-in"], a[href*="accounts.x.ai/sign-up"]')) return "$SIGNED_OUT";
              $RESET_INSTANT
              const block = [...document.querySelectorAll("div, section")].map(node => clean(node.innerText))
                .filter(text => /weekly/i.test(text) && /\d+(?:\.\d+)?\s*%/.test(text) && /resets?/i.test(text))
                .sort((a, b) => a.length - b.length)[0];
              const percent = block?.match(/(\d+(?:\.\d+)?)\s*%\s*(used|left|remaining)?/i);
              if (!percent) return null;
              const plan = block.match(/\bweekly\s+([A-Za-z][\w+ ]{0,24}?)\s+limit\b/i)?.[1] || null;
              return JSON.stringify({schemaVersion: 1, planName: plan, accountLabel: null, windows: [{
                windowId: "weekly",
                label: "Weekly",
                windowType: "WEEKLY",
                percent: Math.min(100, Number(percent[1])),
                percentMeaning: /left|remaining/i.test(percent[2] || "") ? "REMAINING" : "USED",
                resetsAt: resetFrom(block)
              }]});
            })()
        """.trimIndent()

        // Seen signed in (2026-12-12): a "Your plan: Google AI Pro" line, then for each model group a heading
        // ("Gemini Models", "Claude and GPT models") over its own limits: "Weekly Limit Remaining / You have used some of
        // your weekly limit, it will fully refresh in 6 days, 20 hours. / 91%". An unused limit shows no refresh time.
        // Read line by line, so each limit belongs to the heading above it. Group names come from the page. Without
        // headings the two groups' windows share an id, which the payload parser refuses rather than mixing them up.
        // shortcut: over a day out the page gives whole hours, so that reset time can be up to an hour early; later reads
        // correct it. Take minutes if the page ever shows them.
        private val ANTIGRAVITY_SCRIPT = """
            (() => {
              if (!document.querySelector('a[href*="SignOutOptions"]') && document.querySelector('a[href*="accounts.google.com/ServiceLogin"]')) return "$SIGNED_OUT";
              $RESET_INSTANT
              const windows = [];
              let group = "", planName = null, current = null;
              for (const line of document.body.innerText.split("\n").map(clean)) {
                const heading = line.match(/^(.{1,40}) models$/i);
                const limit = line.match(/^(weekly|five[ -]hour|5[ -]hour) limit remaining$/i);
                if (heading) {
                  group = heading[1];
                  current = null;
                } else if (limit) {
                  const weekly = /weekly/i.test(limit[1]);
                  const label = clean(group + (weekly ? " weekly" : " session"));
                  current = {
                    windowId: label.toLowerCase().replace(/[^a-z0-9]+/g, "_"),
                    label: label.charAt(0).toUpperCase() + label.slice(1),
                    windowType: weekly ? "WEEKLY" : "ROLLING_HOURS",
                    percent: null,
                    percentMeaning: "REMAINING",
                    resetsAt: null
                  };
                  windows.push(current);
                } else if (current) {
                  const percent = line.match(/^(\d+(?:\.\d+)?)\s*%$/);
                  // Once the 5-hour limit is hit, the weekly text gives the 5-hour reset instead, so check whose it is.
                  const refresh = line.match(/(?:\bit|\b(weekly|5-hour|five-hour) limit) will (?:fully )?refresh (in [^.]+)/i);
                  const other = refresh?.[1] && /weekly/i.test(refresh[1]) !== (current.windowType === "WEEKLY");
                  if (percent) current.percent = Number(percent[1]);
                  if (refresh && !other) current.resetsAt = resetInstant(refresh[2].replace(/,/g, ""));
                } else planName = planName || line.match(/^your plan:\s*(.{1,64})$/i)?.[1] || null;
              }
              const read = windows.filter(window => window.percent !== null);
              if (!read.length) {
                // At phone width the address only opens the Settings menu, so choose Usage; a later poll reads it.
                [...document.querySelectorAll('[role="dialog"] button')].find(button => clean(button.innerText) === "Usage")?.click();
                return null;
              }
              return JSON.stringify({schemaVersion: 1, planName, accountLabel: $GOOGLE_ACCOUNT, windows: read});
            })()
        """.trimIndent()

        private fun extractionScript(
            selector: String,
            labelPattern: String,
            planPattern: String? = null,
            headingPlanPattern: String? = null,
            accountScript: String? = null,
            /** Read "45%" with no "used" or "left" after it as used. Only for a page known to mean that. */
            barePercentIsUsed: Boolean = false,
        ) = """
            (() => {
              $RESET_INSTANT
              const candidates = [...document.querySelectorAll("$selector")]
                .filter(node => /$labelPattern/i.test(clean(node.innerText)))
                .map(node => {
                  let current = node;
                  while (current && current !== document.body) {
                    const text = clean(current.innerText);
                    if (text.length <= 500 && /\d+(?:\.\d+)?\s*%\s*(used|remaining|left)${if (barePercentIsUsed) "?" else ""}/i.test(text) && /resets?/i.test(text)) {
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
                const percent = text.match(/(\d+(?:\.\d+)?)\s*%\s*(used|remaining|left)${if (barePercentIsUsed) "?" else ""}/i);
                return {
                  windowId: label.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_${'$'}/g, ""),
                  label: /week/i.test(label) ? "Weekly" : "Current session",
                  windowType: /week/i.test(label) ? "WEEKLY" : "ROLLING_HOURS",
                  percent: percent ? Number(percent[1]) : null,
                  percentMeaning: percent && percent[2] && !/used/i.test(percent[2]) ? "REMAINING" : "USED",
                  resetsAt: resetFrom(text)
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
