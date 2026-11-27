package com.gaming.thezone;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PostLikeRepository extends JpaRepository<PostLike, Long> {

    Optional<PostLike> findByPostIdAndUserEmail(Long postId, String userEmail);

    boolean existsByPostIdAndUserEmail(Long postId, String userEmail);

    long countByPostId(Long postId);

    void deleteByPostId(Long postId);
}