package com.gaming.thezone;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface PostRepository extends JpaRepository<Post, Long> {

    List<Post> findAllByOrderByCreatedAtDesc();

    List<Post> findAllByOrderByCreatedAtAsc();

    @Query("SELECT p FROM Post p ORDER BY (SELECT COUNT(pl) FROM PostLike pl WHERE pl.postId = p.id) DESC, p.createdAt DESC")
    List<Post> findAllOrderByPopularityDesc();

    List<Post> findAllByAuthorUsernameOrderByCreatedAtDesc(String authorUsername);

    @Query("SELECT p FROM Post p WHERE LOWER(REPLACE(p.content, ' ', '')) LIKE CONCAT('%', LOWER(:keyword), '%') ORDER BY p.createdAt DESC")
    List<Post> findByContentContainingIgnoreCaseOrderByCreatedAtDesc(@Param("keyword") String keyword);
}