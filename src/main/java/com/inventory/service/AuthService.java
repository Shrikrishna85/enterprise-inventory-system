package com.inventory.service;

import com.inventory.model.User;
import com.inventory.repository.UserRepository;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class AuthService {

    @Autowired
    private UserRepository userRepository;

    /**
     * Authenticate user with username/email and password
     * @param identifier username or email
     * @param password plain text password
     * @return authenticated user or null if authentication fails
     */
    public User authenticate(String identifier, String password) {
        // Try to find user by username first
        Optional<User> userOpt = userRepository.findByUsername(identifier);
        
        // If not found by username, try email
        if (!userOpt.isPresent()) {
            userOpt = userRepository.findByEmail(identifier);
        }
        
        // If user found and password matches
        if (userOpt.isPresent() && BCrypt.checkpw(password, userOpt.get().getPasswordHash())) {
            User user = userOpt.get();
            // Update last login time
            userRepository.updateLastLogin(user.getId());
            return user;
        }
        
        return null;
    }

    /**
     * Register a new user
     * @param user user to register
     * @param plainPassword plain text password
     * @return registered user
     */
    public User registerUser(User user, String plainPassword) {
        // Hash the password
        String hashedPassword = BCrypt.hashpw(plainPassword, BCrypt.gensalt(12));
        user.setPasswordHash(hashedPassword);
        
        // Save and return the user
        return userRepository.save(user);
    }

    /**
     * Change user password
     * @param userId user ID
     * @param oldPassword current password
     * @param newPassword new password
     * @return true if password changed successfully
     */
    public boolean changePassword(Long userId, String oldPassword, String newPassword) {
        Optional<User> userOpt = userRepository.findById(userId);
        
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            
            // Verify old password
            if (BCrypt.checkpw(oldPassword, user.getPasswordHash())) {
                // Hash new password and update
                String hashedPassword = BCrypt.hashpw(newPassword, BCrypt.gensalt(12));
                user.setPasswordHash(hashedPassword);
                userRepository.save(user);
                return true;
            }
        }
        
        return false;
    }
}