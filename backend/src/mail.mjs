import { ensure, fail } from './errors.mjs';

// Matchora sends its own sign-in codes over SMTP, under its own name and with its own credential.
// The auth service's mail settings (templates, sender) are shared with other apps and are not used.
const ADDRESS = /^[^\s@<>()[\]\\,;:"]+@[^\s@<>()[\]\\,;:"]+$/;
export const mailConfigured = config => !!(config.mailHost && config.mailUser && config.mailPassword && ADDRESS.test(config.mailFrom ?? ''));

/** The sign-in code mail. Turkish first, then English, so it reads in every inbox without knowing the app language. */
export function otpEmail(config, to, code, minutes = 10) {
  const name = String(config.mailFromName || 'Matchora').replace(/[\r\n\x22<>]/g, '').slice(0, 60) || 'Matchora';
  const text = [
    `Matchora giriş kodun: ${code}`,
    `Kod ${minutes} dakika geçerli. Kodu kimseyle paylaşma. Bu isteği sen yapmadıysan bu e-postayı yok sayabilirsin.`,
    '',
    `Your Matchora sign-in code: ${code}`,
    `The code is valid for ${minutes} minutes. Do not share it with anyone. If you did not ask for it, you can ignore this email.`,
    ''
  ].join('\n');
  const html = `<div style="font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;max-width:440px;margin:0 auto;padding:24px;color:#0b1220">
<p style="font-size:16px;font-weight:700;margin:0 0 16px">Matchora</p>
<p style="font-size:15px;margin:0 0 8px">Giriş kodun · Your sign-in code</p>
<p style="font-size:32px;font-weight:700;letter-spacing:6px;margin:0 0 16px">${code}</p>
<p style="font-size:13px;color:#51607a;margin:0 0 8px">Kod ${minutes} dakika geçerli. Kodu kimseyle paylaşma. Bu isteği sen yapmadıysan bu e-postayı yok sayabilirsin.</p>
<p style="font-size:13px;color:#51607a;margin:0">The code is valid for ${minutes} minutes. Do not share it with anyone. If you did not ask for it, you can ignore this email.</p>
</div>`;
  return { from: { name, address: config.mailFrom }, to, subject: 'Matchora giriş kodun · Your sign-in code', text, html };
}

export async function sendOtpEmail(config, to, code, minutes = 10) {
  ensure(mailConfigured(config), 503, 'AUTH_NOT_CONFIGURED', 'Giriş servisi henüz bağlanmadı.');
  try {
    const { default: nodemailer } = await import('nodemailer');
    const port = Number(config.mailPort) || 465;
    // Port 465 is TLS from the first byte; any other port must upgrade to TLS before signing in.
    const transport = nodemailer.createTransport({
      host: config.mailHost, port, secure: port === 465, requireTLS: port !== 465,
      auth: { user: config.mailUser, pass: config.mailPassword },
      connectionTimeout: 10000, greetingTimeout: 10000, socketTimeout: 15000,
      disableFileAccess: true, disableUrlAccess: true
    });
    await transport.sendMail(otpEmail(config, to, code, minutes));
  } catch (error) {
    // Only the error and SMTP reply codes are logged; the reply text can repeat the address.
    console.error('[MAIL_ERROR]', String(error?.code ?? '').slice(0, 40), Number(error?.responseCode) || '');
    fail(503, 'EMAIL_NOT_SENT', 'Kod gönderilemedi. E-posta adresini kontrol edip tekrar dene.');
  }
}
