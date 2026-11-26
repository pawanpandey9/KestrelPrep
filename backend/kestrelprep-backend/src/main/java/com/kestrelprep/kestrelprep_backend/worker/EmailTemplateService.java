package com.kestrelprep.kestrelprep_backend.worker;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.kestrelprep.kestrelprep_backend.kafka.EmailNotificationEvent;

@Service
public class EmailTemplateService {

    public record RenderedEmail(String subject, String htmlContent, String plainTextContent) {}

    @Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm:ss z")
            .withZone(ZoneId.of("UTC"));

    public RenderedEmail render(EmailNotificationEvent event) {
        if (event == null || event.getType() == null) {
            throw new IllegalArgumentException("Cannot render template for null event or event without type.");
        }

        Map<String, String> payload = event.getPayload();
        String safeBaseUrl = HtmlUtils.htmlEscape(frontendUrl.replaceAll("/$", ""));

        return switch (event.getType()) {
            case SIGNUP_OTP -> renderSignupOtp(payload);
            case PASSWORD_RESET -> renderPasswordReset(payload, safeBaseUrl);
            case PASSWORD_CHANGED -> renderPasswordChanged(payload);
            case WELCOME -> renderWelcome(payload, safeBaseUrl);
            case INTERVIEW_RESULT -> renderInterviewResult(payload, safeBaseUrl);
        };
    }

    private RenderedEmail renderSignupOtp(Map<String, String> payload) {
        String rawOtp = payload != null ? payload.getOrDefault("otp", "") : "";
        String safeOtp = HtmlUtils.htmlEscape(rawOtp);

        String subject = "Your KestrelPrep Verification Code: " + safeOtp;

        String html = """
                <!DOCTYPE html>
                <html>
                <head><meta charset="utf-8"></head>
                <body style="margin:0;padding:24px;background-color:#0f172a;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#f8fafc;">
                  <div style="max-width:540px;margin:0 auto;background:#1e293b;border-radius:16px;padding:32px;border:1px solid #334155;">
                    <h2 style="margin:0 0 16px;color:#f8fafc;font-size:22px;">Confirm your email address</h2>
                    <p style="color:#94a3b8;font-size:15px;line-height:24px;margin:0 0 24px;">
                      Thank you for signing up for KestrelPrep. Use the one-time verification code below to verify your account:
                    </p>
                    <div style="background:#0f172a;border-radius:12px;padding:20px;text-align:center;letter-spacing:10px;font-size:32px;font-weight:700;color:#818cf8;border:1px solid #4338ca;margin-bottom:24px;">
                      %s
                    </div>
                    <p style="color:#94a3b8;font-size:14px;line-height:20px;margin:0 0 16px;">
                      ⏱ This code will expire in <strong>5 minutes</strong>.
                    </p>
                    <hr style="border:none;border-top:1px solid #334155;margin:24px 0;" />
                    <p style="color:#64748b;font-size:13px;line-height:18px;margin:0;">
                      Security notice: If you did not create a KestrelPrep account, please ignore this email. No changes will be made to your account.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(safeOtp);

        String text = """
                Confirm your email address for KestrelPrep

                Your verification code is: %s

                This code expires in 5 minutes.

                If you did not request this verification code, you can safely ignore this email.
                """.formatted(rawOtp);

        return new RenderedEmail(subject, html, text);
    }

    private RenderedEmail renderPasswordReset(Map<String, String> payload, String safeBaseUrl) {
        String rawToken = payload != null ? payload.getOrDefault("token", "") : "";
        String safeToken = HtmlUtils.htmlEscape(rawToken);
        String resetLink = safeBaseUrl + "/reset-password?token=" + safeToken;

        String subject = "Reset your KestrelPrep password";

        String html = """
                <!DOCTYPE html>
                <html>
                <head><meta charset="utf-8"></head>
                <body style="margin:0;padding:24px;background-color:#0f172a;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#f8fafc;">
                  <div style="max-width:540px;margin:0 auto;background:#1e293b;border-radius:16px;padding:32px;border:1px solid #334155;">
                    <h2 style="margin:0 0 16px;color:#f8fafc;font-size:22px;">Reset your password</h2>
                    <p style="color:#94a3b8;font-size:15px;line-height:24px;margin:0 0 24px;">
                      We received a request to reset the password for your KestrelPrep account. Click the button below to choose a new password:
                    </p>
                    <div style="text-align:center;margin:32px 0;">
                      <a href="%s" style="background:#4f46e5;color:#ffffff;text-decoration:none;padding:14px 28px;border-radius:10px;font-weight:600;font-size:15px;display:inline-block;">
                        Reset Password
                      </a>
                    </div>
                    <p style="color:#94a3b8;font-size:14px;line-height:20px;margin:0 0 16px;">
                      ⏱ This link will expire in <strong>15 minutes</strong> and can only be used once.
                    </p>
                    <p style="color:#64748b;font-size:12px;line-height:16px;word-break:break-all;margin:0 0 24px;">
                      Or copy and paste this link in your browser: %s
                    </p>
                    <hr style="border:none;border-top:1px solid #334155;margin:24px 0;" />
                    <p style="color:#64748b;font-size:13px;line-height:18px;margin:0;">
                      Security notice: If you did not request a password reset, you can safely ignore this email. Your password will remain unchanged.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(resetLink, resetLink);

        String text = """
                Reset your KestrelPrep password

                We received a request to reset the password for your KestrelPrep account.
                Open the link below to choose a new password:

                %s

                This link will expire in 15 minutes and can only be used once.

                If you did not request a password reset, please ignore this email.
                """.formatted(frontendUrl.replaceAll("/$", "") + "/reset-password?token=" + rawToken);

        return new RenderedEmail(subject, html, text);
    }

