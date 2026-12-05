package example;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;

public final class AvatarPipeline {
    private static final String BASE_URL = "https://api.infrai.cc/v1";
    private final String key;
    private final HttpClient http = HttpClient.newHttpClient();

    public AvatarPipeline(String key) { this.key = key; }

    public String process(String userId, Path photo) throws Exception {
        String uploaded = post("/image/upload", "{\"file\":\"" + b64(photo) + "\",\"filename\":\"" + photo.getFileName() + "\"}");
        String cropped = post("/image/smart_crop", "{\"image\":{\"base64\":\"" + imageBase64(uploaded) + "\"},\"aspect\":\"1:1\"}");
        String resized = post("/image/resize", "{\"image\":{\"base64\":\"" + imageBase64(cropped) + "\"},\"width\":256,\"height\":256,\"fit\":\"cover\",\"enlarge\":false,\"format\":\"webp\",\"store\":true}");
        String result = imageUrl(resized);
        call("PATCH", "/auth/user/update/" + userId, "{\"user_id\":\"" + userId + "\",\"metadata\":{\"avatar\":\"" + result + "\"}}");
        return result;
    }

    private String post(String path, String body) throws Exception { return call("POST", path, body); }

    private String call(String method, String path, String body) throws Exception {
        for (int attempt = 0; attempt < 4; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + path))
                    .timeout(Duration.ofSeconds(30)).header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            String envelope = response.body();
            if (response.statusCode() == 429 && attempt < 3) {
                long wait = response.headers().firstValue("Retry-After").map(AvatarPipeline::retryMillis).orElse(500L << attempt);
                Thread.sleep(wait);
                continue;
            }
            if (!envelope.contains("\"ok\":true")) throw new InfraiException(error(envelope));
            if (response.statusCode() >= 500) throw new IOException("remote service status " + response.statusCode());
            return envelope;
        }
        throw new IOException("request retry budget exhausted");
    }

    private static String b64(Path path) throws IOException { return Base64.getEncoder().encodeToString(Files.readAllBytes(path)); }
    private static String imageId(String json) { int data = json.indexOf("\"data\""); return value(json, "image_id", data < 0 ? 0 : data); }
    private static String imageUrl(String json) { int data = json.indexOf("\"data\""); return value(json, "url", data < 0 ? 0 : data); }
    private static String imageBase64(String json) { return imageUrl(json).substring(imageUrl(json).indexOf(',') + 1); }
    private static String value(String json, String field, int start) { int p = json.indexOf("\"" + field + "\"", start); int c = json.indexOf(':', p); int a = json.indexOf('"', c + 1) + 1; return json.substring(a, json.indexOf('"', a)); }
    private static String error(String json) { int p = json.indexOf("\"error\""); return p < 0 ? "request rejected" : json.substring(p); }
    private static long retryMillis(String value) { try { return Math.max(100L, Long.parseLong(value) * 1000L); } catch (NumberFormatException ignored) { return 500L; } }
    private static final class InfraiException extends Exception { InfraiException(String message) { super(message); } }

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("usage: AvatarPipeline user-id work-order-id dispatch-status photo");
        String key = System.getenv("INFRAI_API_KEY");
        if (key == null || key.isBlank()) throw new IllegalStateException("INFRAI_API_KEY is required");
        WorkOrder order = new WorkOrder(args[1], args[0], args[2], "avatar review pending");
        String image = new AvatarPipeline(key).process(order.technicianId(), Path.of(args[3]));
        System.out.println("work order " + order.id() + " avatar processed: " + image + "; follow-up=" + order.followUp());
    }
}
