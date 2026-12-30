// Runs the extraction script in UsagePageSpec.kt against fake provider pages.
// Usage: node app/src/test/js/extractionScript.test.js app/src/main/java/com/tokenwatch/data/web/UsagePageSpec.kt
const fs = require("fs");
const kt = fs.readFileSync(process.argv[2], "utf8");
const tpl = kt.split("private fun extractionScript(")[1].split(') = """')[1].split('""".trimIndent()')[0];
// The shared reset parsing (clean, resetInstant, resetFrom) that the readers include as $RESET_INSTANT.
const resetJs = kt.match(/val RESET_INSTANT = """([\s\S]*?)"""/)[1];
// Fills the Kotlin string templates the way Kotlin would: "\\b" in Kotlin source is \b in JS.
const fill = (e, value) => value ? e.replace(/\\\\/g, "\\").replace(/\$it/g, value) : "null";
const script = (sel, pat, plan, headingPlan, account, bare) => tpl
  .replace(/\$\{if \(barePercentIsUsed\) "\?" else ""\}/g, bare ? "?" : "")
  .replace(/\$RESET_INSTANT/, () => resetJs)
  .replace(/\$\{accountScript \?: "null"\}/, () => account || "null")
  .replace(/\$\{planPattern\?\.let \{ "(.*)" \} \?: "null"\}/, (_, e) => fill(e, plan))
  .replace(/\$\{headingPlanPattern\?\.let \{ "(.*)" \} \?: "null"\}/, (_, e) => fill(e, headingPlan))
  .replace(/\$\{'\$'\}/g, "$").replace(/\$selector/g, sel).replace(/\$labelPattern/g, pat);

