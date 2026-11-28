import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fetches public info about a Discord invite (server name, voice channel,
 * online/member counts) and writes it as status.json for the static site.
 *
 * Runs with no build step and no dependencies (Java 21+):
 *   java backend/StatusFetcher.java <invite-code> <output-file>
 */
public class StatusFetcher {

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: java StatusFetcher.java <invite-code> <output-file>");
            System.exit(2);
        }
        String code = args[0];
        Path out = Path.of(args[1]);

        Map<String, Object> invite = fetchInvite(code);
        String json = toJson(buildStatus(code, invite));

        if (out.getParent() != null) Files.createDirectories(out.getParent());
        Files.writeString(out, json + "\n");
        System.out.println("wrote " + out + ": " + json);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> fetchInvite(String code) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://discord.com/api/v10/invites/" + code + "?with_counts=true"))
                .header("User-Agent", "cup-invite-page (static site status job)")
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new IOException("Discord returned HTTP " + res.statusCode() + ": " + res.body());
        }
        return (Map<String, Object>) new JsonParser(res.body()).parse();
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> buildStatus(String code, Map<String, Object> invite) {
        Map<String, Object> guild = (Map<String, Object>) invite.getOrDefault("guild", Map.of());
        Map<String, Object> channel = (Map<String, Object>) invite.getOrDefault("channel", Map.of());

        Map<String, Object> s = new LinkedHashMap<>();
        s.put("inviteUrl", "https://discord.gg/" + code);
        s.put("server", guild.get("name"));
        Object guildId = guild.get("id"), icon = guild.get("icon");
        s.put("iconUrl", guildId != null && icon != null
                ? "https://cdn.discordapp.com/icons/" + guildId + "/" + icon + ".png?size=128"
                : null);
        s.put("channel", channel.get("name"));
        s.put("online", invite.get("approximate_presence_count"));
        s.put("members", invite.get("approximate_member_count"));
        s.put("inviteExpiresAt", invite.get("expires_at"));
        s.put("updatedAt", Instant.now().toString());
        return s;
    }

    // ---- tiny JSON writer -------------------------------------------------

    static String toJson(Object v) {
        if (v == null) return "null";
        // Discord counts parse as doubles; print whole numbers without ".0"
        if (v instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
        if (v instanceof Number) return v.toString();
        if (v instanceof Map<?, ?> m) {
            StringBuilder sb = new StringBuilder("{");
            for (var e : m.entrySet()) {
                if (sb.length() > 1) sb.append(',');
                sb.append(toJson(e.getKey().toString())).append(':').append(toJson(e.getValue()));
            }
            return sb.append('}').toString();
        }
        String s = v.toString();
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    // ---- tiny JSON parser (enough for Discord's API responses) ------------

    static final class JsonParser {
        private final String s;
        private int i;

        JsonParser(String s) { this.s = s; }

        Object parse() {
            Object v = value();
            ws();
            if (i != s.length()) throw err("trailing data");
            return v;
        }

        private Object value() {
            ws();
            if (i >= s.length()) throw err("unexpected end");
            char c = s.charAt(i);
            return switch (c) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; ws();
            if (peek('}')) { i++; return m; }
            while (true) {
                ws();
                String k = string();
                ws(); expect(':');
                m.put(k, value());
                ws();
                if (peek(',')) { i++; continue; }
                expect('}');
                return m;
            }
        }

        private List<Object> array() {
            List<Object> a = new ArrayList<>();
            i++; ws();
            if (peek(']')) { i++; return a; }
            while (true) {
                a.add(value());
                ws();
                if (peek(',')) { i++; continue; }
                expect(']');
                return a;
            }
        }

        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (i >= s.length()) throw err("unterminated string");
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                char e = s.charAt(i++);
                switch (e) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> { sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                    default -> sb.append(e); // \" \\ \/
                }
            }
        }

        private Object number() {
            int start = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (start == i) throw err("unexpected character '" + s.charAt(i) + "'");
            return Double.parseDouble(s.substring(start, i));
        }

        private Object literal(String word, Object v) {
            if (!s.startsWith(word, i)) throw err("expected " + word);
            i += word.length();
            return v;
        }

        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private boolean peek(char c) { return i < s.length() && s.charAt(i) == c; }
        private void expect(char c) { if (!peek(c)) throw err("expected '" + c + "'"); i++; }
        private IllegalStateException err(String msg) { return new IllegalStateException("JSON " + msg + " at " + i); }
    }
}
