package com.jobassistant.service;

import org.springframework.web.util.HtmlUtils;

/** Renders the existing queued account text without changing its encrypted storage format. */
final class AccountEmailTemplate {
    private AccountEmailTemplate() {}

    static String render(String deliveryKey, String subject, String plainText, String origin) {
        boolean accountAction = deliveryKey.startsWith("account:");
        boolean signIn = deliveryKey.startsWith("sign-in:");
        if (!accountAction && !signIn) return null;

        String accountPath = origin + "/#account/";
        var content = new StringBuilder();
        boolean hasButton = false;
        for (String paragraph : plainText.split("\\R\\R")) {
            String route = paragraph.startsWith(accountPath) ? paragraph.substring(accountPath.length()) : "";
            String label = null;
            if (accountAction && route.matches("reset-password/[A-Za-z0-9_-]{43}")) label = "Reset password";
            if (accountAction && route.matches("verify-email/[A-Za-z0-9_-]{43}")) label = "Verify email address";
            if (signIn && route.equals("forgot")) label = "Reset password";

            if (label == null) {
                content.append("<p style=\"margin:0 0 18px;font-size:16px;line-height:25px;color:#3d4b63\">")
                    .append(HtmlUtils.htmlEscape(paragraph)).append("</p>");
                continue;
            }
            if (hasButton) return null;
            hasButton = true;
            content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 24px">
                  <tr><td bgcolor="#3152d8" style="border-radius:8px">
                    <a href="%s" style="display:inline-block;padding:13px 22px;font-size:16px;line-height:22px;font-weight:700;color:#ffffff;text-decoration:none;border-radius:8px">%s</a>
                  </td></tr>
                </table>
                """.formatted(HtmlUtils.htmlEscape(paragraph), label));
        }
        if (!hasButton) return null;

        return """
            <!doctype html>
            <html lang="en">
              <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>%s</title>
              </head>
              <body style="margin:0;background:#f7f9fc;font-family:Arial,sans-serif;color:#171c29">
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" bgcolor="#f7f9fc">
                  <tr><td align="center" style="padding:28px 16px">
                    <!--[if mso]><table role="presentation" width="560" align="center"><tr><td><![endif]-->
                    <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" bgcolor="#ffffff"
                           style="max-width:560px;border:1px solid #e3e8f0;border-radius:14px">
                      <tr><td style="padding:24px 28px;border-bottom:1px solid #e3e8f0">
                        <div style="font-size:20px;line-height:26px;font-weight:700;color:#171c29">Pathwise</div>
                      </td></tr>
                      <tr><td style="padding:28px 28px 12px">
                        <h1 style="margin:0 0 14px;font-size:26px;line-height:33px;color:#171c29">%s</h1>
                        %s
                      </td></tr>
                    </table>
                    <!--[if mso]></td></tr></table><![endif]-->
                  </td></tr>
                </table>
              </body>
            </html>
            """.formatted(HtmlUtils.htmlEscape(subject), HtmlUtils.htmlEscape(subject), content);
    }
}
