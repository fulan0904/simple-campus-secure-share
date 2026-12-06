package com.campus.share.config;

import com.campus.share.entity.Role;
import com.campus.share.entity.User;
import com.campus.share.repository.UserRepository;
import com.campus.share.service.CategoryService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 首次启动初始化默认账号与分类体系：
 * 管理员 admin / admin123
 * 演示用户 user / user123
 * 已存在则跳过，不覆盖数据。
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CategoryService categoryService;

    public DataInitializer(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           CategoryService categoryService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.categoryService = categoryService;
    }

    @Override
    public void run(String... args) {
        createIfAbsent("admin", "admin123", Role.ROLE_ADMIN);
        createIfAbsent("user", "user123", Role.ROLE_USER);
        categoryService.seedIfEmpty();
    }

    private void createIfAbsent(String username, String rawPassword, Role role) {
        if (userRepository.existsByUsername(username)) {
            return;
        }
        User u = new User();
        u.setUsername(username);
        u.setPassword(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setEnabled(true);
        userRepository.save(u);
    }
}
