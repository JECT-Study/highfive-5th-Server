package com.ject.highfive.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.util.ClassUtils;

class DtoSchemaNameTest {

  // springdoc은 클래스 단순 이름으로 스키마를 만들어, 이름이 같으면 하나가 다른 하나를 덮어쓴다
  @Test
  @DisplayName("DTO의 Swagger 스키마 이름은 서로 겹치지 않는다")
  void dtoSchemaNamesAreUnique() throws Exception {
    ClassPathScanningCandidateComponentProvider scanner =
        new ClassPathScanningCandidateComponentProvider(false) {
          @Override
          protected boolean isCandidateComponent(AnnotatedBeanDefinition beanDefinition) {
            return true;
          }
        };
    scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*[.]dto[.].*")));

    List<Class<?>> types = new ArrayList<>();
    for (BeanDefinition definition : scanner.findCandidateComponents("com.ject.highfive")) {
      Class<?> type = ClassUtils.forName(definition.getBeanClassName(), null);
      if (!type.isEnum() && !type.isInterface()) {
        types.add(type);
      }
    }

    Map<String, List<String>> byName =
        types.stream()
            .collect(
                Collectors.groupingBy(
                    DtoSchemaNameTest::schemaName,
                    Collectors.mapping(Class::getName, Collectors.toList())));
    Map<String, List<String>> duplicates =
        byName.entrySet().stream()
            .filter(entry -> entry.getValue().size() > 1)
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

    assertThat(types).isNotEmpty();
    assertThat(duplicates).isEmpty();
  }

  private static String schemaName(Class<?> type) {
    Schema schema = type.getAnnotation(Schema.class);
    if (schema != null && !schema.name().isBlank()) {
      return schema.name();
    }
    return type.getSimpleName();
  }
}
