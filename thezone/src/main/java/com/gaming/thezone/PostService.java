package com.gaming.thezone;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final PostLikeRepository postLikeRepository;
    private final JdbcTemplate jdbcTemplate;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${openai.api.key:}")
    private String openAiApiKey;
    private final Map<String, Long> lastUserPostTime = new ConcurrentHashMap<>();
    private final Map<String, Long> recentDuplicatePosts = new ConcurrentHashMap<>();

    private static final List<String> BANNED_WORDS = List.of(
        "nigger", "niggers", "nigga", "niggas",
        "faggot", "faggots", "fag", "fags",
        "dyke", "dykes", "tranny", "trannies",
        "retard", "retards", "retarded",
        "chink", "chinks", "gook", "gooks", "spic", "spics",
        "wetback", "wetbacks", "beaner", "beaners",
        "kike", "kikes", "yid", "yids",
        "coon", "coons", "jigaboo", "porchmonkey",
        "raghead", "towelhead", "sandnigger", "paki", "pakis",
        "cracker", "honky", "zipperhead", "squaw",
        "nazi", "heil hitler", "white power", "kkk",
        "fuck", "fucker", "fuckers", "fucking", "fucked", "motherfucker", "motherfucking",
        "shit", "shitty", "bullshit", "dipshit", "shithead",
        "bitch", "bitches", "bitching", "son of a bitch",
        "cunt", "cunts",
        "asshole", "assholes", "dumbass", "jackass",
        "bastard", "bastards",
        "dick", "dicks", "dickhead",
        "cock", "cocks", "cocksucker",
        "pussy", "pussies",
        "whore", "whores", "slut", "sluts", "skank",
        "twat", "wanker", "prick", "douchebag",
        "porn", "porno", "pornography", "hentai", "nsfw",
        "blowjob", "handjob", "cumshot", "jizz", "dildo",
        "rape", "rapist", "pedophile", "pedo",
        "kys", "kill yourself", "go die"
    );

    public PostService(PostRepository postRepository,
                       PostLikeRepository postLikeRepository,
                       JdbcTemplate jdbcTemplate) {
        this.postRepository = postRepository;
        this.postLikeRepository = postLikeRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void shrinkOversizedDatabaseImages() {
        try {
            jdbcTemplate.update("UPDATE post SET image_url = NULL WHERE image_url IS NOT NULL AND LENGTH(image_url) > 1500000");
            jdbcTemplate.update("UPDATE post SET author_profile_picture_url = NULL WHERE author_profile_picture_url IS NOT NULL AND LENGTH(author_profile_picture_url) > 500000");

            List<Long> largePostImgIds = jdbcTemplate.queryForList(
                "SELECT id FROM post WHERE image_url IS NOT NULL AND LENGTH(image_url) > 150000",
                Long.class
            );
            for (Long id : largePostImgIds) {
                try {
                    String dataUrl = jdbcTemplate.queryForObject(
                        "SELECT image_url FROM post WHERE id = ?",
                        String.class,
                        id
                    );
                    String shrunk = shrinkBase64DataUrl(dataUrl, 800);
                    jdbcTemplate.update("UPDATE post SET image_url = ? WHERE id = ?", shrunk, id);
                } catch (Throwable t) {
                    jdbcTemplate.update("UPDATE post SET image_url = NULL WHERE id = ?", id);
                }
            }

            List<Long> largePostPfpIds = jdbcTemplate.queryForList(
                "SELECT id FROM post WHERE author_profile_picture_url IS NOT NULL AND LENGTH(author_profile_picture_url) > 50000",
                Long.class
            );
            for (Long id : largePostPfpIds) {
                try {
                    String dataUrl = jdbcTemplate.queryForObject(
                        "SELECT author_profile_picture_url FROM post WHERE id = ?",
                        String.class,
                        id
                    );
                    String shrunk = shrinkBase64DataUrl(dataUrl, 150);
                    jdbcTemplate.update("UPDATE post SET author_profile_picture_url = ? WHERE id = ?", shrunk, id);
                } catch (Throwable t) {
                    jdbcTemplate.update("UPDATE post SET author_profile_picture_url = NULL WHERE id = ?", id);
                }
            }
        } catch (Throwable t) {
            System.err.println("Post image cleanup notice: " + t.getMessage());
        }

        for (String table : List.of("users", "app_user")) {
            try {
                jdbcTemplate.update("UPDATE " + table + " SET profile_picture_url = NULL WHERE profile_picture_url IS NOT NULL AND LENGTH(profile_picture_url) > 500000");
                List<Long> largeUserPfpIds = jdbcTemplate.queryForList(
                    "SELECT id FROM " + table + " WHERE profile_picture_url IS NOT NULL AND LENGTH(profile_picture_url) > 50000",
                    Long.class
                );
                for (Long id : largeUserPfpIds) {
                    try {
                        String dataUrl = jdbcTemplate.queryForObject(
                            "SELECT profile_picture_url FROM " + table + " WHERE id = ?",
                            String.class,
                            id
                        );
                        String shrunk = shrinkBase64DataUrl(dataUrl, 150);
                        jdbcTemplate.update("UPDATE " + table + " SET profile_picture_url = ? WHERE id = ?", shrunk, id);
                    } catch (Throwable t) {
                        jdbcTemplate.update("UPDATE " + table + " SET profile_picture_url = NULL WHERE id = ?", id);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private String shrinkBase64DataUrl(String dataUrl, int maxDimension) {
        if (dataUrl == null || !dataUrl.contains(",")) {
            return null;
        }
        try {
            String base64Part = dataUrl.substring(dataUrl.indexOf(',') + 1);
            byte[] rawBytes = Base64.getDecoder().decode(base64Part);
            byte[] compressed = compressImageBytes(rawBytes, maxDimension);
            if (compressed == null) {
                return null;
            }
            return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(compressed);
        } catch (Throwable t) {
            return null;
        }
    }

    private byte[] compressImageBytes(byte[] rawBytes, int maxDimension) {
        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(rawBytes));
            if (original == null) {
                return null;
            }

            int width = original.getWidth();
            int height = original.getHeight();
            if (width > maxDimension || height > maxDimension) {
                double scale = (double) maxDimension / Math.max(width, height);
                width = Math.max(1, (int) (width * scale));
                height = Math.max(1, (int) (height * scale));
            }

            BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = resized.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(original, 0, 0, width, height, null);
            g.dispose();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(resized, "jpg", out);
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    public boolean containsBannedContent(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }

        // Layer 1: Fast local normalizer (accents, leetspeak, repeated letters, spaced-out tokens)
        String lowerText = stripAccents(text).toLowerCase();
        String normalizedText = normalizeLeetspeak(lowerText);
        String collapsedSingle = normalizedText.replaceAll("(.)\\1+", "$1");
        String collapsedDouble = normalizedText.replaceAll("(.)\\1{2,}", "$1$1");

        String alphaNumericOnly = normalizedText.replaceAll("[^a-z0-9\\s]", " ").trim();
        String[] rawTokens = alphaNumericOnly.isEmpty() ? new String[0] : alphaNumericOnly.split("\\s+");

        List<String> tokens = new ArrayList<>();
        List<String> collapsedTokens = new ArrayList<>();
        for (String token : rawTokens) {
            if (!token.isEmpty()) {
                tokens.add(token);
                // Collapse repeated letters inside each token so "ss. h. ! t" -> ["s", "h", "i", "t"]
                collapsedTokens.add(token.replaceAll("(.)\\1+", "$1"));
            }
        }

        for (String word : BANNED_WORDS) {
            Pattern pattern = Pattern.compile("(?i)\\b" + Pattern.quote(word) + "\\b");
            if (pattern.matcher(lowerText).find()
                    || pattern.matcher(normalizedText).find()
                    || pattern.matcher(collapsedSingle).find()
                    || pattern.matcher(collapsedDouble).find()) {
                return true;
            }

            String compactWord = word.replaceAll("\\s+", "");
            String collapsedWord = compactWord.replaceAll("(.)\\1+", "$1");
            if (compactWord.length() >= 3) {
                if (isSplitAcrossTokens(tokens, compactWord)
                        || isSplitAcrossTokens(collapsedTokens, collapsedWord)) {
                    return true;
                }
            }
        }

        // Layer 2: AI contextual moderation via OpenAI omni-moderation-latest
        return isTextFlaggedByOpenAi(text);
    }

    private boolean isTextFlaggedByOpenAi(String text) {
        if (openAiApiKey == null || openAiApiKey.isBlank()) {
            return false;
        }

        try {
            String requestBody = """
                    {
                      "model": "omni-moderation-latest",
                      "input": "%s"
                    }
                    """.formatted(escapeJson(text));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.openai.com/v1/moderations"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + openAiApiKey.trim())
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                String compactJson = response.body().replaceAll("\\s+", "");
                return compactJson.contains("\"flagged\":true");
            } else {
                System.err.println("Text moderation API returned HTTP " + response.statusCode() + ": " + response.body());
            }
        } catch (Exception e) {
            System.err.println("Error during text moderation check: " + e.getMessage());
        }

        return false;
    }

    private boolean isSplitAcrossTokens(List<String> tokens, String targetWord) {
        for (int start = 0; start < tokens.size(); start++) {
            if (tokens.get(start).length() >= targetWord.length()) {
                continue;
            }
            StringBuilder combined = new StringBuilder();
            for (int end = start; end < tokens.size(); end++) {
                String part = tokens.get(end);
                if (part.length() >= targetWord.length()) {
                    break;
                }
                combined.append(part);
                if (combined.length() == targetWord.length()) {
                    if (combined.toString().equals(targetWord)) {
                        return true;
                    }
                    break;
                }
                if (combined.length() > targetWord.length() || !targetWord.startsWith(combined.toString())) {
                    break;
                }
            }
        }
        return false;
    }

    private String stripAccents(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{M}", "");
    }

    private String normalizeLeetspeak(String input) {
        return input
                .replaceAll("[\\u200B-\\u200D\\uFEFF]", "")
                .replace("@", "a")
                .replace("4", "a")
                .replace("3", "e")
                .replace("1", "i")
                .replace("!", "i")
                .replace("|", "i")
                .replace("0", "o")
                .replace("$", "s")
                .replace("5", "s")
                .replace("7", "t")
                .replace("+", "t")
                .replace("#", "h")
                .replaceAll("[*_\\-.]+", "");
    }

    private String escapeJson(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    public boolean isImageInappropriate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return false;
        }

        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return true;
        }

        if (openAiApiKey == null || openAiApiKey.isBlank()) {
            System.err.println("WARNING: openai.api.key is not set. Image moderation check skipped.");
            return false;
        }

        try {
            byte[] compressed = compressImageBytes(file.getBytes(), 512);
            byte[] bytesToSend = compressed != null ? compressed : file.getBytes();
            String mimeType = compressed != null ? "image/jpeg" : contentType.replace("\"", "");

            String base64Image = Base64.getEncoder().encodeToString(bytesToSend);
            String dataUrl = "data:" + mimeType + ";base64," + base64Image;

            String requestBody = """
                    {
                      "model": "omni-moderation-latest",
                      "input": [
                        {
                          "type": "image_url",
                          "image_url": {
                            "url": "%s"
                          }
                        }
                      ]
                    }
                    """.formatted(dataUrl);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.openai.com/v1/moderations"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + openAiApiKey.trim())
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                String compactJson = response.body().replaceAll("\\s+", "");
                return compactJson.contains("\"flagged\":true");
            } else {
                System.err.println("Image moderation API returned HTTP " + response.statusCode() + ": " + response.body());
            }
        } catch (Exception e) {
            System.err.println("Error during image moderation check: " + e.getMessage());
        }

        return false;
    }

    public List<Post> getAllPosts() {
        return getAllPosts("recent");
    }

    public List<Post> getAllPosts(String sort) {
        if ("oldest".equalsIgnoreCase(sort)) {
            return postRepository.findAllByOrderByCreatedAtAsc();
        }
        if ("popular".equalsIgnoreCase(sort)) {
            return postRepository.findAllOrderByPopularityDesc();
        }
        return postRepository.findAllByOrderByCreatedAtDesc();
    }

    public Map<Long, Long> getLikeCountsForPosts(List<Post> posts) {
        Map<Long, Long> likeCounts = new HashMap<>();
        for (Post post : posts) {
            likeCounts.put(post.getId(), postLikeRepository.countByPostId(post.getId()));
        }
        return likeCounts;
    }

    public List<Post> getPostsByUsername(String username) {
        return postRepository.findAllByAuthorUsernameOrderByCreatedAtDesc(username);
    }

    public List<Post> searchPosts(String keyword) {
        String normalizedKeyword = keyword.replaceAll("\\s+", "");
        return postRepository.findByContentContainingIgnoreCaseOrderByCreatedAtDesc(normalizedKeyword);
    }

    public Post getPostById(Long id) {
        return postRepository.findById(id).orElse(null);
    }

    public void savePost(Post post) {
    if (post.getId() == null && post.getAuthorEmail() != null) {
        long now = System.currentTimeMillis();
        String email = post.getAuthorEmail().toLowerCase();
        String contentKey = email + ":" + (post.getContent() != null ? post.getContent().trim() : "");

        Long lastTime = lastUserPostTime.get(email);
        if (lastTime != null && (now - lastTime) < 5000) {
            return;
        }

        Long lastDuplicateTime = recentDuplicatePosts.get(contentKey);
        if (lastDuplicateTime != null && (now - lastDuplicateTime) < 30000) {
            return;
        }

        if (lastUserPostTime.size() > 500) {
            lastUserPostTime.clear();
            recentDuplicatePosts.clear();
        }

        lastUserPostTime.put(email, now);
        recentDuplicatePosts.put(contentKey, now);
    }

    if (post.getCreatedAt() == null) {
        post.setCreatedAt(LocalDateTime.now());
    }
    postRepository.save(post);
}

    @Transactional
    public void deletePost(Long id) {
        postLikeRepository.deleteByPostId(id);
        postRepository.deleteById(id);
    }

    public void updateUsernamesOnPosts(String email, String newUsername) {
        List<Post> posts = postRepository.findAll();
        for (Post post : posts) {
            if (post.getAuthorEmail().equals(email)) {
                post.setAuthorUsername(newUsername);
                postRepository.save(post);
            }
        }
    }

    public void updatePfpsOnPosts(String email, String newPfpUrl) {
        List<Post> posts = postRepository.findAll();
        for (Post post : posts) {
            if (post.getAuthorEmail().equals(email)) {
                post.setAuthorProfilePictureUrl(newPfpUrl);
                postRepository.save(post);
            }
        }
    }

    public void saveImageFile(Post post, MultipartFile file) {
        if (file != null && !file.isEmpty()) {
            try {
                byte[] compressed = compressImageBytes(file.getBytes(), 800);
                if (compressed != null) {
                    String base64Image = Base64.getEncoder().encodeToString(compressed);
                    post.setImageUrl("data:image/jpeg;base64," + base64Image);
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public void saveUserProfilePicture(User user, MultipartFile file) {
        if (file != null && !file.isEmpty()) {
            try {
                byte[] compressed = compressImageBytes(file.getBytes(), 150);
                if (compressed != null) {
                    String base64Image = Base64.getEncoder().encodeToString(compressed);
                    user.setProfilePictureUrl("data:image/jpeg;base64," + base64Image);
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}