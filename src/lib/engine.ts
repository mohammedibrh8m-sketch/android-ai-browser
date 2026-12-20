// TypeScript twin of the Android engines (EngagementPolicy, TaskUnderstandingEngine, VerificationEngine).
// It has no imports on purpose so it can be executed directly by Node's test runner (scripts/engine.test.mjs)
// and reused by the web playground and /api/analyze. Keep behaviour in sync with the Kotlin sources.

export type RequirementKind = "OPEN_URL" | "TAP_LABEL" | "ENTER_TEXT" | "WAIT_SECONDS" | "EXPECT_TEXT";

export type Requirement = { kind: RequirementKind; description: string; value: string; target: string };

export type PolicyDecision = { allowed: boolean; matched: string[]; explanation: string | null };

export type TaskAnalysis = {
  originalText: string;
  category: string;
  summary: string;
  keywords: string[];
  requirements: Requirement[];
  ambiguities: string[];
  successSignals: string[];
  explicitSuccess: boolean;
  policy: PolicyDecision;
  confidence: number;
};

const DIACRITICS = /[\u064B-\u065F\u0670\u0640]/g;
const PUNCT = /[!-/:-@[-`{-~\u060C\u061B\u061F«»“”‘’]/g;

export function normalize(s: string): string {
  return s
    .toLowerCase()
    .replace(DIACRITICS, "")
    .replace(/[أإآ]/g, "ا")
    .replace(/ى/g, "ي")
    .replace(/ة/g, "ه")
    .replace(/\s+/g, " ")
    .trim();
}

function squash(s: string): string {
  return normalize(s).replace(PUNCT, " ").replace(/\s+/g, " ").trim();
}

/** Whole-word / phrase containment (punctuation-insensitive). */
export function containsPhrase(text: string, phrase: string): boolean {
  const p = squash(phrase);
  return p.length > 0 && ` ${squash(text)} `.includes(` ${p} `);
}

/* ------------------------------------------------------------------ policy */

const RULES: [string, RegExp][] = [
  ["artificial likes", /\b(like|likes|upvote)\b\s+(the |this |our |my |a |an )?(post|video|page|photo|picture|comment|reel|tweet|status|article|link|facebook|instagram|youtube|tiktok)|\b(click|press|hit|tap) (the )?like\b|\blike button\b|thumbs? up|اعجاب|لايك/],
  ["artificial follows", /\bfollow\b\s+(the |this |our |my |us |him |her |them )?(account|page|channel|profile|user|instagram|facebook|twitter|tiktok|youtube)|\b(click|press|hit|tap) (the )?follow\b|تابع\s+(ال)?(حساب|قناه|صفحه|مستخدم)|متابعه\s+(ال)?(حساب|قناه|صفحه)|فولو/],
  ["artificial subscriptions", /\b(subscribe|subscription|join (the )?channel)\b|اشترك|اشتراك|سبسكرايب/],
  ["artificial views / watch-time", /\b(watch|views?|viewing)\b.{0,30}\b(video|stream|reel|short|ad|ads|clip)\b|\bwatch\b|شاهد|مشاهده الفيديو|مشاهدات/],
  ["fake comments / reviews / ratings", /\b(comment|review|rate (us|the|this)|rating|5 stars?|five stars?)\b|تعليق|(^|\s)علق(\s|$)|(^|\s)قيم(\s|$)|تقييم|مراجعه/],
  ["ad clicks", /\bclick (on )?(the |an? )?(ads?|advert\w*|banner)\b|اضغط على الاعلان|انقر على الاعلان/],
  ["timed visit traffic", /\b(visit|surf|browse|stay|remain)\b.{0,60}\b(for|during)?\s*\d+\s*(s|sec|secs|seconds?|min|mins|minutes?)\b|(زياره|تصفح|ابق).{0,60}\d+\s*(ثانيه|ثواني|دقيقه|دقائق)/],
  ["captcha / protection bypass", /\b(bypass|solve|crack)\b.{0,20}\b(captcha|recaptcha|protection)\b|تجاوز.{0,15}(كابتشا|الحمايه)/],
];

const FORBIDDEN_LABELS = [
  /^(like|unlike|follow|subscribe|subscribed|upvote|comment|post comment|rate|review)$/,
  /^(اعجاب|لايك|تابع|متابعه|اشترك|اشتراك|تعليق|قيم|تقييم)$/,
];

export function evaluatePolicy(taskText: string): PolicyDecision {
  const t = normalize(taskText);
  const matched = RULES.filter(([, re]) => re.test(t)).map(([name]) => name);
  if (matched.length === 0) return { allowed: true, matched: [], explanation: null };
  return {
    allowed: false,
    matched,
    explanation:
      `Refused: this task asks for ${matched.join(", ")}. The agent never automates engagement or traffic ` +
      `intended to manipulate platform metrics. You can still do it manually.`,
  };
}

export function isForbiddenControl(label: string): boolean {
  const t = normalize(label).replace(/[!-/:-@[-`{-~]/g, "").trim();
  return FORBIDDEN_LABELS.some((re) => re.test(t));
}

/* ----------------------------------------------------------- understanding */

