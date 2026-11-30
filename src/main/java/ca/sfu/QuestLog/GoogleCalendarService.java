
package ca.sfu.QuestLog;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

// Epic 3: Google Calendar access over plain REST calls.
// Reads the student's events for the planner, and adds QuestLog task due dates to their calendar.
//
// Needs three environment variables (see docs/EPIC3-planner.md):
//   GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, GOOGLE_REDIRECT_URI
// Without them the planner shows clearly-labelled sample events so it can still be demoed.
@Service
public class GoogleCalendarService {

    // calendar.events = read AND write events. (calendar.readonly can't create events;
    // students connected under the old read-only scope must disconnect and reconnect once.)
    private static final String SCOPE = "https://www.googleapis.com/auth/calendar.events";

    private static final String EVENTS_URL =
            "https://www.googleapis.com/calendar/v3/calendars/primary/events";

    // Hidden tag on events QuestLog creates, so the planner doesn't show them twice
    // (once as a task, once as a Google event).
    private static final String QUESTLOG_TAG = "questlog";

    // Safety cap on paging through a student's QuestLog events (2500 per page).
    private static final int MAX_SYNC_PAGES = 10;
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final GoogleTokenRepository tokenRepository;
    private final RestClient http = RestClient.create();

    @Value("${GOOGLE_CLIENT_ID:}")
    private String clientId;

    @Value("${GOOGLE_CLIENT_SECRET:}")
    private String clientSecret;

    @Value("${GOOGLE_REDIRECT_URI:}")
    private String redirectUri;

    public GoogleCalendarService(GoogleTokenRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }

    public boolean isConfigured() {
        return !clientId.isBlank() && !clientSecret.isBlank() && !redirectUri.isBlank();
    }

    public boolean isConnected(String email) {
        return tokenRepository.findByStudentEmail(email).isPresent();
    }

    public String authUrl(String state) {
        return UriComponentsBuilder
                .fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", SCOPE)
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", state)
                .build()
                .encode()
                .toUriString();
    }

    // Called after Google redirects back with ?code=...
    public void handleCallback(String email, String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        Map<String, Object> res = tokenRequest(form);

        String accessToken = (String) res.get("access_token");
        String refreshToken = (String) res.get("refresh_token");
        Instant expiresAt = Instant.now().plusSeconds(((Number) res.get("expires_in")).longValue());

        GoogleToken token = tokenRepository.findByStudentEmail(email)
                .orElse(new GoogleToken(email, accessToken, refreshToken, expiresAt));
        token.update(accessToken, refreshToken, expiresAt);
        tokenRepository.save(token);
    }

    // Creates an event on the student's primary Google Calendar. Returns the Google event id.
    public String createEvent(String email, String title, Instant start, Instant end) {
        GoogleToken token = tokenRepository.findByStudentEmail(email)
                .orElseThrow(() -> new IllegalStateException("Google not connected"));
        String accessToken = freshAccessToken(token);

        Map<String, Object> body = Map.of(
                "summary", title,
                "description", "Created from QuestLog",
                "start", Map.of("dateTime", start.toString()),
                "end", Map.of("dateTime", end.toString()),
                "extendedProperties", Map.of("private", Map.of(QUESTLOG_TAG, "task")));

        Map<String, Object> res = http.post()
                .uri(EVENTS_URL)
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(MAP_TYPE);

        return res == null ? null : (String) res.get("id");
    }

    // Removes an event QuestLog created (e.g. when its task is deleted).
    // A 404/410 means it's already gone from Google, which is fine.
    public void deleteEvent(String email, String eventId) {
        GoogleToken token = tokenRepository.findByStudentEmail(email)
                .orElseThrow(() -> new IllegalStateException("Google not connected"));
        String accessToken = freshAccessToken(token);

        http.delete()
                .uri(EVENTS_URL + "/{id}", eventId)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .onStatus(s -> s.value() == 404 || s.value() == 410, (req, res) -> { })
                .toBodilessEntity();
    }

    // Ids of QuestLog-created events the student has deleted on Google Calendar.
    // Google keeps deleted events for a while with status "cancelled"; we only trust that
    // explicit signal (an event that's merely missing, e.g. after switching Google accounts,
    // is left alone so tasks aren't wiped by mistake).
    @SuppressWarnings("unchecked")
    public Set<String> deletedTaskEventIds(String email) {
        GoogleToken token = tokenRepository.findByStudentEmail(email)
                .orElseThrow(() -> new IllegalStateException("Google not connected"));
        String accessToken = freshAccessToken(token);

        Set<String> deleted = new HashSet<>();
        String pageToken = null;
        for (int page = 0; page < MAX_SYNC_PAGES; page++) {
            UriComponentsBuilder b = UriComponentsBuilder.fromUriString(EVENTS_URL)
                    .queryParam("privateExtendedProperty", "{tag}")
                    .queryParam("showDeleted", "true")
                    .queryParam("maxResults", "2500")
                    .queryParam("fields", "items(id,status),nextPageToken");
            if (pageToken != null) {
                b.queryParam("pageToken", "{pageToken}");
            }
            // Template variables are fully encoded, so the "=" in "questlog=task" becomes %3D.
            URI uri = b.encode()
                    .buildAndExpand(Map.of("tag", QUESTLOG_TAG + "=task",
                            "pageToken", pageToken == null ? "" : pageToken))
                    .toUri();

            Map<String, Object> res = http.get()
                    .uri(uri)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(MAP_TYPE);
            if (res == null) {
                break;
            }
            if (res.get("items") instanceof List<?> items) {
                for (Object o : items) {
                    Map<String, Object> e = (Map<String, Object>) o;
                    if ("cancelled".equals(e.get("status")) && e.get("id") instanceof String id) {
                        deleted.add(id);
                    }
                }
            }
            pageToken = (String) res.get("nextPageToken");
            if (pageToken == null) {
                break;
            }
        }
        return deleted;
    }

