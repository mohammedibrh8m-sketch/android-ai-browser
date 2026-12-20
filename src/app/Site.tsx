"use client";

import { useCallback, useEffect, useState } from "react";
import type { TaskAnalysis, VerifyResult } from "@/lib/engine";

type Lang = "en" | "ar";

const T = {
  en: {
    brand: "Mohammed Ibrahim AI",
    tag: "An Android browser agent that understands before it acts.",
    sub: "Kotlin + Jetpack Compose source project for Google Chrome on Android: task understanding, accessibility-based page reading, independent verification, and exactly one evidence screenshot after a verified completion.",
    download: "Download Android Studio project (ZIP)",
    zipNote: "Complete Kotlin source, Gradle files, EN/AR resources, unit tests and README.",
    honestTitle: "What is real — and what is not",
    impl: "Implemented in source (Android)",
    implList: [
      "4 engines: Task Understanding, Visual (accessibility) Understanding, Reasoning, Verification",
      "AccessibilityService scoped to Chrome only; Chrome launched by Intent",
      "Hard engagement policy (likes/follows/subscribes/views/comments/ratings/timed-visit traffic refused)",
      "MediaProjection screenshot gateway that requires a VERIFIED proof object",
      "Room history, encrypted settings, EN/AR UI with RTL, Compose dark dashboard",
    ],
    tested: "Executed and tested in this environment",
    testedList: [
      "The TypeScript twin of policy + understanding + verification: 16 automated tests passing (scripts/engine.test.mjs)",
      "This web playground, its API and its PostgreSQL history",
    ],
    notTested: "NOT done here",
    notTestedList: [
      "No JDK/Android SDK in this sandbox → the Kotlin project was NOT compiled and no APK exists",
      "Not run on a phone: Chrome accessibility behaviour and MediaProjection must be validated on a device",
      "The IPweb page structure was not inspected; no site-specific logic exists by design",
    ],
    keys: "External services & cost",
    keysList: [
      "No key needed: the on-device brain works offline and free.",
      "Optional: any OpenAI-compatible API key (entered in-app, stored encrypted). Roughly 1–4 short requests per task, typically well under US$0.01 per task with small models.",
      "The LLM may refine understanding and veto success. It can never relax policy or approve a screenshot.",
    ],
    limits: "Limitations you should know",
    limitsList: [
      "Chrome does not expose its DOM. Only the accessibility tree is visible; canvas/image-only controls may be unreadable → the agent stops and asks you.",
      "A WebView/GeckoView browser would give full DOM access but replaces Chrome; it is offered only as an optional future mode, never silently.",
      "Android 14+ makes MediaProjection tokens single-use → consent is requested again for each verified task.",
      "“Surfing”-style tasks that only ask for timed page visits are classified as traffic generation and refused.",
    ],
    playTitle: "Live playground — same logic as the Android engines",
    tabUnderstand: "Understand a task",
    tabVerify: "Verify an outcome",
    taskPh: 'Paste a task, e.g.: Open https://example.com/tasks then press "Submit" until you see "Task completed"',
    analyze: "Analyze",
    examples: "Examples",
    category: "Category",
    confidence: "Confidence",
    reqs: "Requirements",
    noReqs: "No concrete steps — the agent would stop and ask you.",
    ambig: "Unclear",
    allowed: "Policy: allowed",
    blocked: "Policy: REFUSED",
    history: "Saved analyses",
    clear: "Clear",
    vTask: "Task",
    vPage: "Final page text (what Chrome's accessibility tree shows after the agent finished)",
    vDone: "Requirements completed",
    vFailed: "Failed actions",
    vEffect: "Did the last action change the page?",
    yes: "Yes",
    no: "No",
    na: "n/a",
    strict: "Strict verification (explicit success text required)",
    verify: "Verify",
    screenshotYes: "Screenshot ALLOWED — one final capture would now be taken.",
    screenshotNo: "Screenshot NOT allowed — nothing is captured.",
    flowTitle: "Screenshot policy: one picture, only after proof",
    flow: ["Read task", "Understand + policy", "Plan next step", "Act (semantic node action)", "Check page really changed", "Verify (4+ signals, re-read twice)", "VERIFIED?", "ONE screenshot", "Save evidence + history"],
    flowNo: "Never captured: while reading, thinking, navigating, loading, after each click, or on a timer.",
    buildTitle: "Build & install",
    build: [
      "Install Android Studio Koala or newer (JDK 17 bundled).",
      "Open the android/ folder from the ZIP and let Gradle sync (run `gradle wrapper --gradle-version 8.9` if the wrapper jar is missing).",
      "Run ./gradlew testDebugUnitTest, then ./gradlew assembleDebug.",
      "adb install -r app/build/outputs/apk/debug/app-debug.apk",
      "On the phone: enable the accessibility service, add a task, press Start Agent.",
    ],
    footer: "Built to be honest: nothing here claims a result that was not produced.",
  },
  ar: {
    brand: "محمد إبراهيم AI",
    tag: "وكيل ذكي لمتصفح أندرويد يفهم قبل أن يتصرف.",
    sub: "مشروع Kotlin وJetpack Compose لـ Google Chrome على أندرويد: فهم المهمة، قراءة الصفحة عبر الوصول، تحقق مستقل، ولقطة شاشة واحدة فقط بعد التحقق من الإكمال.",
    download: "تحميل مشروع Android Studio (ZIP)",
    zipNote: "الكود الكامل بلغة Kotlin وملفات Gradle وموارد عربي/إنجليزي واختبارات ووثيقة README.",
    honestTitle: "ما هو حقيقي وما ليس كذلك",
    impl: "منفّذ في الكود (أندرويد)",
    implList: [
      "4 محركات: فهم المهمة، الفهم البنيوي للصفحة، الاستدلال، التحقق",
      "خدمة وصول مقيّدة بـ Chrome فقط، وفتح Chrome عبر Intent",
      "سياسة صارمة ترفض الإعجابات والمتابعات والاشتراكات والمشاهدات والتعليقات والتقييمات وزيارات الصفحات بمدة",
      "بوابة لقطات MediaProjection تشترط كائن إثبات «تم التحقق»",
      "سجل Room وإعدادات مشفّرة وواجهة عربي/إنجليزي مع RTL ولوحة داكنة",
    ],
    tested: "تم تنفيذه واختباره في هذه البيئة",
    testedList: [
      "النسخة TypeScript من السياسة والفهم والتحقق: 16 اختباراً آلياً ناجحاً (scripts/engine.test.mjs)",
      "ساحة التجربة هذه وواجهتها البرمجية وسجلها في PostgreSQL",
    ],
    notTested: "لم يتم هنا",
    notTestedList: [
      "لا يوجد JDK/Android SDK في هذه البيئة ← لم يتم تجميع مشروع Kotlin ولا يوجد ملف APK",
      "لم يُجرَّب على هاتف: سلوك الوصول في Chrome وMediaProjection يجب اختبارهما على جهاز",
      "لم يتم فحص بنية صفحات IPweb، ولا يوجد منطق خاص بموقع معيّن عمداً",
    ],
    keys: "الخدمات الخارجية والتكلفة",
    keysList: [
      "لا يلزم مفتاح: العقل المحلي يعمل بدون إنترنت ومجاناً.",
      "اختياري: مفتاح أي API متوافق مع OpenAI (يُدخل داخل التطبيق ويُخزَّن مشفّراً). حوالي 1–4 طلبات قصيرة لكل مهمة، وغالباً أقل بكثير من 0.01 دولار للمهمة مع النماذج الصغيرة.",
      "يمكن للنموذج تحسين الفهم أو نقض النجاح، لكنه لا يستطيع تخفيف السياسة ولا الموافقة على لقطة.",
    ],
    limits: "قيود يجب أن تعرفها",
    limitsList: [
      "Chrome لا يكشف DOM. تظهر فقط شجرة الوصول؛ العناصر المرسومة كصور قد لا تُقرأ ← يتوقف الوكيل ويطلب مساعدتك.",
      "متصفح WebView يمنح وصولاً كاملاً للـ DOM لكنه يستبدل Chrome؛ يُقترح كوضع اختياري مستقبلي فقط وليس بصمت.",
      "أندرويد 14+ يجعل رمز MediaProjection للاستخدام مرة واحدة ← يُطلب الإذن من جديد لكل مهمة تم التحقق منها.",
      "مهام «التصفح» التي تطلب فقط زيارة صفحة لمدة محددة تُصنَّف كتوليد زيارات وتُرفض.",
    ],
    playTitle: "ساحة تجربة مباشرة — نفس منطق محركات أندرويد",
    tabUnderstand: "فهم مهمة",
    tabVerify: "التحقق من نتيجة",
    taskPh: 'الصق مهمة، مثال: اضغط على "استلام" حتى تظهر "تمت العملية بنجاح"',
    analyze: "تحليل",
    examples: "أمثلة",
    category: "النوع",
    confidence: "الثقة",
    reqs: "المتطلبات",
    noReqs: "لا توجد خطوات واضحة — سيتوقف الوكيل ويسألك.",
    ambig: "غير واضح",
    allowed: "السياسة: مسموح",
    blocked: "السياسة: مرفوض",
    history: "التحليلات المحفوظة",
    clear: "مسح",
    vTask: "المهمة",
    vPage: "نص الصفحة النهائي (ما تعرضه شجرة الوصول في Chrome بعد انتهاء الوكيل)",
    vDone: "المتطلبات المنجزة",
    vFailed: "الإجراءات الفاشلة",
    vEffect: "هل غيّر آخر إجراء الصفحة؟",
    yes: "نعم",
    no: "لا",
    na: "غير متاح",
    strict: "تحقق صارم (يشترط نص نجاح صريح)",
    verify: "تحقق",
    screenshotYes: "اللقطة مسموحة — ستُلتقط صورة نهائية واحدة الآن.",
    screenshotNo: "اللقطة غير مسموحة — لن يُلتقط شيء.",
    flowTitle: "سياسة اللقطات: صورة واحدة بعد الإثبات فقط",
    flow: ["قراءة المهمة", "فهم + سياسة", "تخطيط الخطوة", "تنفيذ (إجراء دلالي)", "التأكد من تغيّر الصفحة فعلاً", "تحقق (4+ إشارات، قراءتان)", "تم التحقق؟", "لقطة واحدة", "حفظ الدليل والسجل"],
    flowNo: "لا تُلتقط أبداً: أثناء القراءة أو التفكير أو التنقل أو التحميل أو بعد كل نقرة أو بمؤقت.",
    buildTitle: "البناء والتثبيت",
    build: [
      "ثبّت Android Studio Koala أو أحدث (يتضمن JDK 17).",
      "افتح مجلد android/ من الملف المضغوط واترك Gradle يزامن (نفّذ `gradle wrapper --gradle-version 8.9` إن غاب ملف wrapper).",
      "شغّل ./gradlew testDebugUnitTest ثم ./gradlew assembleDebug.",
      "adb install -r app/build/outputs/apk/debug/app-debug.apk",
      "على الهاتف: فعّل خدمة الوصول، أضف مهمة، ثم اضغط تشغيل الوكيل.",
    ],
    footer: "مبني على الصدق: لا شيء هنا يدّعي نتيجة لم تتحقق فعلاً.",
  },
} as const;

