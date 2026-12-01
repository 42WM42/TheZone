package com.gaming.thezone;

import java.security.Principal;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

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
    public String home(@RequestParam(value = "sort", defaultValue = "recent") String sort,
                       Model model,
                       Principal principal) {
        List<Post> posts = postService.getAllPosts(sort);
        model.addAttribute("posts", posts);
        model.addAttribute("sort", sort);
        model.addAttribute("likeCounts", postService.getLikeCountsForPosts(posts));
        addCommonAttributes(model, principal);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {
            model.addAttribute("users", userRepository.findAll());
        }

        return "index";
    }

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
    public String createPost(@ModelAttribute Post post,
                             @RequestParam(value = "imageFile", required = false) MultipartFile file,
                             Principal principal,
                             Model model) {
        if (postService.containsBannedContent(post.getContent())) {
            model.addAttribute("newPost", post);
            model.addAttribute("error", "Your post contains prohibited words or slurs and cannot be published.");
            addCommonAttributes(model, principal);
            return "make-post";
        }

        if (file != null && !file.isEmpty() && postService.isImageInappropriate(file)) {
            model.addAttribute("newPost", post);
            model.addAttribute("error", "Your uploaded image was flagged as inappropriate or invalid and cannot be published.");
            addCommonAttributes(model, principal);
            return "make-post";
        }

        User currentUser = userRepository.findByEmail(principal.getName()).orElse(null);
        if (currentUser != null) {
            post.setAuthorEmail(principal.getName());
            post.setAuthorUsername(currentUser.getUsername());
            post.setAuthorProfilePictureUrl(currentUser.getProfilePictureUrl());
            if (file != null && !file.isEmpty()) {
                postService.saveImageFile(post, file);
            }
            postService.savePost(post);
        }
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
        if (post == null || !post.getAuthorEmail().equals(principal.getName())) {
            return "redirect:/post/" + id;
        }
        model.addAttribute("post", post);
        return "edit-post";
    }

    @PostMapping("/post/{id}/edit")
    public String editPost(@PathVariable Long id,
                           @ModelAttribute Post updatedPost,
                           @RequestParam(value = "imageFile", required = false) MultipartFile file,
                           Principal principal,
                           Model model) {
        Post existingPost = postService.getPostById(id);
        if (existingPost == null || !existingPost.getAuthorEmail().equals(principal.getName())) {
            return "redirect:/post/" + id;
        }

        if (postService.containsBannedContent(updatedPost.getContent())) {
            existingPost.setContent(updatedPost.getContent());
            model.addAttribute("post", existingPost);
            model.addAttribute("error", "Your post contains prohibited words or slurs and cannot be saved.");
            addCommonAttributes(model, principal);
            return "edit-post";
        }

        if (file != null && !file.isEmpty() && postService.isImageInappropriate(file)) {
            existingPost.setContent(updatedPost.getContent());
            model.addAttribute("post", existingPost);
            model.addAttribute("error", "Your uploaded image was flagged as inappropriate or invalid and cannot be saved.");
            addCommonAttributes(model, principal);
            return "edit-post";
        }

        existingPost.setContent(updatedPost.getContent());
        if (file != null && !file.isEmpty()) {
            postService.saveImageFile(existingPost, file);
        }
        postService.savePost(existingPost);
        return "redirect:/post/" + id;
    }

    @RequestMapping(value = "/post/{id}/delete", method = {RequestMethod.GET, RequestMethod.POST})
    public String deletePost(@PathVariable Long id, Principal principal) {
        if (principal == null) {
            return "redirect:/login";
        }
        Post post = postService.getPostById(id);
        if (post != null) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            boolean isAdmin = auth != null && auth.getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
            if (post.getAuthorEmail().equals(principal.getName()) || isAdmin) {
                postService.deletePost(id);
            }
        }
        return "redirect:/";
    }
}