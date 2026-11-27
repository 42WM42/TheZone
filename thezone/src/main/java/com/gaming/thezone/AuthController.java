package com.gaming.thezone;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;

@Controller
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PostService postService;
    private final CommentRepository commentRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthController(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          PostService postService,
                          CommentRepository commentRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.postService = postService;
        this.commentRepository = commentRepository;
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping("/register")
    public String registerPage() {
        return "register";
    }

    @GetMapping("/settings")
    public String settingsPage(Model model, Principal principal) {
        if (principal != null) {
            User user = userRepository.findByEmail(principal.getName()).orElse(null);
            if (user != null) {
                model.addAttribute("currentUsername", user.getUsername());
                model.addAttribute("currentPfp", user.getProfilePictureUrl());
                model.addAttribute("currentBgColor", user.getProfileBackgroundColor());
                model.addAttribute("currentTextColor", user.getProfileTextColor());
                model.addAttribute("currentDescription", user.getDescription());
            }
        }
        return "settings";
    }

    @PostMapping("/register")
    public String registerUser(@RequestParam String email,
                               @RequestParam String username,
                               @RequestParam String password,
                               Model model) {
        if (userRepository.findByEmail(email.trim()).isPresent()) {
            model.addAttribute("error", "Email already exists!");
            return "register";
        }
        if (userRepository.findByUsername(username.trim()).isPresent()) {
            model.addAttribute("error", "Username is already taken!");
            return "register";
        }

        String recoveryCode = String.valueOf(10000 + secureRandom.nextInt(90000));

        User user = new User();
        user.setEmail(email.trim());
        user.setUsername(username.trim());
        user.setPassword(passwordEncoder.encode(password));
        user.setRole("ROLE_USER");
        user.setBanned(false);
        user.setProfilePictureUrl("/images/default-pfp.png");
        user.setProfileBackgroundColor("#121212");
        user.setProfileTextColor("#ffffff");
        user.setDescription("Hello! I'm new to The Zone.");
        user.setRecoveryCode(recoveryCode);
        userRepository.save(user);

        model.addAttribute("username", user.getUsername());
        model.addAttribute("recoveryCode", recoveryCode);
        return "registration-success";
    }

    @GetMapping("/forgot-password")
    public String showForgotPasswordForm() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String resetPasswordWithCode(@RequestParam String email,
                                        @RequestParam String recoveryCode,
                                        @RequestParam String newPassword,
                                        @RequestParam String confirmPassword,
                                        Model model) {
        Optional<User> userOpt = userRepository.findByEmail(email.trim());

        if (userOpt.isEmpty()) {
            model.addAttribute("error", "Invalid email or recovery code.");
            return "forgot-password";
        }

        User user = userOpt.get();

        if (user.getRecoveryCode() == null || !user.getRecoveryCode().equals(recoveryCode.trim())) {
            model.addAttribute("error", "Invalid email or recovery code.");
            return "forgot-password";
        }

        if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("error", "Passwords do not match.");
            return "forgot-password";
        }

        if (newPassword.length() < 6) {
            model.addAttribute("error", "Password must be at least 6 characters.");
            return "forgot-password";
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        return "redirect:/login?resetSuccess";
    }

    @PostMapping("/change-username")
    public String changeUsername(@RequestParam String newUsername, Principal principal) {
        if (userRepository.findByUsername(newUsername).isPresent()) {
            return "redirect:/settings?error=UsernameTaken";
        }
        User user = userRepository.findByEmail(principal.getName()).get();
        user.setUsername(newUsername);
        userRepository.save(user);

        postService.updateUsernamesOnPosts(principal.getName(), newUsername);

        List<Comment> userComments = commentRepository.findByAuthorEmail(principal.getName());
        for (Comment c : userComments) {
            c.setAuthorUsername(newUsername);
            commentRepository.save(c);
        }
        return "redirect:/settings?success=UsernameChanged";
    }

    @PostMapping("/change-pfp")
    public String changePfp(@RequestParam("pfpFile") MultipartFile file, Principal principal) {
        if (file.isEmpty()) return "redirect:/settings";

        User user = userRepository.findByEmail(principal.getName()).get();
        postService.saveUserProfilePicture(user, file);
        userRepository.save(user);

        postService.updatePfpsOnPosts(principal.getName(), user.getProfilePictureUrl());

        List<Comment> userComments = commentRepository.findByAuthorEmail(principal.getName());
        for (Comment c : userComments) {
            c.setAuthorProfilePictureUrl(user.getProfilePictureUrl());
            commentRepository.save(c);
        }
        return "redirect:/settings?success=PfpChanged";
    }

    @PostMapping("/change-theme")
    public String changeTheme(@RequestParam String bgColor, @RequestParam String textColor, Principal principal) {
        User user = userRepository.findByEmail(principal.getName()).get();
        user.setProfileBackgroundColor(bgColor);
        user.setProfileTextColor(textColor);
        userRepository.save(user);
        return "redirect:/settings?success=ThemeChanged";
    }

    @PostMapping("/change-description")
    public String changeDescription(@RequestParam String description, Principal principal) {
        User user = userRepository.findByEmail(principal.getName()).get();
        user.setDescription(description);
        userRepository.save(user);
        return "redirect:/settings?success=DescriptionChanged";
    }

    @PostMapping("/admin/ban")
    public String banUser(@RequestParam String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            if (!user.getRole().equals("ROLE_ADMIN")) {
                user.setBanned(!user.isBanned());
                userRepository.save(user);
            }
        });
        return "redirect:/";
    }
}