const EXAMPLES: Record<Lang, string[]> = {
  en: [
    'Open https://example.com/tasks then press "Submit" until you see "Task completed"',
    'Enter "12345" in the field "Code" and press "Send"',
    "Subscribe to the channel and like the video",
    "Visit the page and stay for 30 seconds",
    "Do it",
  ],
  ar: [
    'اضغط على "استلام" حتى تظهر "تمت العملية بنجاح"',
    'اكتب "12345" في حقل "الرمز" ثم اضغط "إرسال"',
    "اشترك في القناة وضع إعجاب",
    "زيارة الصفحة والبقاء 30 ثانية تصفح",
    "نفّذها",
  ],
};

type HistoryRow = { id: number; taskText: string; category: string; confidence: number; policyAllowed: boolean; requirementCount: number };

export default function Site() {
  const [lang, setLang] = useState<Lang>("en");
  const t = T[lang];
  const [tab, setTab] = useState<"u" | "v">("u");

  useEffect(() => {
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === "ar" ? "rtl" : "ltr";
  }, [lang]);

  return (
    <div className="min-h-screen bg-[#0B0F1A] text-slate-100">
      <div className="pointer-events-none fixed inset-0 -z-0 bg-[radial-gradient(60%_40%_at_20%_0%,rgba(124,92,255,.18),transparent),radial-gradient(50%_40%_at_90%_10%,rgba(34,211,238,.12),transparent)]" />
      <div className="relative mx-auto max-w-5xl px-5 pb-20">
        <header className="flex items-center justify-between py-5">
          <span className="bg-gradient-to-r from-violet-400 to-cyan-300 bg-clip-text text-xl font-extrabold italic text-transparent">{t.brand}</span>
          <div className="flex gap-1 rounded-full border border-slate-700 bg-slate-900/70 p-1 text-sm">
            {(["en", "ar"] as Lang[]).map((l) => (
              <button key={l} onClick={() => setLang(l)} className={`rounded-full px-3 py-1 transition ${lang === l ? "bg-violet-500 text-white" : "text-slate-400 hover:text-white"}`}>
                {l === "en" ? "English" : "العربية"}
              </button>
            ))}
          </div>
        </header>

        <section className="py-10 sm:py-16">
          <h1 className="max-w-3xl text-4xl font-extrabold leading-tight sm:text-6xl">{t.tag}</h1>
          <p className="mt-5 max-w-2xl text-lg text-slate-400">{t.sub}</p>
          <div className="mt-8 flex flex-wrap items-center gap-4">
            <a href="/MohammedIbrahimAI-android-project.zip" download className="rounded-xl bg-gradient-to-r from-violet-500 to-cyan-400 px-6 py-3 font-semibold text-slate-950 shadow-lg shadow-violet-500/20 transition hover:scale-[1.02]">
              ⬇ {t.download}
            </a>
            <span className="text-sm text-slate-500">{t.zipNote}</span>
          </div>
        </section>

        <h2 className="mb-4 text-2xl font-bold">{t.honestTitle}</h2>
        <section className="grid gap-4 md:grid-cols-2">
          <Card title={t.impl} tone="ok" items={t.implList} />
          <Card title={t.tested} tone="ok" items={t.testedList} />
          <Card title={t.notTested} tone="warn" items={t.notTestedList} />
          <Card title={t.keys} tone="info" items={t.keysList} />
          <div className="md:col-span-2"><Card title={t.limits} tone="warn" items={t.limitsList} /></div>
        </section>

        <section className="mt-14">
          <h2 className="mb-4 text-2xl font-bold">{t.playTitle}</h2>
          <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-5 backdrop-blur">
            <div className="mb-4 flex gap-2">
              {([["u", t.tabUnderstand], ["v", t.tabVerify]] as const).map(([k, label]) => (
                <button key={k} onClick={() => setTab(k)} className={`rounded-lg px-4 py-2 text-sm font-medium ${tab === k ? "bg-violet-500 text-white" : "bg-slate-800 text-slate-300 hover:bg-slate-700"}`}>{label}</button>
              ))}
            </div>
            {tab === "u" ? <Understand lang={lang} /> : <Verify lang={lang} />}
          </div>
        </section>

        <section className="mt-14">
          <h2 className="mb-4 text-2xl font-bold">{t.flowTitle}</h2>
          <ol className="flex flex-wrap gap-2">
            {t.flow.map((s, i) => (
              <li key={s} className={`rounded-full border px-4 py-2 text-sm ${i === 7 ? "border-cyan-400 bg-cyan-400/10 font-semibold text-cyan-300" : i === 6 ? "border-violet-400 bg-violet-400/10 text-violet-200" : "border-slate-700 bg-slate-900 text-slate-300"}`}>
                {i + 1}. {s}
              </li>
            ))}
          </ol>
          <p className="mt-3 text-sm text-slate-400">🚫 {t.flowNo}</p>
        </section>

        <section className="mt-14">
          <h2 className="mb-4 text-2xl font-bold">{t.buildTitle}</h2>
          <ol className="list-decimal space-y-2 ps-6 text-slate-300">
            {t.build.map((b) => <li key={b} dir="ltr" className={lang === "ar" ? "text-start" : ""}>{b}</li>)}
          </ol>
        </section>

        <footer className="mt-16 border-t border-slate-800 pt-6 text-sm text-slate-500">{t.footer}</footer>
      </div>
    </div>
  );
}

