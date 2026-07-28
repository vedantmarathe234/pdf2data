package com.pdf2data.platform.auth.service;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private final JavaMailSender mailSender;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendPasswordResetEmail(String toEmail, String resetToken) {
        String resetLink = "http://localhost:5173/reset-password?token=" + resetToken;

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("your.email@gmail.com");
        message.setTo(toEmail);
        message.setSubject("PDF2Data - Password Reset Request");
        message.setText("Click the link below to reset your password:\n\n" + resetLink + "\n\nIf you did not request this, please ignore this email.");

        mailSender.send(message);
    }
}