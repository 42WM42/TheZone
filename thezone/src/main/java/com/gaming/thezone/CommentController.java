package com.gaming.thezone;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import java.security.Principal;

@Controller
public class CommentController {

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final PostService postService;

    public CommentController(CommentRepository commentRepository,
                             PostRepository postRepository,
                             UserRepository userRepository,
                             PostService postService) {
        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.postService = postService;
    }

    @PostMapping("/post/{id}/comment")
    public String addComment(@PathVariable Long id,
                             @RequestParam String content,
                             @RequestParam(required = false) Long parentId,
                             Principal principal,
                             RedirectAttributes redirectAttributes) {
        if (content == null || content.isBlank()) {
            return "redirect:/post/" + id;
        }

        if (postService.containsBannedContent(content)) {
            redirectAttributes.addFlashAttribute("error", "Your comment or reply contains prohibited words, slurs, or harmful content and cannot be posted.");
            return "redirect:/post/" + id;
        }

        Post post = postRepository.findById(id).orElseThrow();
        User user = userRepository.findByEmail(principal.getName()).orElseThrow();

        Comment comment = new Comment();
        comment.setContent(content);
        comment.setAuthorEmail(user.getEmail());
        comment.setAuthorUsername(user.getUsername());
        comment.setAuthorProfilePictureUrl(user.getProfilePictureUrl());
        comment.setPost(post);

        if (parentId != null) {
            Comment parent = commentRepository.findById(parentId).orElseThrow();
            comment.setParentComment(parent);
        }

        commentRepository.save(comment);
        return "redirect:/post/" + id;
    }

    @PostMapping("/comment/{id}/edit")
    public String editComment(@PathVariable Long id,
                              @RequestParam String content,
                              Principal principal,
                              RedirectAttributes redirectAttributes) {
        Comment comment = commentRepository.findById(id).orElseThrow();
        Long postId = comment.getPost().getId();

        if (comment.getAuthorEmail().equals(principal.getName())) {
            if (content == null || content.isBlank()) {
                return "redirect:/post/" + postId;
            }

            if (postService.containsBannedContent(content)) {
                redirectAttributes.addFlashAttribute("error", "Your edited comment contains prohibited words, slurs, or harmful content and cannot be saved.");
                return "redirect:/post/" + postId;
            }

            comment.setContent(content);
            comment.setEdited(true);
            commentRepository.save(comment);
        }
        return "redirect:/post/" + postId;
    }

    @PostMapping("/comment/{id}/delete")
    public String deleteComment(@PathVariable Long id, Principal principal) {
        Comment comment = commentRepository.findById(id).orElseThrow();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        if (comment.getAuthorEmail().equals(principal.getName()) || isAdmin) {
            Long postId = comment.getPost().getId();
            commentRepository.delete(comment);
            return "redirect:/post/" + postId;
        }
        return "redirect:/";
    }
}