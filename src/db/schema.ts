import { boolean, integer, jsonb, pgTable, real, serial, text, timestamp } from "drizzle-orm/pg-core";

/** History of tasks analysed in the web playground (the Android app keeps its own Room history on-device). */
export const taskAnalyses = pgTable("task_analyses", {
  id: serial("id").primaryKey(),
  taskText: text("task_text").notNull(),
  category: text("category").notNull(),
  summary: text("summary").notNull(),
  confidence: real("confidence").notNull(),
  policyAllowed: boolean("policy_allowed").notNull(),
  policyMatched: jsonb("policy_matched").$type<string[]>().notNull(),
  requirementCount: integer("requirement_count").notNull(),
  analysis: jsonb("analysis").notNull(),
  createdAt: timestamp("created_at", { withTimezone: true }).defaultNow().notNull(),
});

export type TaskAnalysisRow = typeof taskAnalyses.$inferSelect;
