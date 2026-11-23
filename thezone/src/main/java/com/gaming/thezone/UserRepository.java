package com.gaming.thezone;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    
    Optional<User> findByEmail(String email);
    
    Optional<User> findByUsername(String username);
    
    // Custom query that ignores spaces for user searches
    @Query("SELECT u FROM User u WHERE LOWER(REPLACE(u.username, ' ', '')) LIKE CONCAT('%', LOWER(:keyword), '%')")
    List<User> findByUsernameContainingIgnoreCase(@Param("keyword") String keyword);
}