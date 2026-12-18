package com.cloudbrain.registration.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.lang.reflect.Constructor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ScheduleAvailabilityCacheSpringTest {

    @Test
    void springSelectsTheAutowiredConstructor() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class));
            context.register(ScheduleAvailabilityCache.class);
            context.refresh();
            assertThat(context.getBean(ScheduleAvailabilityCache.class)).isNotNull();
        }
    }

    @Test
    void redisConstructorIsAnnotatedForInjection() throws Exception {
        Constructor<ScheduleAvailabilityCache> constructor =
                ScheduleAvailabilityCache.class.getConstructor(StringRedisTemplate.class);
        assertThat(constructor.getAnnotation(Autowired.class)).isNotNull();
    }
}
