import { analyzeTask, verifyOutcome } from "@/lib/engine";

export const dynamic = "force-dynamic";

export async function POST(req: Request) {
  const b = (await req.json().catch(() => null)) as {
    taskText?: string;
    pageTextFirst?: string;
    pageTextSecond?: string;
    requirementsDone?: number;
    actionsFailed?: number;
    lastActionChangedPage?: boolean | null;
    strict?: boolean;
  } | null;
  if (!b || typeof b.taskText !== "string" || b.taskText.length > 2000) {
    return Response.json({ error: "taskText is required (max 2000 chars)." }, { status: 400 });
  }
  const analysis = analyzeTask(b.taskText);
  if (!analysis.policy.allowed) {
    return Response.json({ analysis, result: null, error: analysis.policy.explanation }, { status: 422 });
  }
  const result = verifyOutcome({
    analysis,
    pageTextFirst: String(b.pageTextFirst ?? "").slice(0, 5000),
    pageTextSecond: String(b.pageTextSecond ?? b.pageTextFirst ?? "").slice(0, 5000),
    requirementsDone: Math.max(0, Math.min(50, Number(b.requirementsDone ?? 0))),
    actionsFailed: Math.max(0, Math.min(50, Number(b.actionsFailed ?? 0))),
    lastActionChangedPage: b.lastActionChangedPage ?? null,
    strict: b.strict !== false,
  });
  return Response.json({ analysis, result });
}
