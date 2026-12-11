import { randomBytes } from 'node:crypto';
import { ensure, ApiError } from './errors.mjs';
import { feeSchedule } from './fees.mjs';
function parseJsonMap(raw, key) {
  if (!raw) return {};
  let parsed;
  try { parsed = JSON.parse(raw); } catch { throw new ApiError(500, 'INVALID_CONFIGURATION', `${key} geçerli bir JSON nesnesi değil.`); }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) throw new ApiError(500, 'INVALID_CONFIGURATION', `${key} JSON nesnesi olmalı.`);
  return parsed;
}
export function configFromEnv(env = globalThis.process?.env ?? globalThis.Deno?.env?.toObject?.() ?? {}) {
  const production = env.MATCHORA_ENV === 'production';
  const config = {
    production, host: env.HOST ?? '127.0.0.1', port: Number(env.PORT ?? 8787),
    databaseUrl: env.DATABASE_URL, databasePath: env.SQLITE_PATH ?? './var/matchora.sqlite',
    supabaseUrl: env.MATCHORA_SUPABASE_URL || env.SUPABASE_URL,
    storageServiceKey: env.MATCHORA_SUPABASE_SERVICE_ROLE_KEY || env.SUPABASE_SERVICE_ROLE_KEY,
    storageBucket: env.MATCHORA_SUPABASE_STORAGE_BUCKET || env.SUPABASE_STORAGE_BUCKET || 'matchora-private',
    storagePath: env.STORAGE_PATH ?? './var/uploads', publicUrl: env.PUBLIC_API_URL,
    userInfoUrl: env.AUTH_USERINFO_URL, authPublicKey: env.AUTH_PUBLIC_KEY,
    // E-mail sign-in stays off until Matchora's own SMTP sender below is set up.
    emailSignIn: env.EMAIL_SIGN_IN_ENABLED === 'true',
    // X sign-in stays off until the X provider is connected in the sign-in service (Supabase Auth).
    xSignIn: env.X_SIGN_IN_ENABLED === 'true',
    mailHost: env.MAIL_SMTP_HOST, mailPort: env.MAIL_SMTP_PORT, mailUser: env.MAIL_SMTP_USER, mailPassword: env.MAIL_SMTP_PASSWORD,
    mailFrom: env.MAIL_FROM || env.MAIL_SMTP_USER, mailFromName: env.MAIL_FROM_NAME || 'Matchora',
    // Store review sign-in: one address with a fixed six-digit code, for reviewers who cannot receive mail. Off unless both are set.
    reviewEmail: (env.REVIEW_SIGN_IN_EMAIL ?? '').trim().toLowerCase(), reviewCode: (env.REVIEW_SIGN_IN_CODE ?? '').trim(),
    authAdminKey: env.MATCHORA_SUPABASE_AUTH_ADMIN_KEY || env.SUPABASE_AUTH_ADMIN_KEY || env.MATCHORA_SUPABASE_SERVICE_ROLE_KEY || env.SUPABASE_SERVICE_ROLE_KEY,
    twilioAccountSid:env.TWILIO_ACCOUNT_SID,twilioAuthToken:env.TWILIO_AUTH_TOKEN,twilioFrom:env.TWILIO_FROM,twilioMessagingServiceSid:env.TWILIO_MESSAGING_SERVICE_SID,
    smsUrl: env.SMS_GATEWAY_URL, smsToken: env.SMS_GATEWAY_TOKEN,
    pushUrl: env.PUSH_GATEWAY_URL, pushToken: env.PUSH_GATEWAY_TOKEN,
    apnsKeyId:env.APNS_KEY_ID,apnsTeamId:env.APNS_TEAM_ID,apnsPrivateKey:env.APNS_PRIVATE_KEY,apnsBundleId:env.APNS_BUNDLE_ID,apnsSandbox:env.APNS_SANDBOX==='true',
    fcmProjectId:env.FCM_PROJECT_ID,fcmClientEmail:env.FCM_CLIENT_EMAIL,fcmPrivateKey:env.FCM_PRIVATE_KEY,
    secret: env.CHECKIN_SECRET ?? (production ? '' : randomBytes(32).toString('hex')),
    billingSecret: env.BILLING_WEBHOOK_SECRET,
    // App Review and TestFlight buy in the store sandbox. Off by default so sandbox purchases never mint tokens in
    // production; switch on only while a build is in review.
    allowSandboxPurchases: env.STORE_ALLOW_SANDBOX === 'true',
    revenueCatAppleKey:env.REVENUECAT_APPLE_PUBLIC_KEY,revenueCatGoogleKey:env.REVENUECAT_GOOGLE_PUBLIC_KEY,revenueCatSecretKey:env.REVENUECAT_SECRET_KEY,
    revenueCatAppleProducts:parseJsonMap(env.REVENUECAT_APPLE_PRODUCT_IDS,'REVENUECAT_APPLE_PRODUCT_IDS'),
    revenueCatGoogleProducts:parseJsonMap(env.REVENUECAT_GOOGLE_PRODUCT_IDS,'REVENUECAT_GOOGLE_PRODUCT_IDS'),
    revenueCatAuthorization: env.REVENUECAT_WEBHOOK_AUTHORIZATION,
    revenueCatProducts: parseJsonMap(env.REVENUECAT_PRODUCT_MAP,'REVENUECAT_PRODUCT_MAP'),
    // Tokens credited once when an athlete creates their passport.
    welcomeTokens: /^\d{1,5}$/.test(env.WELCOME_TOKENS ?? '') ? Number(env.WELCOME_TOKENS) : 200,
    fees: feeSchedule(env.TOKEN_FEES),
    devAuth: !production && env.DEV_AUTH_ENABLED === 'true',
    admins: new Set((env.ADMIN_SUBJECTS ?? '').split(',').map(s => s.trim()).filter(Boolean)),
    corsOrigins: new Set((env.CORS_ORIGINS ?? '').split(',').map(s => s.trim()).filter(Boolean)),
    privacyUrl: env.PRIVACY_URL, termsUrl: env.TERMS_URL, supportEmail: env.SUPPORT_EMAIL,
    termsIosUrl: env.TERMS_IOS_URL, termsAndroidUrl: env.TERMS_ANDROID_URL,
    privacyVersion: env.PRIVACY_VERSION, termsVersion: env.TERMS_VERSION,
    guidelinesUrl: env.COMMUNITY_GUIDELINES_URL, deletionUrl: env.ACCOUNT_DELETION_URL,
    deletionDelay: Number(env.DELETION_DELAY_MS ?? 7 * 86400000)
  };
  ensure(Number.isInteger(config.port) && config.port > 0 && config.port <= 65535);
  ensure(Number.isSafeInteger(config.deletionDelay)&&config.deletionDelay>=0&&config.deletionDelay<=30*86400000,503,'INVALID_CONFIGURATION','Hesap silme bekleme süresi geçersiz.');
  if (production) {
    for (const [name, value] of Object.entries({ DATABASE_URL: config.databaseUrl, AUTH_USERINFO_URL: config.userInfoUrl,
      CHECKIN_SECRET: config.secret?.length >= 32, BILLING_WEBHOOK_SECRET: config.billingSecret?.length >= 32,
      PUBLIC_API_URL: config.publicUrl, PRIVACY_URL: config.privacyUrl, TERMS_URL: config.termsUrl, PRIVACY_VERSION: config.privacyVersion, TERMS_VERSION: config.termsVersion, SUPPORT_EMAIL: config.supportEmail })) {
      ensure(value, 503, 'CONFIGURATION_REQUIRED', `${name} yapılandırılmalı.`);
    }
    ensure(/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(config.supportEmail),503,'INVALID_CONFIGURATION','Destek e-posta adresi geçersiz.');
    for (const value of [config.supabaseUrl, config.userInfoUrl, config.publicUrl, config.privacyUrl, config.termsUrl, config.guidelinesUrl,config.deletionUrl,config.smsUrl, config.pushUrl].filter(Boolean)) {
      const endpoint=new URL(value);
      ensure(endpoint.protocol==='https:'&&!endpoint.username&&!endpoint.password&&!['localhost','127.0.0.1','[::1]','10.0.2.2'].includes(endpoint.hostname),503,'HTTPS_REQUIRED','Üretim servisleri kimlik bilgisi içermeyen genel HTTPS adresleri kullanmalı.');
    }
  }
  return config;
}
