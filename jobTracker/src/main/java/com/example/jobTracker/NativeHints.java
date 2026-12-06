package com.example.jobTracker;

import com.example.jobTracker.entities.ColumnColor;
import com.example.jobTracker.entities.ContactType;
import com.example.jobTracker.entities.DocumentType;
import com.example.jobTracker.entities.Stage;
import com.example.jobTracker.entities.WorkMode;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.util.ClassUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * What the GraalVM native image must keep for reflection, beyond what Spring
 * works out itself. Only matters for the native build (`./gradlew nativeCompile`,
 * see the Dockerfile); harmless on the JVM.
 */
@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(NativeHints.Registrar.class)
public class NativeHints {

    static class Registrar implements RuntimeHintsRegistrar {

        /**
         * Hibernate creates arrays of every basic attribute type at startup, which
         * a native image only allows for registered types.
         */
        private static final Class<?>[] ENTITY_ATTRIBUTE_ARRAYS = {
                UUID[].class, String[].class, Instant[].class, LocalDate[].class, Date[].class,
                Integer[].class, Long[].class, Boolean[].class,
                ContactType[].class, DocumentType[].class, WorkMode[].class, Stage[].class, ColumnColor[].class,
        };

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            for (Class<?> type : ENTITY_ATTRIBUTE_ARRAYS) {
                hints.reflection().registerType(type);
            }

            // Request and response bodies. Controllers return ResponseEntity<?>, so
            // Spring can't see the types; without this, Jackson writes them as {}.
            // Every class in the dtos package is included, so new ones are covered too.
            ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
            scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*")));
            BindingReflectionHintsRegistrar bindings = new BindingReflectionHintsRegistrar();
            for (BeanDefinition dto : scanner.findCandidateComponents("com.example.jobTracker.dtos")) {
                bindings.registerReflectionHints(hints.reflection(),
                        ClassUtils.resolveClassName(dto.getBeanClassName(), classLoader));
            }
        }
    }
}
