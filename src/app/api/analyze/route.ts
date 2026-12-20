import { desc } from "drizzle-orm";
import { db } from "@/db";
import { taskAnalyses } from "@/db/schema";
import { analyzeTask } from "@/lib/engine";

export const dynamic = "force-dynamic";

export async function GET() {
  const rows = await db.select().from(taskAnalyses).orderBy(desc(taskAnalyses.createdAt)).limit(15);
  return Response.json({ items: rows });
}

export async function POST(req: Request) {
  const body = (await req.json().catch(() => null)) as { text?: unknown } | null;
  const text = typeof body?.text === "string" ? body.text.trim() : "";
  if (text.length < 1 || text.length > 2000) {
    return Response.json({ error: "Task text must be 1–2000 characters." }, { status: 400 });
  }
  const analysis = analyzeTask(text);
  const [row] = await db
    .insert(taskAnalyses)
    .values({
      taskText: text,
      category: analysis.category,
      summary: analysis.summary,
      confidence: analysis.confidence,
      policyAllowed: analysis.policy.allowed,
      policyMatched: analysis.policy.matched,
      requirementCount: analysis.requirements.length,
      analysis,
    })
    .returning();
  return Response.json({ id: row.id, analysis });
}

export async function DELETE() {
  await db.delete(taskAnalyses);
  return Response.json({ ok: true });
}
