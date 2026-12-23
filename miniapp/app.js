const tg = window.Telegram?.WebApp;
const status = document.getElementById('status');
const startButton = document.getElementById('start');
const refreshButton = document.getElementById('refresh');
let session = null;

tg?.ready();
tg?.expand();

function setStatus(message) {
  status.textContent = message;
}

function callEndpoint(name, input = {}) {
  return new Promise((resolve, reject) => {
    if (!tg?.Serverless?.call) {
      reject(new Error('Open this Mini App inside Telegram Serverless.'));
      return;
    }
    tg.Serverless.call(name, input, (error, data) => {
      if (error) reject(new Error(error.message || 'Serverless request failed.'));
      else resolve(data);
    });
  });
}

startButton.addEventListener('click', async () => {
  startButton.disabled = true;
  try {
    setStatus('Creating verification session...');
    session = await callEndpoint('createSession');
    refreshButton.disabled = false;
    setStatus('Session created. Opening Android companion app...');

    // The session ID is a correlation value, not an authorization credential.
    window.location.href = 'passauth://scan?session=' + encodeURIComponent(session.id);
  } catch (error) {
    setStatus(error.message);
  } finally {
    startButton.disabled = false;
  }
});

refreshButton.addEventListener('click', async () => {
  if (!session) return;
  try {
    const current = await callEndpoint('getSession', { id: session.id });
    setStatus('Session status: ' + current.status +
      (current.status === 'pending' ? '. Android result return is not implemented yet.' : ''));
  } catch (error) {
    setStatus(error.message);
  }
});
