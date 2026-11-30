package com.gaming.thezone;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final PostLikeRepository postLikeRepository;

    public PostService(PostRepository postRepository, PostLikeRepository postLikeRepository) {
        this.postRepository = postRepository;
        this.postLikeRepository = postLikeRepository;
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