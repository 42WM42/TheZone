package com.gaming.thezone;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final PostLikeRepository postLikeRepository;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${openai.api.key:}")
    private String openAiApiKey;

    // Built-in profanity, hate speech, and slur blocklist (case-insensitive)
    private static final List<String> BANNED_WORDS = List.of(
        // Racial, ethnic, homophobic, ableist, and hate slurs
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

        // Severe profanity & explicit sexual terms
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

        // Self-harm / harassment phrases
        "kys", "kill yourself", "go die"
    );

    public PostService(PostRepository postRepository, PostLikeRepository postLikeRepository) {
        this.postRepository = postRepository;
        this.postLikeRepository = postLikeRepository;
    }

    public boolean containsBannedContent(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }

        String lowerText = text.toLowerCase();
        String normalizedText = normalizeLeetspeak(lowerText);

        for (String word : BANNED_WORDS) {
            Pattern pattern = Pattern.compile("(?i)\\b" + Pattern.quote(word) + "\\b");
            if (pattern.matcher(lowerText).find() || pattern.matcher(normalizedText).find()) {
                return true;
            }
        }
        return false;
    }

    private String normalizeLeetspeak(String input) {
        return input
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
                .replaceAll("[*_\\-.]+", "");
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
            String base64Image = Base64.getEncoder().encodeToString(file.getBytes());
            String safeContentType = contentType.replace("\"", "");
            String dataUrl = "data:" + safeContentType + ";base64," + base64Image;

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
                String contentType = file.getContentType() != null ? file.getContentType() : "image/png";
                String base64Image = Base64.getEncoder().encodeToString(file.getBytes());
                post.setImageUrl("data:" + contentType + ";base64," + base64Image);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public void saveUserProfilePicture(User user, MultipartFile file) {
        if (file != null && !file.isEmpty()) {
            try {
                String contentType = file.getContentType() != null ? file.getContentType() : "image/png";
                String base64Image = Base64.getEncoder().encodeToString(file.getBytes());
                user.setProfilePictureUrl("data:" + contentType + ";base64," + base64Image);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}