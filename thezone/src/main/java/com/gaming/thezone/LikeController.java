package com.gaming.thezone;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/post/{postId}")
public class LikeController {

    private final PostLikeRepository postLikeRepository;

    public LikeController(PostLikeRepository postLikeRepository) {
        this.postLikeRepository = postLikeRepository;
    }

    @GetMapping("/likes")
    public ResponseEntity<Object> getLikes(@PathVariable Long postId, Principal principal) {
        long likeCount = postLikeRepository.countByPostId(postId);
        boolean liked = principal != null
                && postLikeRepository.existsByPostIdAndUserEmail(postId, principal.getName());

        return ResponseEntity.ok(new LikeResponse(likeCount, liked));
    }

    @PostMapping("/like")
    public ResponseEntity<Object> toggleLike(@PathVariable Long postId, Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "You must be logged in to like posts."));
        }

        String userEmail = principal.getName();
        Optional<PostLike> existingLike = postLikeRepository.findByPostIdAndUserEmail(postId, userEmail);

        boolean liked;
        if (existingLike.isPresent()) {
            postLikeRepository.delete(existingLike.get());
            liked = false;
        } else {
            postLikeRepository.save(new PostLike(postId, userEmail));
            liked = true;
        }

        long likeCount = postLikeRepository.countByPostId(postId);
        return ResponseEntity.ok(new LikeResponse(likeCount, liked));
    }

    public static class LikeResponse {
        private final long likeCount;
        private final boolean liked;

        public LikeResponse(long likeCount, boolean liked) {
            this.likeCount = likeCount;
            this.liked = liked;
        }

        public long getLikeCount() {
            return likeCount;
        }

        public boolean isLiked() {
            return liked;
        }
    }
}