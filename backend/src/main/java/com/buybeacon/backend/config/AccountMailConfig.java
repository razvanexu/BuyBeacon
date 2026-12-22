package com.buybeacon.backend.config;

import com.buybeacon.backend.service.EmailSender;
import com.buybeacon.backend.service.LoggingEmailSender;
import com.buybeacon.backend.service.SmtpEmailSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.slf4j.LoggerFactory;

import java.util.Properties;
import java.util.stream.Stream;

@Configuration
@EnableScheduling
@EnableAsync
public class AccountMailConfig {

    @Bean("accountMailExecutor")
    public ThreadPoolTaskExecutor accountMailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("account-mail-");
        executor.setRejectedExecutionHandler((task, pool) ->
                LoggerFactory.getLogger(AccountMailConfig.class).warn("Account email queue is full"));
        return executor;
    }

    @Bean
    public EmailSender accountEmailSender(
            @Value("${account.mail.host:}") String host,
            @Value("${account.mail.port:587}") int port,
            @Value("${account.mail.username:}") String username,
            @Value("${account.mail.password:}") String password,
            @Value("${account.mail.from:}") String from,
            @Value("${account.mail.reply-to:buybeacon.dev@gmail.com}") String replyTo) {
        if (Stream.of(host, username, password, from, replyTo).anyMatch(String::isBlank)) {
            return new LoggingEmailSender();
        }
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setUsername(username);
        sender.setPassword(password);
        Properties properties = sender.getJavaMailProperties();
        properties.setProperty("mail.smtp.auth", "true");
        properties.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        properties.setProperty("mail.smtp.ssl.enable", Boolean.toString(port == 465));
        properties.setProperty("mail.smtp.starttls.required", Boolean.toString(port != 465));
        properties.setProperty("mail.smtp.starttls.enable", Boolean.toString(port != 465));
        properties.setProperty("mail.smtp.connectiontimeout", "5000");
        properties.setProperty("mail.smtp.timeout", "5000");
        properties.setProperty("mail.smtp.writetimeout", "5000");
        return new SmtpEmailSender(sender, from, replyTo);
    }
}
