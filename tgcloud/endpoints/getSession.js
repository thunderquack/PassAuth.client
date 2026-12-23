import { db, EndpointError } from 'sdk';
import { and, eq } from 'sdk/db';
import { verificationSessions } from '../schema.js';

export default async function (input, ctx) {
  const id = input?.id;
  if (typeof id !== 'string' || !/^[0-9a-f]{32}$/.test(id)) {
    throw new EndpointError('Invalid session', { code: 'INVALID_SESSION' });
  }
  const session = await db.select().from(verificationSessions)
    .where(and(eq(verificationSessions.id, id),
               eq(verificationSessions.userId, ctx.initData.user.id))).get();
  if (!session) throw new EndpointError('Session not found', { code: 'NOT_FOUND' });
  return {
    id: session.id,
    status: session.expiresAt <= Math.floor(Date.now() / 1000) ? 'expired' : session.status,
    expiresAt: session.expiresAt,
  };
}
