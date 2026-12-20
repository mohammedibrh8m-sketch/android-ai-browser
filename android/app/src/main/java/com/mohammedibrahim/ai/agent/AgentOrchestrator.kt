package com.mohammedibrahim.ai.agent

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.mohammedibrahim.ai.MainActivity
import com.mohammedibrahim.ai.ai.*
import com.mohammedibrahim.ai.ai.llm.LlmClient
import com.mohammedibrahim.ai.browser.*
import com.mohammedibrahim.ai.capture.EvidenceCapturer
import com.mohammedibrahim.ai.data.SettingsStore
import com.mohammedibrahim.ai.data.TaskEntity
import com.mohammedibrahim.ai.data.TaskRepository
import com.mohammedibrahim.ai.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID

enum class AgentPhase {
    IDLE, PRECHECK, UNDERSTANDING, READING, PLANNING, ACTING, WAITING, VERIFYING,
    REQUESTING_EVIDENCE, CAPTURING, NEEDS_USER
}

data class AgentUiState(
    val running: Boolean = false,
    val phase: AgentPhase = AgentPhase.IDLE,
    val taskId: String? = null,
    val taskText: String? = null,
    val thought: String = "",
    val verification: VerificationResult? = null,
    val log: List<String> = emptyList()
)

/**
 * Runs the pipeline for each queued task:
 *   understand → policy → open Chrome → (read → reason → act → check effect)* → verify → [grant] → ONE screenshot → save.
 * It is the only component that talks to all modules; each module stays independent and testable.
 * Screenshots happen in exactly one place (the end of [processTask]) and only after Verdict.VERIFIED.
 */