    private RenderedEmail renderPasswordChanged(Map<String, String> payload) {
        String timestamp = DATE_FORMATTER.format(Instant.now());
        String subject = "Security Notice: Your KestrelPrep password was changed";

        String html = """
                <!DOCTYPE html>
                <html>
                <head><meta charset="utf-8"></head>
                <body style="margin:0;padding:24px;background-color:#0f172a;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#f8fafc;">
                  <div style="max-width:540px;margin:0 auto;background:#1e293b;border-radius:16px;padding:32px;border:1px solid #334155;">
                    <h2 style="margin:0 0 16px;color:#f8fafc;font-size:22px;">Password Changed Successfully</h2>
                    <p style="color:#94a3b8;font-size:15px;line-height:24px;margin:0 0 16px;">
                      The password for your KestrelPrep account was updated on <strong>%s</strong>.
                    </p>
                    <p style="color:#94a3b8;font-size:15px;line-height:24px;margin:0 0 24px;">
                      All active login sessions and refresh tokens have been invalidated for your security.
                    </p>
                    <hr style="border:none;border-top:1px solid #334155;margin:24px 0;" />
                    <p style="color:#ef4444;font-size:13px;line-height:18px;margin:0;">
                      Security notice: If you did not perform this password change, please contact support or immediately reset your password.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(timestamp);

        String text = """
                Security Notice: Your KestrelPrep password was changed

                The password for your KestrelPrep account was updated on %s.
                All active login sessions have been invalidated.

                If you did not perform this password change, please immediately reset your password and contact support.
                """.formatted(timestamp);

        return new RenderedEmail(subject, html, text);
    }

    private RenderedEmail renderWelcome(Map<String, String> payload, String safeBaseUrl) {
        String rawName = payload != null ? payload.getOrDefault("name", "there") : "there";
        String safeName = HtmlUtils.htmlEscape(rawName);
        String subject = "Welcome to KestrelPrep!";

        String html = """
                <!DOCTYPE html>
                <html>
                <head><meta charset="utf-8"></head>
                <body style="margin:0;padding:24px;background-color:#0f172a;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#f8fafc;">
                  <div style="max-width:540px;margin:0 auto;background:#1e293b;border-radius:16px;padding:32px;border:1px solid #334155;">
                    <h2 style="margin:0 0 16px;color:#f8fafc;font-size:22px;">Welcome to KestrelPrep, %s!</h2>
                    <p style="color:#94a3b8;font-size:15px;line-height:24px;margin:0 0 24px;">
                      Your email has been verified. You're ready to practice real-world interview scenarios and ace your next opportunity.
                    </p>
                    <div style="text-align:center;margin:32px 0;">
                      <a href="%s/dashboard" style="background:#4f46e5;color:#ffffff;text-decoration:none;padding:14px 28px;border-radius:10px;font-weight:600;font-size:15px;display:inline-block;">
                        Start Preparing
                      </a>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(safeName, safeBaseUrl);

        String text = """
                Welcome to KestrelPrep, %s!

                Your email is verified. Visit %s/dashboard to begin your practice interviews.
                """.formatted(rawName, frontendUrl.replaceAll("/$", ""));

        return new RenderedEmail(subject, html, text);
    }

