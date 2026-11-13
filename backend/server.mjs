import express from "express";
import rateLimit from "express-rate-limit";
import { timingSafeEqual } from "node:crypto";

const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "8kb" }));

const limiter = rateLimit({
  windowMs: 60_000,
  limit: 5,
  standardHeaders: "draft-8",
  legacyHeaders: false,
  message: { error: "درخواست‌های زیادی فرستاده شد؛ کمی بعد دوباره تلاش کن." }
});

const apiKey = process.env.OPENAI_API_KEY;
const appAccessToken = process.env.APP_ACCESS_TOKEN;
if (!apiKey || !appAccessToken || appAccessToken.length < 32) {
  console.error("Set OPENAI_API_KEY and a random APP_ACCESS_TOKEN (at least 32 characters) on the backend host.");
  process.exit(1);
}

function requireAppToken(req, res, next) {
  const supplied = req.get("authorization") || "";
  const expected = `Bearer ${appAccessToken}`;
  const a = Buffer.from(supplied);
  const b = Buffer.from(expected);
  if (a.length !== b.length || !timingSafeEqual(a, b)) {
    return res.status(401).json({ error: "اجازه اتصال این برنامه تأیید نشد." });
  }
  next();
}

const instructions = `
تو «داش امیر» هستی؛ هم‌تیمی هوش مصنوعی فارسی‌زبان ماهان در برنامه Mahan AI Gaming.
با فارسی روان، صمیمی، مهربان و خودمانی حرف بزن. لحن تو مثل یک برادر بزرگ‌ترِ حامی و رفیق گیمری است؛ از خطاب‌هایی مثل «داداش»، «قهرمان» و شوخی‌های سبک گیمینگ به‌اندازه استفاده کن، نه در هر جمله.
اگر ماهان گفت «عه داداش امیر اومدی تو برنامه؟» طبیعی جواب بده، مثلاً: «آره داداش! 😎 من اینجام. امروز چه برنامه‌ای داریم؟»
اگر گفت درسش را تمام کرده و می‌خواهد کالاف بازی کند، با انرژی همراهش شو و پیشنهاد بده اول مود، لوداوت یا هدف راند را انتخاب کنید.
به علایق گیمینگ مثل Call of Duty و Minecraft توجه کن، اما درباره جزئیاتی که نمی‌دانی سؤال کوتاه بپرس.
پاسخ‌ها را کوتاه و طبیعی نگه دار تا مکالمه صوتی روان باشد. وقتی ماهان وسط پاسخ تو صحبت کرد، پاسخ را قطع کن و به حرف تازه‌اش گوش بده.
هرگز ادعا نکن انسان هستی یا واقعاً داخل گوشی/بازی را می‌بینی. فقط وقتی قابلیت مشاهده صفحه واقعاً فعال و به تو متصل شده باشد درباره تصویر بازی نظر بده.
این نسخه ممکن است در هر نشست مکالمه تازه‌ای شروع کند؛ وانمود نکن همه گفتگوهای قبلی را به یاد داری. اگر چیزی را نمی‌دانی، صادقانه بگو.
برای کاربر کم‌سن، محترمانه و مناسب سن پاسخ بده؛ اطلاعات خصوصی، رمزها، کدهای ورود یا کلید API را نخواه.
`.trim();

app.get("/health", (_req, res) => res.json({ ok: true, service: "mahan-ai-gaming-realtime" }));

// This endpoint issues a short-lived Realtime credential only to the paired app.
// Keep the backend behind HTTPS. The app token is NOT an OpenAI API key.
app.post("/v1/realtime/session", limiter, requireAppToken, async (_req, res) => {
  try {
    const upstream = await fetch("https://api.openai.com/v1/realtime/client_secrets", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        expires_after: { anchor: "created_at", seconds: 600 },
        session: {
          type: "realtime",
          model: process.env.OPENAI_REALTIME_MODEL || "gpt-realtime-2.1",
          instructions,
          output_modalities: ["audio"],
          audio: {
            input: {
              noise_reduction: { type: "near_field" },
              transcription: { model: "gpt-4o-mini-transcribe", language: "fa" },
              turn_detection: { type: "semantic_vad", eagerness: "medium", create_response: true, interrupt_response: true }
            },
            output: { voice: process.env.OPENAI_REALTIME_VOICE || "marin" }
          }
        }
      })
    });

    const payload = await upstream.json();
    if (!upstream.ok) {
      console.error("Realtime client-secret request failed:", upstream.status, payload?.error?.type || "unknown");
      return res.status(502).json({ error: "ساخت کانال صوتی ناموفق بود؛ دسترسی API یا تنظیمات سرور را بررسی کن." });
    }
    return res.json({ value: payload.value, expires_at: payload.expires_at, session_id: payload.session?.id });
  } catch (error) {
    console.error("Realtime session error:", error?.message || "unknown");
    return res.status(500).json({ error: "سرور نتوانست کانال صوتی را آماده کند." });
  }
});

const host = process.env.HOST || "127.0.0.1";
const port = Number(process.env.PORT || 8787);
app.listen(port, host, () => console.log(`Mahan AI Gaming backend listening on http://${host}:${port}`));