class AgentOrchestrator(
    private val app: Context,
    private val repo: TaskRepository,
    private val settingsStore: SettingsStore,
    private val reader: PageReader,
    private val executor: ActionExecutor,
    private val capturer: EvidenceCapturer,
    private val understanding: TaskUnderstandingEngine,
    private val visual: VisualUnderstandingEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var sessionPrepared = false

    private val _state = MutableStateFlow(AgentUiState())
    val state: StateFlow<AgentUiState> = _state.asStateFlow()

    fun start() {
        if (job?.isActive == true) return
        sessionPrepared = false
        _state.value = AgentUiState(running = true, phase = AgentPhase.PRECHECK)
        AgentForegroundService.start(app)
        job = scope.launch {
            try {
                runQueue()
            } finally {
                _state.update { it.copy(running = false, phase = if (it.phase == AgentPhase.NEEDS_USER) it.phase else AgentPhase.IDLE) }
                AgentForegroundService.stop(app)
            }
        }
    }

    fun stop() { job?.cancel() }

    suspend fun addTask(text: String) {
        repo.save(TaskEntity(UUID.randomUUID().toString(), text.trim(), "", TaskCategory.UNKNOWN.name,
            TaskStatus.QUEUED.name, null, System.currentTimeMillis(), null, null, null, ""))
    }

    /** Reads the instruction text currently shown in Chrome (accessibility text only — no screenshot). */
    suspend fun readInstructionsFromChrome(): String? {
        if (!AgentAccessibilityService.connected.value) return null
        ChromeLauncher.open(app, null)
        delay(2500)
        val snap = reader.readSettled()
        val text = snap?.visibleText?.take(1200)?.trim()
        runCatching {
            (AgentAccessibilityService.instance ?: app).startActivity(
                Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        return text?.ifBlank { null }
    }

    private suspend fun runQueue() {
        var processed = 0
        while (currentCoroutineContext().isActive) {
            val next = repo.nextQueued() ?: break
            val halt = processTask(next)
            processed++
            if (halt) break
        }
        if (processed == 0) _state.update { it.copy(thought = "The queue is empty.") }
    }

    private fun phase(p: AgentPhase) = _state.update { it.copy(phase = p) }
    private fun thought(s: String) = _state.update { it.copy(thought = s) }

    /** @return true when the whole queue must pause because the user has to act. */
    private suspend fun processTask(t0: TaskEntity): Boolean {
        var t = t0
        val log = mutableListOf<String>()
        fun logLine(s: String) { log += s; _state.update { it.copy(log = (it.log + s).takeLast(60)) } }
        suspend fun persist(
            status: TaskStatus, error: String? = null, verification: String? = null,
            shot: String? = null, completed: Boolean = false
        ) {
            t = t.copy(
                status = status.name, error = error ?: t.error, verification = verification ?: t.verification,
                screenshotPath = shot ?: t.screenshotPath,
                completedAt = if (completed) System.currentTimeMillis() else t.completedAt,
                stepLog = log.joinToString("\n")
            )
            repo.save(t)
        }

        _state.value = AgentUiState(running = true, phase = AgentPhase.PRECHECK, taskId = t.id, taskText = t.originalText)
        val settings = settingsStore.load()
        // The LLM is used ONLY if the user explicitly allowed sending task/page text to it.
        val llm = if (settings.allowPageToAi) settings.llmConfig()?.let { LlmClient(it) } else null

        try {
            persist(TaskStatus.ANALYZING)
            phase(AgentPhase.UNDERSTANDING)
            var analysis = understanding.analyze(t.originalText)
            if (llm != null && isOnline()) analysis = runCatching { understanding.refine(analysis, llm) }.getOrDefault(analysis)
            t = t.copy(interpretation = analysis.readable(), category = analysis.category.name)
            logLine("Understood: ${analysis.summary}")
            thought(analysis.summary)

            // 1) Policy gate — refuse artificial engagement before touching anything.
            if (!analysis.policy.allowed) {
                logLine("Policy refusal: ${analysis.policy.matched.joinToString()}")
                persist(TaskStatus.BLOCKED_POLICY, error = analysis.policy.explanation, completed = true)
                return false
            }
            // 2) Do I understand it well enough to act? If not, stop and ask.
            if (analysis.requirements.isEmpty() && llm == null) {
                persist(TaskStatus.NEEDS_USER, error = "I could not understand concrete steps. " + analysis.ambiguities.joinToString(" "))
                phase(AgentPhase.NEEDS_USER)
                return true
            }
            // 3) Prerequisites.
            if (!ChromeLauncher.isInstalled(app)) {
                persist(TaskStatus.FAILED, error = "Google Chrome is not installed.", completed = true); return false
            }
            if (!AgentAccessibilityService.connected.value) {
                persist(TaskStatus.NEEDS_USER, error = "Page access (Accessibility service) is not enabled. Enable it in Android settings, then start again.")
                phase(AgentPhase.NEEDS_USER)
                return true
            }
            if (!isOnline()) {
                persist(TaskStatus.FAILED, error = "No working internet connection.", completed = true); return false
            }

            persist(TaskStatus.RUNNING)
            prepareBrowser(settings.startUrl, settings.sectionLabel, analysis, ::logLine)

            val reasoning = ReasoningEngine(visual, llm, settings.allowPageToAi)
            val verifier = VerificationEngine(visual, llm, settings.allowPageToAi, settings.strictVerification)
            val trace = RunTrace()
            val waited = mutableSetOf<Int>()
            var prev: PageSnapshot? = null
            var scrolls = 0
            var noEffect = 0
            var failedActions = 0
            var relaunches = 0
            var actionSteps = 0
            var iterations = 0
            val hardCap = settings.maxSteps * 3

            while (actionSteps < settings.maxSteps && iterations < hardCap) {
                currentCoroutineContext().ensureActive()
                iterations++

                phase(AgentPhase.READING)
                val snap = reader.readSettled()
                if (snap == null) {
                    if (relaunches++ < 2) { ChromeLauncher.open(app, null); delay(1500); continue }
                    persist(TaskStatus.FAILED, error = "Chrome is not in the foreground or its page cannot be read (unexpected navigation or accessibility access lost).", completed = true)
                    return false
                }
                val u = visual.understand(snap, prev)
                if (u.kind == PageKind.ERROR && !isOnline()) {
                    persist(TaskStatus.FAILED, error = "Network connection lost while the page was loading.", completed = true); return false
                }

                phase(AgentPhase.PLANNING)
                val action = reasoning.nextAction(
                    ReasoningContext(analysis, u, trace.requirementsDone, trace.steps, scrolls, waited)
                )
                thought(action.reason)
                logLine("Plan: ${action.describe()} — ${action.reason}")

                when (action) {
                    is AgentAction.Finish -> return verifyAndCapture(t.id, analysis, trace, verifier, llm != null, ::logLine) { s, e, v, shot, done -> persist(s, e, v, shot, done) }
                    is AgentAction.AskUser -> { persist(TaskStatus.NEEDS_USER, error = action.question); phase(AgentPhase.NEEDS_USER); return true }
                    is AgentAction.Abort -> { persist(TaskStatus.FAILED, error = action.reason, completed = true); return false }
                    else -> Unit
                }

                phase(if (action is AgentAction.Wait) AgentPhase.WAITING else AgentPhase.ACTING)
                val res = executor.execute(action)

                var changed = false
                if (action !is AgentAction.Wait && action !is AgentAction.MarkDone) {
                    val after = reader.readSettled()
                    changed = after != null && after.fingerprint != snap.fingerprint
                    prev = after ?: snap
                } else prev = snap

                val rec = StepRecord(trace.steps.size + 1, action.describe(), res.performed, changed, res.detail)
                trace.steps += rec
                logLine(rec.line())

                if (action !is AgentAction.Wait && action !is AgentAction.MarkDone) actionSteps++
                if (action is AgentAction.Scroll) scrolls++

                // Attempted ≠ completed: only count a requirement as done when the page really reacted.
                val ri = action.reqIndex
                if (!res.performed) {
                    if (res.detail.startsWith("Policy") || res.detail.startsWith("Refused")) {
                        persist(TaskStatus.FAILED, error = res.detail, completed = true); return false
                    }
                    if (action !is AgentAction.Scroll && ++failedActions >= 3) {
                        persist(TaskStatus.FAILED, error = "Repeated action failures: ${res.detail}", completed = true); return false
                    }
                } else when (action) {
                    is AgentAction.MarkDone -> ri?.let { trace.requirementsDone += it }
                    is AgentAction.Wait -> ri?.let { waited += it }
                    is AgentAction.Click, is AgentAction.TypeText -> {
                        if (changed) { ri?.let { trace.requirementsDone += it }; noEffect = 0 }
                        else if (++noEffect >= 2) {
                            persist(TaskStatus.FAILED, error = "The action was sent but the page did not react (twice). Not reporting success.", completed = true); return false
                        }
                    }
                    else -> Unit
                }

                val last4 = trace.steps.takeLast(4)
                if (last4.size == 4 && last4.all { it.action == last4[0].action && !it.pageChanged } && last4[0].action != "Wait") {
                    persist(TaskStatus.FAILED, error = "Stuck in a loop repeating: ${last4[0].action}", completed = true); return false
                }
            }
            persist(TaskStatus.FAILED, error = "Step limit reached (${settings.maxSteps}) without completing the task.", completed = true)
            return false
        } catch (e: CancellationException) {
            withContext(NonCancellable) { persist(TaskStatus.CANCELLED, error = "Stopped by the user.", completed = true) }
            throw e
        } catch (e: Exception) {
            persist(TaskStatus.FAILED, error = "Unexpected error: ${e.javaClass.simpleName}: ${e.message}", completed = true)
            return false
        }
    }

    private suspend fun verifyAndCapture(
        taskId: String, analysis: TaskAnalysis, trace: RunTrace, verifier: VerificationEngine, llmUsed: Boolean,
        logLine: (String) -> Unit,
        persist: suspend (TaskStatus, String?, String?, String?, Boolean) -> Unit
    ): Boolean {
        phase(AgentPhase.VERIFYING)
        persist(TaskStatus.VERIFYING, null, null, null, false)
        val result = verifier.verify(analysis, trace) { reader.readSettled(3000, 500) }
        _state.update { it.copy(verification = result) }
        logLine("Verification: ${result.verdict} — ${result.summary}")
        val vText = result.toText()

        val proof = VerifiedProof.issue(result)
        if (proof == null) {
            return if (result.verdict == Verdict.FAILED) {
                persist(TaskStatus.FAILED, result.summary, vText, null, true); false
            } else {
                persist(TaskStatus.NEEDS_USER, result.summary, vText, null, false); phase(AgentPhase.NEEDS_USER); true
            }
        }

        // Verified. NOW (and only now) the single evidence screenshot.
        phase(AgentPhase.REQUESTING_EVIDENCE)
        if (!capturer.ensureGrant(90_000)) {
            persist(TaskStatus.COMPLETED_NO_EVIDENCE, "Task verified, but the screenshot permission was not granted in time.", vText, null, true)
            return false
        }
        ChromeLauncher.open(app, null)
        delay(900)
        if (!verifier.stillShowsSuccess(analysis, reader.readSettled(3000, 500))) {
            persist(TaskStatus.COMPLETED_NO_EVIDENCE, "Task verified, but the page changed before the screenshot, so no misleading screenshot was taken.", vText, null, true)
            return false
        }
        phase(AgentPhase.CAPTURING)
        val file = File(capturer.dir, "$taskId.png")
        val ok = capturer.capture(file, proof)
        if (ok) {
            logLine("Evidence saved.")
            persist(TaskStatus.COMPLETED, null, vText, file.absolutePath, true)
        } else {
            persist(TaskStatus.COMPLETED_NO_EVIDENCE, "Task verified, but the screenshot could not be captured.", vText, null, true)
        }
        return false
    }

    /** Brings Chrome up once per session and, best-effort, opens the configured section (e.g. "Surfing"). */
    private suspend fun prepareBrowser(startUrl: String, section: String, analysis: TaskAnalysis, logLine: (String) -> Unit) {
        val hasUrlReq = analysis.requirements.any { it.kind == RequirementKind.OPEN_URL }
        if (hasUrlReq) return
        if (sessionPrepared) { ChromeLauncher.open(app, null); delay(600); return }
        sessionPrepared = true
        ChromeLauncher.open(app, startUrl.ifBlank { null })
        delay(2500)
        if (section.isBlank()) return
        val snap = reader.readSettled() ?: return
        val u = visual.understand(snap, null)
        if (u.kind != PageKind.CONTENT) return
        val ranked = visual.rank(section, u)
        if (visual.isReliable(ranked) && !EngagementPolicy.isForbiddenControl(ranked[0].node.label)) {
            val r = executor.execute(AgentAction.Click(ranked[0].node, "Open the \"$section\" section"))
            logLine("Opened section \"$section\": ${if (r.performed) "ok" else r.detail}")
        } else logLine("Section \"$section\" control not found or ambiguous; staying on the current page.")
    }

    private fun isOnline(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