    private RenderedEmail renderInterviewResult(Map<String, String> payload, String safeBaseUrl) {
        String rawName  = payload != null ? payload.getOrDefault("name",  "there")    : "there";
        String rawRole  = payload != null ? payload.getOrDefault("role",  "Unknown Role") : "Unknown Role";
        String rawDiff  = payload != null ? payload.getOrDefault("difficulty", "")    : "";
        String rawType  = payload != null ? payload.getOrDefault("interviewType", "") : "";
        String rawScore = payload != null ? payload.getOrDefault("overallScore", "N/A") : "N/A";
        String rawDate  = payload != null ? payload.getOrDefault("date",  "")         : "";

        String safeName  = HtmlUtils.htmlEscape(rawName);
        String safeRole  = HtmlUtils.htmlEscape(rawRole);
        String safeDiff  = HtmlUtils.htmlEscape(rawDiff);
        String safeType  = HtmlUtils.htmlEscape(rawType);
        String safeScore = HtmlUtils.htmlEscape(rawScore);
        String safeDate  = HtmlUtils.htmlEscape(rawDate);

        double scoreVal = 0;
        try { scoreVal = Double.parseDouble(rawScore); } catch (NumberFormatException ignored) {}
        String scoreColor = scoreVal >= 7 ? "#22c55e" : (scoreVal >= 5 ? "#f59e0b" : "#ef4444");

        String subject = "Your KestrelPrep Interview Results — " + rawRole;

        String html = """
                <!DOCTYPE html>
                <html>
                <head><meta charset="utf-8"></head>
                <body style="margin:0;padding:24px;background-color:#0f172a;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#f8fafc;">
                  <div style="max-width:540px;margin:0 auto;background:#1e293b;border-radius:16px;padding:32px;border:1px solid #334155;">
                    <h2 style="margin:0 0 8px;color:#f8fafc;font-size:22px;">Interview Complete, %s!</h2>
                    <p style="color:#94a3b8;font-size:14px;margin:0 0 24px;">%s</p>
                    <div style="background:#0f172a;border-radius:12px;padding:20px;margin-bottom:24px;border:1px solid #334155;">
                      <div style="display:flex;justify-content:space-between;margin-bottom:12px;">
                        <span style="color:#94a3b8;font-size:14px;">Role</span>
                        <span style="color:#f8fafc;font-weight:600;font-size:14px;">%s</span>
                      </div>
                      <div style="display:flex;justify-content:space-between;margin-bottom:12px;">
                        <span style="color:#94a3b8;font-size:14px;">Difficulty</span>
                        <span style="color:#f8fafc;font-weight:600;font-size:14px;">%s</span>
                      </div>
                      <div style="display:flex;justify-content:space-between;margin-bottom:12px;">
                        <span style="color:#94a3b8;font-size:14px;">Type</span>
                        <span style="color:#f8fafc;font-weight:600;font-size:14px;">%s</span>
                      </div>
                      <div style="border-top:1px solid #334155;margin-top:12px;padding-top:16px;text-align:center;">
                        <p style="color:#94a3b8;font-size:13px;margin:0 0 8px;">Overall Score</p>
                        <p style="color:%s;font-size:40px;font-weight:800;margin:0;letter-spacing:-1px;">%s<span style="font-size:20px;color:#64748b;">/10</span></p>
                      </div>
                    </div>
                    <div style="text-align:center;margin:28px 0;">
                      <a href="%s/dashboard" style="background:#4f46e5;color:#ffffff;text-decoration:none;padding:14px 28px;border-radius:10px;font-weight:600;font-size:15px;display:inline-block;">
                        View Full Results
                      </a>
                    </div>
                    <hr style="border:none;border-top:1px solid #334155;margin:24px 0;" />
                    <p style="color:#64748b;font-size:13px;line-height:18px;margin:0;">
                      Keep practising — every interview makes you sharper. Visit your dashboard to review feedback and try again.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(safeName, safeDate, safeRole, safeDiff, safeType, scoreColor, safeScore, safeBaseUrl);

        String text = """
                Interview Complete, %s!

                Role        : %s
                Difficulty  : %s
                Type        : %s
                Overall Score: %s / 10
                Date        : %s

                Visit %s/dashboard to view your full results and feedback.

                Keep practising — every interview makes you sharper!
                """.formatted(rawName, rawRole, rawDiff, rawType, rawScore, rawDate,
                        frontendUrl.replaceAll("/$", ""));

        return new RenderedEmail(subject, html, text);
    }
}
