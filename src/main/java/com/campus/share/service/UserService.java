package com.campus.share.service;

import com.campus.share.entity.Role;
import com.campus.share.entity.User;
import com.campus.share.repository.UserRepository;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 用户服务：注册、查询、启停账号。
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public User register(String username, String rawPassword, String ip) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("用户名不能为空");
        }
        String name = username.trim();
        if (name.length() < 3 || name.length() > 32) {
            throw new IllegalArgumentException("用户名长度需为 3-32 位");
        }
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new IllegalArgumentException("密码至少 6 位");
        }
        if (userRepository.existsByUsername(name)) {
            throw new IllegalArgumentException("用户名已存在");
        }
        User u = new User();
        u.setUsername(name);
        u.setPassword(passwordEncoder.encode(rawPassword));
        u.setRole(Role.ROLE_USER);
        u.setEnabled(true);
        userRepository.save(u);
        auditService.record(name, "REGISTER", "新用户注册", ip);
        return u;
    }

    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("用户不存在: " + username));
    }

    public List<User> listUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc();
    }

    /** 平台用户总数。 */
    public long count() {
        return userRepository.count();
    }

    public void changePassword(String username, String oldPassword, String newPassword, String ip) {
        User u = findByUsername(username);
        if (!passwordEncoder.matches(oldPassword, u.getPassword())) {
            throw new IllegalArgumentException("原密码错误");
        }
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("新密码至少 6 位");
        }
        if (passwordEncoder.matches(newPassword, u.getPassword())) {
            throw new IllegalArgumentException("新密码不能与原密码相同");
        }
        u.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(u);
        auditService.record(username, "CHANGE_PASSWORD", "修改密码", ip);
    }

    public User toggleEnabled(Long id, String operator, String ip) {
        User u = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (u.getUsername().equals(operator)) {
            throw new IllegalArgumentException("不能操作当前登录的管理员账号");
        }
        u.setEnabled(!u.isEnabled());
        userRepository.save(u);
        auditService.record(operator, "MANAGE_USER",
                (u.isEnabled() ? "启用" : "禁用") + "用户：" + u.getUsername(), ip);
        return u;
    }

    /** 修改个人信息（昵称、邮箱）。 */
    public User updateProfile(String username, String nickname, String email, String ip) {
        User u = findByUsername(username);
        if (nickname != null && nickname.length() > 32) {
            throw new IllegalArgumentException("昵称过长（最多 32 字）");
        }
        if (email != null && !email.isBlank() && !email.matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$")) {
            throw new IllegalArgumentException("邮箱格式不正确");
        }
        u.setNickname(nickname == null || nickname.isBlank() ? null : nickname.trim());
        u.setEmail(email == null || email.isBlank() ? null : email.trim());
        userRepository.save(u);
        auditService.record(username, "UPDATE_PROFILE", "修改个人信息", ip);
        return u;
    }

    /** 调整用户角色（管理员操作，不能调整自己）。 */
    public User changeRole(Long id, String roleStr, String operator, String ip) {
        User u = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (u.getUsername().equals(operator)) {
            throw new IllegalArgumentException("不能修改自己的角色");
        }
        Role role;
        try {
            role = Role.valueOf(roleStr);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("无效的角色");
        }
        u.setRole(role);
        userRepository.save(u);
        auditService.record(operator, "MANAGE_USER",
                "调整用户角色：" + u.getUsername() + " → " + (role == Role.ROLE_ADMIN ? "管理员" : "普通用户"), ip);
        return u;
    }
}