    public void disconnect(String email) {
        tokenRepository.findByStudentEmail(email).ifPresent(tokenRepository::delete);
    }

    // Real events if the student connected Google, otherwise sample events.
    public List<CalendarItem> events(String email, Instant from, Instant to, ZoneId zone) {
        var token = tokenRepository.findByStudentEmail(email);
        if (token.isEmpty()) {
            return sampleEvents(from, zone);
        }
        return fetchGoogleEvents(token.get(), from, to, zone);
    }

    @SuppressWarnings("unchecked")
    private List<CalendarItem> fetchGoogleEvents(GoogleToken token, Instant from, Instant to, ZoneId zone) {
        String accessToken = freshAccessToken(token);

        URI uri = URI.create(UriComponentsBuilder
                .fromUriString(EVENTS_URL)
                .queryParam("singleEvents", "true")
                .queryParam("orderBy", "startTime")
                .queryParam("maxResults", "100")
                .queryParam("timeMin", from.toString())
                .queryParam("timeMax", to.toString())
                .build()
                .encode()
                .toUriString());

        Map<String, Object> res = http.get()
                .uri(uri)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(MAP_TYPE);

        List<CalendarItem> items = new ArrayList<>();
        if (res == null || !(res.get("items") instanceof List<?> raw)) {
            return items;
        }

        for (Object o : raw) {
            Map<String, Object> e = (Map<String, Object>) o;
            if (createdByQuestLog(e)) {
                continue; // already shown on the planner as a task
            }
            Map<String, Object> start = (Map<String, Object>) e.get("start");
            Map<String, Object> end = (Map<String, Object>) e.get("end");
            if (start == null || end == null) {
                continue;
            }
            boolean allDay = start.get("date") != null;
            String title = e.get("summary") != null ? (String) e.get("summary") : "(no title)";
            items.add(new CalendarItem(title,
                    parseGoogleTime(start, zone), parseGoogleTime(end, zone), allDay, "google"));
        }
        return items;
    }

    private boolean createdByQuestLog(Map<String, Object> event) {
        if (event.get("extendedProperties") instanceof Map<?, ?> ext
                && ext.get("private") instanceof Map<?, ?> priv) {
            return priv.containsKey(QUESTLOG_TAG);
        }
        return false;
    }

    private Instant parseGoogleTime(Map<String, Object> t, ZoneId zone) {
        if (t.get("dateTime") != null) {
            return OffsetDateTime.parse((String) t.get("dateTime")).toInstant();
        }
        return LocalDate.parse((String) t.get("date")).atStartOfDay(zone).toInstant();
    }

    private String freshAccessToken(GoogleToken token) {
        if (token.getExpiresAt().minusSeconds(60).isAfter(Instant.now())) {
            return token.getAccessToken();
        }
        if (token.getRefreshToken() == null) {
            throw new IllegalStateException("Google session expired. Please reconnect.");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("refresh_token", token.getRefreshToken());
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("grant_type", "refresh_token");

        Map<String, Object> res = tokenRequest(form);
        token.update((String) res.get("access_token"), null,
                Instant.now().plusSeconds(((Number) res.get("expires_in")).longValue()));
        tokenRepository.save(token);
        return token.getAccessToken();
    }

    private Map<String, Object> tokenRequest(MultiValueMap<String, String> form) {
        return http.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(MAP_TYPE);
    }

    // Demo events shown when Google is not connected.
    List<CalendarItem> sampleEvents(Instant now, ZoneId zone) {
        return List.of(
                sample("Lecture (sample)", now, zone, 1, 10, 2),
                sample("Club meeting (sample)", now, zone, 2, 17, 1),
                sample("Work shift (sample)", now, zone, 3, 13, 4),
                sample("Lab (sample)", now, zone, 5, 14, 2));
    }

    private CalendarItem sample(String title, Instant now, ZoneId zone,
                                int dayOffset, int hour, int lengthHours) {
        ZonedDateTime start = now.atZone(zone).toLocalDate().plusDays(dayOffset)
                .atTime(hour, 0).atZone(zone);
        return new CalendarItem(title, start.toInstant(),
                start.plusHours(lengthHours).toInstant(), false, "sample");
    }
}
