package com.noljo.nolzo.support.annotation;

import com.noljo.nolzo.support.DatabaseCleanerExtension;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import org.redisson.api.RedissonClient;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@MockitoBean(types = RedissonClient.class)
@Retention(RetentionPolicy.RUNTIME)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@ExtendWith(DatabaseCleanerExtension.class)
public @interface ServiceTest {
}
