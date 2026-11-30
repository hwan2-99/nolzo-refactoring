package com.noljo.nolzo.notification.adapter.out.email;

import com.noljo.nolzo.notification.application.port.out.SendEmailNotificationPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LoggingEmailNotificationAdapter implements SendEmailNotificationPort {

    @Override
    public void send(String deliveryKey, String recipient, String subject, String body) {
        // TODO: 실제 메일 공급자 연동 시 deliveryKey를 공급자의 멱등 키로 전달한다.
        log.info("Email notification sent. deliveryKey={}, recipient={}, subject={}, body={}",
                deliveryKey, recipient, subject, body);
    }
}