function Card({ title, items, tone }: { title: string; items: readonly string[]; tone: "ok" | "warn" | "info" }) {
  const dot = tone === "ok" ? "bg-emerald-400" : tone === "warn" ? "bg-amber-400" : "bg-cyan-400";
  return (
    <div className="h-full rounded-2xl border border-slate-800 bg-slate-900/60 p-5">
      <h3 className="mb-3 flex items-center gap-2 font-semibold"><span className={`h-2.5 w-2.5 rounded-full ${dot}`} />{title}</h3>
      <ul className="space-y-2 text-sm text-slate-300">
        {items.map((i) => <li key={i} className="leading-relaxed">• {i}</li>)}
      </ul>
    </div>
  );
}

function Understand({ lang }: { lang: Lang }) {
  const t = T[lang];
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [analysis, setAnalysis] = useState<TaskAnalysis | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [history, setHistory] = useState<HistoryRow[]>([]);

  const load = useCallback(async () => {
    const r = await fetch("/api/analyze");
    if (r.ok) setHistory((await r.json()).items);
  }, []);
  useEffect(() => { void load(); }, [load]);

  async function run(value = text) {
    setBusy(true);
    setError(null);
    const r = await fetch("/api/analyze", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ text: value }) });
    const j = await r.json();
    setBusy(false);
    if (!r.ok) { setError(j.error ?? "Error"); return; }
    setAnalysis(j.analysis);
    void load();
  }

  return (
    <div className="space-y-4">
      <textarea value={text} onChange={(e) => setText(e.target.value)} rows={3} placeholder={t.taskPh} className="w-full rounded-xl border border-slate-700 bg-slate-950 p-3 text-sm outline-none focus:border-violet-400" />
      <div className="flex flex-wrap items-center gap-2">
        <button disabled={busy || !text.trim()} onClick={() => run()} className="rounded-lg bg-violet-500 px-5 py-2 text-sm font-semibold text-white disabled:opacity-40">{busy ? "…" : t.analyze}</button>
        <span className="text-xs text-slate-500">{t.examples}:</span>
        {EXAMPLES[lang].map((e) => (
          <button key={e} onClick={() => { setText(e); void run(e); }} className="max-w-[16rem] truncate rounded-full border border-slate-700 px-3 py-1 text-xs text-slate-300 hover:border-violet-400">{e}</button>
        ))}
      </div>
      {error && <p className="text-sm text-red-400">{error}</p>}
      {analysis && (
        <div className="space-y-3 rounded-xl border border-slate-800 bg-slate-950/70 p-4 text-sm">
          <div className="flex flex-wrap items-center gap-3">
            <span className={`rounded-full px-3 py-1 text-xs font-bold ${analysis.policy.allowed ? "bg-emerald-500/15 text-emerald-300" : "bg-red-500/15 text-red-300"}`}>{analysis.policy.allowed ? t.allowed : t.blocked}</span>
            <span className="text-slate-400">{t.category}: <b className="text-slate-100">{analysis.category}</b></span>
            <span className="text-slate-400">{t.confidence}: <b className="text-slate-100">{Math.round(analysis.confidence * 100)}%</b></span>
          </div>
          <p className="text-slate-300">{analysis.summary}</p>
          {!analysis.policy.allowed && <p className="rounded-lg bg-red-500/10 p-3 text-red-200">{analysis.policy.explanation}</p>}
          {analysis.policy.allowed && (
            <div>
              <h4 className="mb-1 font-semibold">{t.reqs}</h4>
              {analysis.requirements.length === 0 ? <p className="text-amber-300">{t.noReqs}</p> : (
                <ol className="list-decimal space-y-1 ps-5 text-slate-300">
                  {analysis.requirements.map((r, i) => <li key={i}><code className="text-cyan-300">{r.kind}</code> — {r.description}</li>)}
                </ol>
              )}
            </div>
          )}
          {analysis.ambiguities.length > 0 && (
            <div><h4 className="mb-1 font-semibold">{t.ambig}</h4>{analysis.ambiguities.map((a) => <p key={a} className="text-amber-300">• {a}</p>)}</div>
          )}
        </div>
      )}
      {history.length > 0 && (
        <div>
          <div className="mb-2 flex items-center justify-between">
            <h4 className="text-sm font-semibold text-slate-300">{t.history}</h4>
            <button onClick={async () => { await fetch("/api/analyze", { method: "DELETE" }); setHistory([]); }} className="text-xs text-slate-500 hover:text-red-400">{t.clear}</button>
          </div>
          <ul className="space-y-1">
            {history.map((h) => (
              <li key={h.id} className="flex items-center justify-between gap-3 rounded-lg bg-slate-950/60 px-3 py-2 text-xs">
                <span className="truncate text-slate-300">{h.taskText}</span>
                <span className={h.policyAllowed ? "text-emerald-300" : "text-red-300"}>{h.policyAllowed ? `${h.category} · ${h.requirementCount}` : "REFUSED"}</span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}

function Verify({ lang }: { lang: Lang }) {
  const t = T[lang];
  const [task, setTask] = useState(lang === "ar" ? 'اضغط على "استلام" حتى تظهر "تمت العملية بنجاح"' : 'Press "Submit" until you see "Task completed"');
  const [page, setPage] = useState(lang === "ar" ? "تمت العملية بنجاح" : "Task completed");
  const [done, setDone] = useState(2);
  const [failed, setFailed] = useState(0);
  const [effect, setEffect] = useState<"yes" | "no" | "na">("yes");
  const [strict, setStrict] = useState(true);
  const [result, setResult] = useState<VerifyResult | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function run() {
    setError(null);
    const r = await fetch("/api/verify", {
      method: "POST", headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ taskText: task, pageTextFirst: page, pageTextSecond: page, requirementsDone: done, actionsFailed: failed, lastActionChangedPage: effect === "na" ? null : effect === "yes", strict }),
    });
    const j = await r.json();
    if (!r.ok) { setError(j.error ?? "Error"); setResult(null); return; }
    setResult(j.result);
  }

  const field = "w-full rounded-lg border border-slate-700 bg-slate-950 p-2 text-sm outline-none focus:border-violet-400";
  return (
    <div className="space-y-3">
      <label className="block text-xs text-slate-400">{t.vTask}<input value={task} onChange={(e) => setTask(e.target.value)} className={field} /></label>
      <label className="block text-xs text-slate-400">{t.vPage}<textarea rows={3} value={page} onChange={(e) => setPage(e.target.value)} className={field} /></label>
      <div className="grid gap-3 sm:grid-cols-3">
        <label className="text-xs text-slate-400">{t.vDone}<input type="number" min={0} value={done} onChange={(e) => setDone(Number(e.target.value))} className={field} /></label>
        <label className="text-xs text-slate-400">{t.vFailed}<input type="number" min={0} value={failed} onChange={(e) => setFailed(Number(e.target.value))} className={field} /></label>
        <label className="text-xs text-slate-400">{t.vEffect}
          <select value={effect} onChange={(e) => setEffect(e.target.value as "yes" | "no" | "na")} className={field}>
            <option value="yes">{t.yes}</option><option value="no">{t.no}</option><option value="na">{t.na}</option>
          </select>
        </label>
      </div>
      <label className="flex items-center gap-2 text-sm text-slate-300"><input type="checkbox" checked={strict} onChange={(e) => setStrict(e.target.checked)} />{t.strict}</label>
      <button onClick={run} className="rounded-lg bg-violet-500 px-5 py-2 text-sm font-semibold text-white">{t.verify}</button>
      {error && <p className="text-sm text-red-400">{error}</p>}
      {result && (
        <div className="space-y-2 rounded-xl border border-slate-800 bg-slate-950/70 p-4 text-sm">
          <p className={`text-lg font-bold ${result.verdict === "VERIFIED" ? "text-emerald-300" : result.verdict === "FAILED" ? "text-red-300" : "text-amber-300"}`}>
            {result.verdict} · {Math.round(result.confidence * 100)}%
          </p>
          <p className="text-slate-300">{result.summary}</p>
          <ul className="space-y-1 text-xs">
            {result.signals.map((s) => <li key={s.name} className={s.passed ? "text-emerald-300" : "text-red-300"}>{s.passed ? "✔" : "✘"} {s.name}: {s.detail}</li>)}
          </ul>
          <p className={`rounded-lg p-3 ${result.screenshotAllowed ? "bg-cyan-400/10 text-cyan-200" : "bg-slate-800 text-slate-300"}`}>
            📸 {result.screenshotAllowed ? t.screenshotYes : t.screenshotNo}
          </p>
        </div>
      )}
    </div>
  );
}
