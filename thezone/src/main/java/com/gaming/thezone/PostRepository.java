package com.gaming.thezone;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface PostRepository extends JpaRepository<Post, Long> {
    List<Post> findAllByOrderByCreatedAtDesc();
    
    // NEW: Fetch only posts by a specific user
    List<Post> findAllByAuthorUsernameOrderByCreatedAtDesc(String authorUsername);
}