let body;
const el = (tag, ...kids) => {
  const n = { tag, kids, parentElement: null };
  kids.forEach(k => typeof k === "object" && (k.parentElement = n));
  Object.defineProperty(n, "innerText", { get: () => kids.map(k => typeof k === "string" ? k : k.innerText).join("\n") });
  return n;
};
// `tags` is a selector list of tag names, like "p, strong".
const all = (n, tags, out = []) => { if (tags.split(/\s*,\s*/).includes(n.tag)) out.push(n); n.kids.forEach(k => typeof k === "object" && all(k, tags, out)); return out; };
// `extras` adds the document lookups an account reader uses (getElementById, querySelector).
const run = (root, sel, pat, plan, headingPlan, account, extras = {}, bare = false) => {
  body = root;
  global.document = { body, querySelectorAll: s => all(body, s), getElementById: () => null, querySelector: () => null, ...extras };
  return JSON.parse(eval(script(sel, pat, plan, headingPlan, account, bare)));
};
// The account readers exactly as UsagePageSpec.kt writes them.
const accountReader = name => {
  const m = kt.match(new RegExp("val " + name + " = \"\"\"([\\s\\S]*?)\"\"\""));
  if (!m) throw new Error("account reader " + name + " not found");
  return m[1];
};
module.exports = { el, run };
if (require.main === module) {
  const assert = require("assert");
  const now = Date.now();
  // Claude: session not started yet (no reset line), weekly with a reset.
  const claude = el("body", el("main",
    el("section", el("div", "Plan usage limits", "Pro"), el("div", "Current session", "Starts when a message is sent", "0% used")),
    el("section", el("div", "Weekly limits", "Learn more about usage limits"), el("div", "All models", "Resets Tue 11:00 PM", "20% used")),
  ));
  const c = run(claude, "section", "current session|weekly", "Pro|Max");
  console.log(JSON.stringify(c));
  const session = c.windows.find(w => w.label === "Current session");
  const weekly = c.windows.find(w => w.label === "Weekly");
  assert.equal(session.percent, 0); assert.equal(session.resetsAt, null, "session must not borrow the weekly reset");
  assert.equal(weekly.percent, 20); assert.ok(weekly.resetsAt);
  // Claude: session in progress.
  const c2 = run(el("body", el("main",
    el("section", el("div", "Current session", "Resets in 4 hr 12 min", "12% used")),
    el("section", el("div", "Weekly limits"), el("div", "All models", "Resets Tue 11:00 PM", "20% used")),
  )), "section", "current session|weekly", "Pro|Max");
  const s2 = c2.windows.find(w => w.label === "Current session");
  assert.equal(s2.percent, 12);
  assert.ok(Math.abs(Date.parse(s2.resetsAt) - (now + (4 * 60 + 12) * 60000)) < 5000);
  // Claude (settings dialog, 2026-09): both windows in one block after a summary line, weekly labeled
  // "This week" with a full weekday, plan under the "Your usage" heading.
  const c3 = run(el("body", el("div", el("h2", "Your usage"), el("span", "Pro"),
    el("section", "Fresh week. 1% of your weekly limit used.", el("div", "Current session", "Resets at 3:00 PM", "4% used"),
      el("div", "This week", "Resets Wednesday 4:30 AM", "1% used")))),
    "section", "current session|weekly|this week", "Pro|Max", "your usage\\s+(pro|max)\\b");
  console.log(JSON.stringify(c3));
  assert.equal(c3.planName, "Pro");
  assert.equal(c3.windows.length, 2);
  const s3 = c3.windows.find(w => w.label === "Current session");
  assert.equal(s3.percent, 4);
  assert.equal(new Date(s3.resetsAt).getMinutes(), 0, "\"Resets at 3:00 PM\" is read");
  const w3 = c3.windows.find(w => w.label === "Weekly");
  assert.equal(w3.percent, 1);
  assert.equal(new Date(w3.resetsAt).getDay(), 3, "resets on a Wednesday");
  // Claude (2026-12): bare percents, div blocks, and new "Limit resets" and "Usage credits" blocks beside the bars.
  const c4 = run(el("body", el("div", el("h2", "Your usage"), el("span", "Pro"),
    el("div", "On track. You should reach the Dec 16 reset with room to spare.",
      el("div", "Current session", "Resets Thu 3:40 AM", "45%"),
      el("div", "This week", "Resets Wednesday 4:30 AM", "10%")),
    el("div", "Limit resets", "2 available", "Full reset · 2", "All expire Dec 16, 10:29 AM GMT+5:30", "Reset for free"),
    el("div", "Usage credits", "Available for any task.", "$0"))),
    "section, div", "current session|weekly|this week", "Pro|Max", "your usage\\s+(pro|max)\\b", null, {}, true);
  console.log(JSON.stringify(c4));
  assert.equal(c4.planName, "Pro");
  assert.equal(c4.windows.length, 2);
  const s4 = c4.windows.find(w => w.label === "Current session");
  assert.equal(s4.percent, 45); assert.equal(s4.percentMeaning, "USED");
  assert.equal(new Date(s4.resetsAt).getDay(), 4, "resets on a Thursday");
  const w4 = c4.windows.find(w => w.label === "Weekly");
  assert.equal(w4.windowId, "this_week", "same id as before, so history continues");
  assert.equal(w4.percent, 10); assert.equal(w4.percentMeaning, "USED");
  assert.equal(new Date(w4.resetsAt).getDay(), 3, "the week's reset, not the limit-reset expiry");
  // Readers without the switch still ignore a bare percent.
  assert.equal(run(el("body", el("div", el("div", "Current session", "Resets Thu 3:40 AM", "45%"))), "div", "current session").windows.length, 0);
  // Gemini: month-day reset without a year lands within the next year, not a year late.
  // Six days from today, written the way Gemini does ("Sep 24 4:37 PM"), so the test holds on any date.
  const soon = new Date(now + 6 * 864e5);
  const soonText = soon.toLocaleDateString("en-US", {month: "short", day: "numeric"}) + " 4:37 PM";
  const g = run(el("body", el("div", el("p", "Weekly limit"), el("p", "0% used"), el("p", "Resets " + soonText))), "p", "current usage|weekly limit");
  const gw = g.windows[0];
  console.log(JSON.stringify(g));
  const days = (Date.parse(gw.resetsAt) - now) / 864e5;
  assert.ok(days > 0 && days < 366, "reset " + gw.resetsAt + " should be within a year");
  assert.ok(days < 30, soonText + " is days away, got " + gw.resetsAt);
  // Gemini: the plan badge under "Usage limits" is read and shown as "Pro"; an upsell banner is not a plan.
  const geminiPlan = "usage limits\\s+(pro|ultra|plus)\\b"; // Same pattern as UsagePageSpec's Gemini entry.
  const gp = run(el("body", el("div", el("h1", "Usage limits"), el("span", "PRO")),
    el("div", el("p", "Current usage"), el("p", "0% used"), el("p", "Resets at 3:07 AM"))), "p", "current usage|weekly limit", null, geminiPlan);
  assert.equal(gp.planName, "Pro");
  const free = run(el("body", el("div", el("h1", "Usage limits"), el("span", "Upgrade to Pro")),
    el("div", el("p", "Current usage"), el("p", "0% used"), el("p", "Resets at 3:07 AM"))), "p", "current usage|weekly limit", null, geminiPlan);
  assert.equal(free.planName, null);
  // Codex (chatgpt.com/settings/usage, 2026-10): div blocks, "% left", resets in days and hours.
  const codexPage = el("body", el("main", el("section", el("div", "Plan limits", "Shared across Codex, Work, Workspace Agents, and ChatGPT for Excel."),
    el("div", el("div", el("div", "5-hour limit"), "Resets in 5h 0m", "100% left"), el("div", el("div", "Weekly limit"), "Resets in 5d 18h", "93% left"))),
    el("section", el("div", "Recent plan usage"), el("div", "5-hour", "Weekly", "100%"))));
  const x = run(codexPage, "div", "5-hour limit|weekly limit");
  console.log(JSON.stringify(x));
  assert.equal(x.windows.length, 2);
  const xs = x.windows.find(w => w.label === "Current session");
  const xw = x.windows.find(w => w.label === "Weekly");
  assert.equal(xs.percent, 100); assert.equal(xs.percentMeaning, "REMAINING");
  assert.ok(Math.abs(Date.parse(xs.resetsAt) - (now + 5 * 3600000)) < 5000);
  assert.equal(xw.percent, 93); assert.equal(xw.percentMeaning, "REMAINING");
  assert.ok(Math.abs(Date.parse(xw.resetsAt) - (now + (5 * 24 + 18) * 3600000)) < 5000, "\"in 5d 18h\" is read: " + xw.resetsAt);
  // Under an hour left, the reset has no hours part ("Resets in 31m", "Resets in 45 min").
  const xm = run(el("body", el("div", el("div", "5-hour limit"), "Resets in 31m", "56% left")), "div", "5-hour limit|weekly limit");
  assert.ok(Math.abs(Date.parse(xm.windows[0].resetsAt) - (now + 31 * 60000)) < 5000, "\"in 31m\" is read: " + xm.windows[0].resetsAt);
  const cm = run(el("body", el("section", el("div", "Current session", "Resets in 45 min", "80% used"))), "section", "current session|weekly", "Pro|Max");
  assert.ok(Math.abs(Date.parse(cm.windows[0].resetsAt) - (now + 45 * 60000)) < 5000, "\"in 45 min\" is read");
  // Gemini (2026-10): labels and values are <strong>, resets are <span>, grouped in sections.
  const gs = run(el("body", el("section", el("div", el("strong", "Usage limits"), el("span", "PRO")),
    el("section", el("div", el("div", el("strong", "Current usage"), "info"), el("strong", "11% used")), el("span", "Resets at 4:07 PM")),
    el("section", el("div", el("span", el("strong", "Weekly limit"), el("span", "Resets Oct 29 at 10:07 PM")), el("strong", "7% used"))))),
    "p, strong", "current usage|weekly limit", null, geminiPlan);
  console.log(JSON.stringify(gs));
  assert.equal(gs.windows.length, 2);
  assert.equal(gs.windows.find(w => w.label === "Current session").percent, 11);
  assert.ok(gs.windows.find(w => w.label === "Current session").resetsAt);
  assert.equal(gs.windows.find(w => w.label === "Weekly").percent, 7);
  assert.ok(gs.windows.find(w => w.label === "Weekly").resetsAt);
  assert.equal(gs.planName, "Pro");
  // Gemini in British English: 24-hour times, and the day before the month ("Resets on 17 Dec at 8:44").
  const soonDay = soon.getDate() + " " + soon.toLocaleDateString("en-US", {month: "short"});
  const gb = run(el("body", el("section",
    el("section", el("div", el("div", el("strong", "Current usage"), "info"), el("strong", "0% used")), el("span", "Resets at 20:44")),
    el("section", el("div", el("span", el("strong", "Weekly limit"), el("span", "Resets on " + soonDay + " at 8:44")), el("strong", "0% used"))))),
    "p, strong", "current usage|weekly limit");
  console.log(JSON.stringify(gb));
  const at = value => { const d = new Date(value); return [d.getDate(), d.getHours(), d.getMinutes()]; };
  const gbSession = gb.windows.find(w => w.label === "Current session").resetsAt;
  assert.deepEqual(at(gbSession).slice(1), [20, 44]);
  assert.ok(Date.parse(gbSession) > now && Date.parse(gbSession) - now <= 864e5 + 5000, "the next 20:44");
  assert.deepEqual(at(gb.windows.find(w => w.label === "Weekly").resetsAt), [soon.getDate(), 8, 44]);
  // One phrase at a time: how each time of day reads, whatever the date's style around it.
  const resetOf = phrase => run(el("body", el("div", el("p", "Weekly limit"), el("p", "0% used"), el("p", phrase))), "p", "weekly limit").windows[0].resetsAt;
  [["Resets at 8:44 p.m.", 20], ["Resets at 8:44 pm", 20], ["Resets at 12:44 AM", 0], ["Resets at 0:44", 0], ["Resets Thu 13:44", 13],
    ["Resets Fri, 18 Dec at 13:44", 13], ["Resets 18 December 2030 at 8:44 PM", 20]]
    .forEach(([phrase, hour]) => assert.deepEqual(at(resetOf(phrase)).slice(1), [hour, 44], phrase));
  assert.equal(resetOf("Resets tomorrow at 8:44"), null, "an unknown phrase gives no time, not a guess");
  // Claude: plan read from its quota block.
  assert.equal(run(el("body", el("section", el("div", "Plan usage limits", "Max"), el("div", "Current session", "Resets in 1 hr", "5% used"))),
    "section", "current session|weekly", "Pro|Max").planName, "Max");
  // Account email: ChatGPT keeps it in the page's bootstrap JSON; Gemini in the account button's label.
  const codexBlock = el("body", el("main", el("section", el("div", el("div", el("div", "5-hour limit"), "Resets in 5h 0m", "100% left")))));
  const bootstrap = email => ({ getElementById: id => id === "client-bootstrap" ? { textContent: JSON.stringify({ session: { user: { email } } }) } : null });
  const codexAccount = accountReader("CHATGPT_ACCOUNT");
  assert.equal(run(codexBlock, "div", "5-hour limit|weekly limit", null, null, codexAccount, bootstrap("dev@example.com")).accountLabel, "dev@example.com");
  assert.equal(run(codexBlock, "div", "5-hour limit|weekly limit", null, null, codexAccount, { getElementById: () => ({ textContent: "not json" }) }).accountLabel, null, "unreadable bootstrap gives no account");
  const geminiBlock = el("body", el("div", el("p", "Weekly limit"), el("p", "0% used"), el("p", "Resets in 3 hr")));
  const geminiAccount = accountReader("GOOGLE_ACCOUNT");
  const label = text => ({ querySelector: q => q.includes("SignOutOptions") ? { getAttribute: () => text } : null });
  assert.equal(run(geminiBlock, "p", "current usage|weekly limit", null, null, geminiAccount, label("Google Account: Dev Person\n(dev.person@gmail.com)")).accountLabel, "dev.person@gmail.com");
  assert.equal(run(geminiBlock, "p", "current usage|weekly limit", null, null, geminiAccount, label("Google Account: Dev Person")).accountLabel, null, "a label without an address gives no account");
  // Providers without an account reader report none.
  assert.equal(run(geminiBlock, "p", "current usage|weekly limit").accountLabel, null);
  // Copilot (github.com/settings/billing/ai_usage, 2026-11): an "Included credits" card with used / limit and a reset date.
  const signedOut = kt.match(/const val SIGNED_OUT = "(.*)"/)[1];
  const copilotScript = kt.match(/val COPILOT_SCRIPT = """([\s\S]*?)"""/)[1].replace(/\$SIGNED_OUT/g, signedOut);
  const login = name => ({ querySelector: q => q.includes("user-login") ? { content: name } : null });
  const copilot = card => { global.document = { querySelectorAll: s => all(card, s), ...login("dev") }; return JSON.parse(eval(copilotScript)); };
  const cp = copilot(el("body", el("div", el("div", el("p", "Included credits", "Copilot Pro"), "375", "/ 1,500 AI credits", "Resets in 24 days on Dec 1, 2026"),
    el("div", el("p", "Additional usage"), "$0", "/ $0 budget"))));
  console.log(JSON.stringify(cp));
  assert.equal(cp.planName, "Copilot Pro");
  assert.equal(cp.windows.length, 1);
  assert.equal(cp.windows[0].percent, 25);
  assert.equal(cp.windows[0].windowType, "MONTHLY");
  assert.equal(cp.windows[0].resetsAt, "2026-12-01T00:00:00.000Z");
  global.document = { querySelectorAll: s => all(el("body", el("div", "Loading")), s), querySelector: () => null };
  assert.equal(eval(copilotScript), null, "no card yet gives no reading");
  // Signed out, GitHub serves a 404 at the usage address with an empty user-login.
  global.document = { querySelectorAll: s => all(el("body", el("div", "Didn't find anything here! Need to sign in?")), s), ...login("") };
  assert.equal(eval(copilotScript), signedOut, "an empty user-login reads as signed out");
  // Grok (grok.com Settings > Usage): UNVERIFIED wording, an invented page with a weekly pool and a reset.
  const grokScript = kt.match(/val GROK_SCRIPT = """([\s\S]*?)"""/)[1].replace(/\$SIGNED_OUT/g, signedOut).replace(/\$RESET_INSTANT/, () => resetJs);
  const grok = (page, signInLink = false) => {
    global.document = { querySelectorAll: s => all(page, s), querySelector: q => (signInLink && q.includes("accounts.x.ai") ? {} : null) };
    return eval(grokScript);
  };
  const gk = JSON.parse(grok(el("body", el("div", el("section", el("div", "Usage"), el("div", "Weekly usage", "35% used", "Resets in 2 days 3 hours")), el("div", "Upgrade")))));
  console.log(JSON.stringify(gk));
  assert.equal(gk.planName, null);
  assert.equal(gk.windows.length, 1);
  assert.equal(gk.windows[0].percent, 35);
  assert.equal(gk.windows[0].percentMeaning, "USED");
  assert.equal(gk.windows[0].windowType, "WEEKLY");
  assert.ok(Math.abs(Date.parse(gk.windows[0].resetsAt) - (now + (2 * 24 + 3) * 3600000)) < 5000);
  assert.equal(JSON.parse(grok(el("body", el("div", "Weekly limit", "80% remaining", "Resets Mon 9:00 AM")))).windows[0].percentMeaning, "REMAINING");
  // The real signed-in panel's wording (seen Dec 2026): plan in "Weekly <plan> Limit", a full-month reset date.
  const real = JSON.parse(grok(el("body", el("div", "Weekly Plus Limit", "1% used", "Resets December 4, 2026 at 1:13 PM", "Chat 1%", "Extra Usage Credits"))));
  assert.equal(real.planName, "Plus");
  assert.equal(real.windows[0].percent, 1);
  assert.equal(new Date(real.windows[0].resetsAt).getTime(), new Date(2026, 11, 4, 13, 13).getTime());
  // Since then the date has a weekday and no year.
  const weekday = JSON.parse(grok(el("body", el("div", "Weekly Plus Limit", "0% used", "Resets Fri, Dec 18 at 1:13 PM", "Extra Usage Credits")))).windows[0].resetsAt;
  assert.ok(weekday, "a weekday before the date is read");
  const reset = new Date(weekday);
  assert.deepEqual([reset.getMonth(), reset.getDate(), reset.getHours(), reset.getMinutes()], [11, 18, 13, 13]);
  assert.ok(reset > new Date(), "a date without a year is the next one to come");
  assert.equal(grok(el("body", el("div", "Ask Grok anything"))), null, "no usage block gives no reading");
  assert.equal(grok(el("body", el("div", "Ask Grok anything")), true), signedOut, "an accounts.x.ai sign-in link reads as signed out");
  // Antigravity (Settings > Usage, seen 2026-12-30): two model groups, each with a weekly and a five-hour limit.
  const antigravityScript = kt.match(/val ANTIGRAVITY_SCRIPT = """([\s\S]*?)"""/)[1].replace(/\$SIGNED_OUT/g, signedOut)
    .replace(/\$RESET_INSTANT/, () => resetJs).replace(/\$GOOGLE_ACCOUNT/, () => accountReader("GOOGLE_ACCOUNT"));
  const antigravity = (page, account = "Google Account: Dev Person  \n(dev.person@gmail.com)", menu = []) => {
    global.document = { body: page, querySelector: q => (q.includes("SignOutOptions") ? account && { getAttribute: () => account } : account ? null : {}),
      querySelectorAll: () => menu };
    return eval(antigravityScript);
  };
  const limit = (name, percent, text) => el("div", el("div", name), ...(text ? [el("div", text)] : []), el("div", percent));
  const ag = JSON.parse(antigravity(el("body", el("div", "Settings", "Models", "Usage", "Manage your plan, model quota, and credits."),
    el("div", "Plan", "Your plan: Google AI Pro", "You can upgrade to a Google AI Ultra plan to receive higher rate limits."),
    el("div", el("h3", "Gemini Models"),
      limit("Weekly Limit Remaining", "91%", "You have used some of your weekly limit, it will fully refresh in 6 days, 20 hours."),
      limit("Five Hour Limit Remaining", "63%", "You have used some of your 5-hour limit, it will fully refresh in 1 hour, 40 minutes.")),
    el("div", el("h3", "Claude and GPT models"), limit("Weekly Limit Remaining", "100%"), limit("Five Hour Limit Remaining", "100%")))));
  console.log(JSON.stringify(ag));
  assert.equal(ag.planName, "Google AI Pro", "the plan, not the Ultra upsell");
  assert.equal(ag.accountLabel, "dev.person@gmail.com");
  assert.deepEqual(ag.windows.map(w => [w.windowId, w.label, w.windowType, w.percent, w.percentMeaning]), [
    ["gemini_weekly", "Gemini weekly", "WEEKLY", 91, "REMAINING"],
    ["gemini_session", "Gemini session", "ROLLING_HOURS", 63, "REMAINING"],
    ["claude_and_gpt_weekly", "Claude and GPT weekly", "WEEKLY", 100, "REMAINING"],
    ["claude_and_gpt_session", "Claude and GPT session", "ROLLING_HOURS", 100, "REMAINING"],
  ]);
  assert.ok(Math.abs(Date.parse(ag.windows[0].resetsAt) - (now + (6 * 24 + 20) * 3600000)) < 5000);
  assert.ok(Math.abs(Date.parse(ag.windows[1].resetsAt) - (now + 100 * 60000)) < 5000);
  assert.deepEqual(ag.windows.slice(2).map(w => w.resetsAt), [null, null], "an unused limit must not borrow a reset");
  assert.equal(antigravity(el("body", el("div", "Get Anything Done with Antigravity", "Next"))), null, "the introduction gives no reading");
  // A used-up 5-hour limit: the weekly text then gives the 5-hour reset, which isn't the weekly one.
  const spent = JSON.parse(antigravity(el("body", el("h3", "Gemini Models"),
    limit("Weekly Limit Remaining", "74%", "You have hit your 5-hour limit, so the weekly limit does not currently apply. Your 5-hour limit will refresh in 17 minutes."),
    limit("Five Hour Limit Remaining", "0%", "You have hit your 5-hour limit, it will refresh in 17 minutes. If on a supported paid plan, you can use AI credits in the interim."))));
  assert.deepEqual(spent.windows.map(w => [w.percent, !!w.resetsAt]), [[74, false], [0, true]]);
  assert.ok(Math.abs(Date.parse(spent.windows[1].resetsAt) - (now + 17 * 60000)) < 5000);
  // A phone stops at the Settings menu: only "Usage" is chosen, and that poll gives no reading.
  const clicked = [];
  const menu = ["General", "Models", "Usage", "Environments"].map(name => ({ innerText: name, click: () => clicked.push(name) }));
  assert.equal(antigravity(el("body", el("div", "Settings", "General", "Models", "Usage", "Environments")), undefined, menu), null);
  assert.deepEqual(clicked, ["Usage"]);
  assert.equal(antigravity(el("body", el("div", "Sign in")), null), signedOut);
  // Claude: the address comes from the page's own account data, which loads asynchronously. The first
  // poll starts the lookup and holds the reading back; the next poll reports it with the address.
  (async () => {
    const claudeBlock = el("body", el("section", el("div", "Current session", "Resets in 1 hr", "5% used")));
    const claudeAccount = accountReader("CLAUDE_ACCOUNT");
    global.window = {};
    global.fetch = async url => ({ json: async () => (url === "/api/account" ? { email_address: "dev@example.com" } : {}) });
    const first = run(claudeBlock, "section", "current session|weekly", "Pro|Max", null, claudeAccount);
    assert.equal(first, null, "first poll waits for the account lookup");
    await new Promise(r => setTimeout(r, 0));
    assert.equal(run(claudeBlock, "section", "current session|weekly", "Pro|Max", null, claudeAccount).accountLabel, "dev@example.com");
    // A failed lookup doesn't block the reading.
    global.window = {};
    global.fetch = async () => { throw new Error("offline"); };
    run(claudeBlock, "section", "current session|weekly", "Pro|Max", null, claudeAccount);
    await new Promise(r => setTimeout(r, 0));
    const after = run(claudeBlock, "section", "current session|weekly", "Pro|Max", null, claudeAccount);
    assert.equal(after.accountLabel, null);
    assert.equal(after.windows.length, 1);
    console.log("OK");
  })().catch(e => { console.error(e); process.exit(1); });
}
