package com.gaming.thezone;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.security.Principal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Controller
public class PostController {

    private final PostService postService; 
    private final UserRepository userRepository; 
    private final CommentRepository commentRepository;

    public PostController(PostService postService, UserRepository userRepository, CommentRepository commentRepository) {
        this.postService = postService;
        this.userRepository = userRepository;
        this.commentRepository = commentRepository;
    }

    // Helper method to add common user attributes to model
    private void addCommonAttributes(Model model, Principal principal) {
        if (principal != null) {
            model.addAttribute("currentUserEmail", principal.getName());
            User currentUser = userRepository.findByEmail(principal.getName()).orElse(null);
            if (currentUser != null) { 
                model.addAttribute("currentUsername", currentUser.getUsername()); 
                model.addAttribute("currentUserPfp", currentUser.getProfilePictureUrl()); 
            }
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            model.addAttribute("isAdmin", auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
        } else {
            model.addAttribute("currentUserEmail", null);
            model.addAttribute("isAdmin", false);
        }
    }

    @GetMapping("/")
    public String home(Model model, Principal principal) {
        model.addAttribute("posts", postService.getAllPosts());
        addCommonAttributes(model, principal);
        
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) { 
            model.addAttribute("users", userRepository.findAll()); 
        }
        
        return "index";
    }
    
    // NEW: Search Route
    @GetMapping("/search")
    public String search(@RequestParam(name = "q", required = false) String query, Model model, Principal principal) {
        if (query != null && !query.trim().isEmpty()) {
            model.addAttribute("postResults", postService.searchPosts(query));
            model.addAttribute("userResults", userRepository.findByUsernameContainingIgnoreCase(query));
            model.addAttribute("query", query);
        }
        addCommonAttributes(model, principal);
        return "search";
    }
    
    @GetMapping("/profile/{username}")
    public String viewProfile(@PathVariable String username, Model model, Principal principal) {
        User profileUser = userRepository.findByUsername(username).orElse(null);
        if (profileUser == null) { return "redirect:/"; }
        
        model.addAttribute("profileUser", profileUser);
        model.addAttribute("posts", postService.getPostsByUsername(username));
        addCommonAttributes(model, principal);
        return "profile";
    }

    @GetMapping("/make-post")
    public String showMakePostPage(Model model) {
        model.addAttribute("newPost", new Post());
        return "make-post";
    }

    @PostMapping("/post")
    public String createPost(@ModelAttribute Post post, @RequestParam("imageFile") MultipartFile file, Principal principal) {
        User currentUser = userRepository.findByEmail(principal.getName()).get();
        post.setAuthorEmail(principal.getName());
        post.setAuthorUsername(currentUser.getUsername());
        post.setAuthorProfilePictureUrl(currentUser.getProfilePictureUrl());
        postService.saveImageFile(post, file);
        postService.savePost(post);
        return "redirect:/"; 
    }

    @GetMapping("/post/{id}")
    public String viewPost(@PathVariable Long id, Model model, Principal principal) {
        model.addAttribute("post", postService.getPostById(id));
        model.addAttribute("comments", commentRepository.findByPostIdAndParentCommentIsNullOrderByCreatedAtDesc(id));
        addCommonAttributes(model, principal);
        return "post-view";
    }

    @GetMapping("/post/{id}/edit")
    public String showEditPostPage(@PathVariable Long id, Model model, Principal principal) {
        Post post = postService.getPostById(id);
        if (!post.getAuthorEmail().equals(principal.getName())) { return "redirect:/post/" + id; }
        model.addAttribute("post", post);
        return "edit-post";
    }

    @PostMapping("/post/{id}/edit")
    public String editPost(@PathVariable Long id, @ModelAttribute Post updatedPost, @RequestParam("imageFile") MultipartFile file, Principal principal) {
        Post existingPost = postService.getPostById(id);
        if (!existingPost.getAuthorEmail().equals(principal.getName())) { return "redirect:/post/" + id; }
        existingPost.setContent(updatedPost.getContent());
        if (!file.isEmpty()) { postService.saveImageFile(existingPost, file); }
        postService.savePost(existingPost);
        return "redirect:/post/" + id; 
    }

    @PostMapping("/post/{id}/delete")
    public String deletePost(@PathVariable Long id, Principal principal) {
        Post post = postService.getPostById(id);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        
        if (post.getAuthorEmail().equals(principal.getName()) || isAdmin) {
            postService.deletePost(id);
        }
        return "redirect:/";
    }
}