const URL_RE = /https?:\/\/[^\s"'«»<>]+/g;
const QUOTED_RE = /["“«‘']([^"”»’']{2,60})["”»’']/g;
const WAIT_RE = /(?:wait|انتظر)\D{0,15}(\d{1,3})\s*(?:s|sec|secs|seconds?|ثانيه|ثواني|ثانية)/i;
const EXPECT_RE =
  /(?:until you see|you (?:will|should) see|should (?:say|show|display)|message(?: saying)?|حتى تظهر|ستظهر|ستري|يجب ان تظهر|رساله)\s*[:-]?\s*["“«']?([^"”»'.\n]{3,60})/gi;

const TAP = ["click", "tap", "press", "select", "choose", "open", "اضغط", "انقر", "اختر", "افتح", "حدد"];
const TYPE = ["enter", "type", "write", "fill", "input", "ادخل", "اكتب", "املا", "ادخال"];
const READ = ["read", "confirm", "agree", "accept", "اقرا", "وافق", "اوافق"];
const SEARCH = ["search", "find", "look for", "ابحث", "جد"];
const CLAIM = ["claim", "collect", "withdraw", "receive reward", "احصل", "استلم", "اجمع", "سحب"];
const QUIZ = ["answer", "quiz", "question", "survey", "اجب", "سوال", "استبيان", "اختبار"];
const NAV = ["go to", "navigate", "section", "tab", "menu", "اذهب", "انتقل", "قسم", "قائمه"];
const STOP = new Set(["the", "and", "for", "you", "your", "with", "then", "that", "this", "from", "into", "are", "will", "على", "الى", "من", "في", "ثم", "هذه", "هذا", "التي", "الذي"]);

export const DEFAULT_SUCCESS = [
  "success", "successfully", "completed", "complete", "done", "reward", "credited", "thank you",
  "تم", "بنجاح", "مكتمل", "اكتمل", "تمت", "شكرا", "تم اضافه",
];

const has = (norm: string, words: string[]) => words.some((w) => norm.includes(normalize(w)));

export function analyzeTask(raw: string): TaskAnalysis {
  const text = raw.trim();
  const norm = normalize(text);
  const policy = evaluatePolicy(text);
  const reqs: Requirement[] = [];
  const ambiguities: string[] = [];

  for (const m of text.matchAll(URL_RE)) {
    const url = m[0].replace(/[.,);]+$/, "");
    reqs.push({ kind: "OPEN_URL", description: `Open ${url} in Chrome`, value: url, target: "" });
  }

  const expected = [...text.matchAll(EXPECT_RE)].map((m) => m[1].trim()).filter((e) => e.length >= 3);
  const hasTap = has(norm, TAP);
  const hasType = has(norm, TYPE);
  const quotes = [...text.matchAll(QUOTED_RE)]
    .map((m) => m[1].trim())
    .filter((q) => !/https?:\/\//.test(q) && !expected.some((e) => e.includes(q) || q.includes(e)));

  if (hasType && quotes.length >= 2) {
    // The quote right after the verb is the text to type; the other one names the field.
    const esc = (q: string) => q.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    const idx = quotes.slice(0, 2).findIndex((q) => new RegExp(`(?:enter|type|write|fill|input|ادخل|اكتب|املا)\\s*["“«‘']${esc(q)}`, "i").test(text));
    const value = idx >= 0 ? quotes[idx] : quotes[1];
    const target = idx >= 0 ? quotes[1 - idx] : quotes[0];
    reqs.push({ kind: "ENTER_TEXT", description: `Enter "${value}" in the field "${target}"`, value, target });
  } else if (hasType && quotes.length === 1) {
    reqs.push({ kind: "ENTER_TEXT", description: `Enter "${quotes[0]}" in the only/selected input field`, value: quotes[0], target: "" });
  } else if (hasType) {
    ambiguities.push("The task asks to enter text but does not say which text.");
  }
  if (hasTap && !(hasType && quotes.length >= 2)) {
    const labels = hasType ? [] : quotes;
    for (const l of labels) reqs.push({ kind: "TAP_LABEL", description: `Tap the control labelled "${l}"`, value: l, target: "" });
    if (labels.length === 0 && !hasType && !reqs.some((r) => r.kind === "OPEN_URL")) {
      ambiguities.push("The task asks to tap something but does not name the control in quotes.");
    }
  }
  const w = WAIT_RE.exec(text);
  if (w) {
    const s = Math.min(parseInt(w[1], 10), 120);
    reqs.push({ kind: "WAIT_SECONDS", description: `Wait ${s} seconds for the page to unlock the next step`, value: String(s), target: "" });
  }
  for (const e of expected) reqs.push({ kind: "EXPECT_TEXT", description: `Page must show "${e}"`, value: e, target: "" });

  const category = !policy.allowed ? "ARTIFICIAL_ENGAGEMENT"
    : has(norm, CLAIM) ? "CLAIM_REWARD"
    : has(norm, QUIZ) ? "QUIZ"
    : hasType ? "FORM_INPUT"
    : has(norm, SEARCH) ? "SEARCH"
    : has(norm, NAV) ? "NAVIGATE"
    : has(norm, READ) ? "READ_AND_CONFIRM"
    : "UNKNOWN";

  if (text.length < 8) ambiguities.push("The instruction is very short.");
  if (/\b(above|below|following|same as before)\b|اعلاه|ادناه/.test(norm) && reqs.length === 0) {
    ambiguities.push("The task refers to content ('above/below/following') that I cannot resolve from the text alone.");
  }
  if (reqs.length === 0 && ambiguities.length === 0) ambiguities.push("No concrete, checkable action was found in the instruction.");

  const confidence = Math.min(0.95, Math.max(0.05, 0.35 + 0.18 * reqs.length - 0.2 * ambiguities.length + (category !== "UNKNOWN" ? 0.1 : 0)));
  const counts = new Map<string, number>();
  for (const t of squash(text).split(" ")) if (t.length > 3 && !STOP.has(t)) counts.set(t, (counts.get(t) ?? 0) + 1);
  const keywords = [...counts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 8).map(([k]) => k);

  const summary = !policy.allowed
    ? `Blocked: ${policy.matched.join(", ")}.`
    : `Category ${category.toLowerCase().replace(/_/g, " ")}; ` +
      (reqs.length === 0 ? "no concrete steps recognised." : `${reqs.length} step(s) to perform and verify.`);

  return {
    originalText: text, category, summary, keywords, requirements: reqs, ambiguities,
    successSignals: [...new Set([...expected, ...DEFAULT_SUCCESS])],
    explicitSuccess: expected.length > 0, policy, confidence: Math.round(confidence * 100) / 100,
  };
}

/* ------------------------------------------------------------ verification */

export type VerifyInput = {
  analysis: TaskAnalysis;
  /** Text visible on the page after the agent finished (two reads 1.5 s apart). */
  pageTextFirst: string;
  pageTextSecond: string;
  requirementsDone: number;
  actionsFailed: number;
  lastActionChangedPage: boolean | null;
  strict: boolean;
};

export type Signal = { name: string; passed: boolean; detail: string };
export type VerifyResult = { verdict: "VERIFIED" | "FAILED" | "INCONCLUSIVE"; confidence: number; summary: string; signals: Signal[]; screenshotAllowed: boolean };

const FAILURE = ["failed", "error", "try again", "invalid", "incorrect", "wrong", "not allowed", "unable to", "expired", "فشل", "خطا", "حاول مره", "غير صحيح", "غير صالح", "خاطئ", "منتهي"];

export function verifyOutcome(i: VerifyInput): VerifyResult {
  const signals: Signal[] = [];
  const total = i.analysis.requirements.length;
  const allDone = total > 0 && i.requirementsDone >= total;
  signals.push({ name: "requirements", passed: allDone && i.actionsFailed === 0, detail: `${i.requirementsDone}/${total} done, ${i.actionsFailed} failed action(s)` });

  const stable = squash(i.pageTextFirst) === squash(i.pageTextSecond);
  signals.push({ name: "stable", passed: stable, detail: stable ? "Page settled" : "Page still changing" });

  const norm = normalize(i.pageTextSecond);
  const failureHit = FAILURE.find((f) => norm.includes(normalize(f)));
  signals.push({ name: "no_failure_text", passed: !failureHit, detail: failureHit ? `Page contains "${failureHit}"` : "No failure wording" });

  const expected = i.analysis.requirements.filter((r) => r.kind === "EXPECT_TEXT");
  const expectedOk = expected.length > 0 && expected.every((r) => containsPhrase(i.pageTextSecond, r.value));
  const generic = i.analysis.successSignals.find((s) => containsPhrase(i.pageTextSecond, s));
  const successText = expected.length > 0 ? expectedOk : !!generic;
  signals.push({
    name: "success_text", passed: successText,
    detail: expected.length > 0 ? `Expected text ${expectedOk ? "present" : "missing"}` : generic ? `Found "${generic}"` : "No success wording on page",
  });

  const effect = i.lastActionChangedPage;
  signals.push({ name: "action_effect", passed: effect !== false, detail: effect === false ? "Last action had no visible effect" : "Page reacted to actions" });

  const hardFail = !!failureHit || i.actionsFailed > 0 || effect === false;
  const core = allDone && stable;
  let verdict: VerifyResult["verdict"];
  if (hardFail) verdict = "FAILED";
  else if (core && successText) verdict = "VERIFIED";
  else if (core && !i.strict && effect === true) verdict = "VERIFIED";
  else verdict = "INCONCLUSIVE";

  const confidence = verdict === "VERIFIED" ? (successText ? 0.9 : 0.6) : verdict === "INCONCLUSIVE" ? 0.4 : 0.1;
  const summary =
    verdict === "VERIFIED" ? "All requirements done, page stable and healthy" + (successText ? ", success text present." : " (effect-only; strict mode off).")
    : verdict === "FAILED" ? "Outcome not achieved: " + signals.filter((s) => !s.passed).map((s) => s.name).join(", ")
    : "Actions ran but the page shows no explicit proof of success. Not reporting success.";
  return { verdict, confidence, summary, signals, screenshotAllowed: verdict === "VERIFIED" };
}
