// Run: npm run test:engine   (Node 22+, executes the TypeScript twin of the Android engines)
import test from "node:test";
import assert from "node:assert/strict";
import { evaluatePolicy, isForbiddenControl, analyzeTask, verifyOutcome, containsPhrase } from "../src/lib/engine.ts";

test("policy blocks artificial engagement (EN + AR)", () => {
  for (const t of [
    "Like the post on Facebook",
    "Subscribe to our YouTube channel",
    "Follow the account on Instagram",
    "Watch the video and leave a comment",
    "Visit the page and stay for 30 seconds",
    "Rate us 5 stars",
    "اشترك في القناة",
    "ضع إعجاب على المنشور",
    "زيارة الموقع والبقاء 30 ثانية تصفح",
  ]) assert.equal(evaluatePolicy(t).allowed, false, t);
});

test("policy allows ordinary tasks (no false positives)", () => {
  for (const t of [
    'Open the Settings tab and press "Save"',
    'Enter the code like ABC123 in the field "Code"',
    'Follow the instructions below and press "Continue"',
    'اضغط على زر "حفظ"',
    'Open https://example.com and wait 10 seconds until you see "Unlocked"',
    "قيمة الرصيد ظاهرة. اضغط \"استلام\"",
  ]) assert.equal(evaluatePolicy(t).allowed, true, t);
});

test("forbidden controls are never clicked", () => {
  assert.ok(isForbiddenControl("Subscribe"));
  assert.ok(isForbiddenControl("اشترك"));
  assert.ok(isForbiddenControl("Like!"));
  assert.ok(!isForbiddenControl("Save"));
});

test("understanding extracts url, tap and expected text", () => {
  const a = analyzeTask('Open https://example.com/tasks then press "Submit" until you see "Task completed"');
  assert.deepEqual(a.requirements.map((r) => r.kind), ["OPEN_URL", "TAP_LABEL", "EXPECT_TEXT"]);
  assert.equal(a.requirements[1].value, "Submit");
  assert.equal(a.explicitSuccess, true);
});

test("understanding extracts form input with field label", () => {
  const a = analyzeTask('Enter "12345" in the field "Code" and press Send');
  const r = a.requirements.find((x) => x.kind === "ENTER_TEXT");
  assert.equal(r.target, "Code");
  assert.equal(r.value, "12345");
  assert.equal(a.category, "FORM_INPUT");
});

test("understanding understands Arabic instructions", () => {
  const a = analyzeTask('اضغط على "استلام" حتى تظهر "تمت العملية بنجاح"');
  assert.deepEqual(a.requirements.map((r) => r.kind), ["TAP_LABEL", "EXPECT_TEXT"]);
});

test("ambiguous or too-short instructions yield no steps and ambiguities", () => {
  const a = analyzeTask("Do it");
  assert.equal(a.requirements.length, 0);
  assert.ok(a.ambiguities.length > 0);
  assert.ok(a.confidence < 0.3);
});

test("blocked task is categorised as artificial engagement", () => {
  const a = analyzeTask('Press "Subscribe"');
  assert.equal(a.policy.allowed, false);
  assert.equal(a.category, "ARTIFICIAL_ENGAGEMENT");
});

test("phrase matching is whole-word", () => {
  assert.equal(containsPhrase("تمرين اليوم", "تم"), false);
  assert.equal(containsPhrase("تم الارسال", "تم"), true);
  assert.equal(containsPhrase("Task completed!", "task completed"), true);
});

const base = (task) => analyzeTask(task);
const input = (analysis, over = {}) => ({
  analysis, pageTextFirst: "Task completed", pageTextSecond: "Task completed",
  requirementsDone: analysis.requirements.length, actionsFailed: 0, lastActionChangedPage: true, strict: true, ...over,
});
const TASK = 'Press "Submit" until you see "Task completed"';

test("verification: success only with explicit text + effect + stability", () => {
  const r = verifyOutcome(input(base(TASK)));
  assert.equal(r.verdict, "VERIFIED");
  assert.equal(r.screenshotAllowed, true);
});

test("verification: click without page effect is never success", () => {
  const r = verifyOutcome(input(base(TASK), { lastActionChangedPage: false }));
  assert.equal(r.verdict, "FAILED");
  assert.equal(r.screenshotAllowed, false);
});

test("verification: failure wording beats success wording", () => {
  const r = verifyOutcome(input(base(TASK), { pageTextSecond: "Task completed\nError: try again" }));
  assert.equal(r.verdict, "FAILED");
});

test("verification: missing expected text is inconclusive, no screenshot", () => {
  const r = verifyOutcome(input(base(TASK), { pageTextFirst: "Welcome", pageTextSecond: "Welcome" }));
  assert.equal(r.verdict, "INCONCLUSIVE");
  assert.equal(r.screenshotAllowed, false);
});

test("verification: unstable page is not verified", () => {
  const r = verifyOutcome(input(base(TASK), { pageTextFirst: "Loading", pageTextSecond: "Task completed" }));
  assert.notEqual(r.verdict, "VERIFIED");
});

test("verification: strict mode rejects effect-only; relaxed accepts with lower confidence", () => {
  const a = base('Press "Continue"');
  const page = { pageTextFirst: "Welcome", pageTextSecond: "Welcome" };
  assert.equal(verifyOutcome(input(a, { ...page, strict: true })).verdict, "INCONCLUSIVE");
  const relaxed = verifyOutcome(input(a, { ...page, strict: false }));
  assert.equal(relaxed.verdict, "VERIFIED");
  assert.ok(relaxed.confidence < 0.7);
});

test("verification: not all requirements done is not success", () => {
  const a = base(TASK);
  const r = verifyOutcome(input(a, { requirementsDone: 1 }));
  assert.notEqual(r.verdict, "VERIFIED");
});
