package ca.sfu.QuestLog;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

// Sends email through Resend (https://resend.com) over its REST API.
//
// Environment variables:
//   RESEND_API_KEY  - required; without it no email is sent.
//   RESEND_FROM     - sender, e.g. "QuestLog <reminders@yourdomain.com>".
//                     The default onboarding@resend.dev only delivers to the
//                     email address that owns the Resend account.
@Service
public class ResendEmailService {

    private static final String SEND_URL = "https://api.resend.com/emails";

    private final RestClient http = RestClient.create();

    @Value("${RESEND_API_KEY:}")
    private String apiKey;

    @Value("${RESEND_FROM:QuestLog <onboarding@resend.dev>}")
    private String from;

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    // Sends a plain-text email. Throws if Resend rejects it.
    public void send(String to, String subject, String text) {
        http.post()
                .uri(SEND_URL)
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "from", from,
                        "to", List.of(to),
                        "subject", subject,
                        "text", text))
                .retrieve()
                .toBodilessEntity();
    }
}
