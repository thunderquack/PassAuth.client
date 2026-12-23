import { api } from 'sdk';

export default async function (message) {
  if (message.text !== '/start') return;
  await api.sendMessage({
    chat_id: message.chat.id,
    text: 'PassAuth is ready. Open the Mini App from the bot menu to start a passport check.',
  });
}
