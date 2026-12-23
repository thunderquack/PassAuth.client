import { db } from 'sdk';
import { verificationSessions } from '../schema.js';

export default async function (_input, ctx) {
  const userId = ctx.initData.user.id;
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  const id = [...bytes].map(value => value.toString(16).padStart(2, '0')).join('');
  const now = Math.floor(Date.now() / 1000);
  const expiresAt = now + 300;
  await db.insert(verificationSessions).values({
    id, userId, status: 'pending', createdAt: now, expiresAt,
  }).run();
  return { id, status: 'pending', expiresAt };
}
