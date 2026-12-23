import { table, integer, text } from 'sdk/db';

export const verificationSessions = table('verification_sessions', {
  id: text('id').primaryKey(),
  userId: integer('user_id').notNull(),
  status: text('status').notNull(),
  createdAt: integer('created_at').notNull(),
  expiresAt: integer('expires_at').notNull(),
});
