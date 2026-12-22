package com.example.staj1.service;

import com.example.staj1.model.User;
import com.example.staj1.specification.UserSpecification;
import jakarta.persistence.criteria.*;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SuppressWarnings({"unchecked", "rawtypes"})
class UserSearchTests {
    @Test void unknownAndSensitiveFieldsAreRejected() {
        for (String field : new String[]{"password", "addresses", "authorities", "role", "unknown"})
            assertThrows(IllegalArgumentException.class, () -> UserSpecification.filter(Map.of(field, "value")));
    }
    @Test void typedFiltersRejectInvalidValues() {
        for (Map<String,String> filters : List.of(Map.of("id", "abc"), Map.of("age", "-1"), Map.of("active", "yes"), Map.of("name", " ")))
            assertThrows(IllegalArgumentException.class, () -> UserSpecification.filter(filters));
    }
    @Test void activeUsesItsOwnType() {
        Root<User> root = mock(Root.class); CriteriaBuilder builder = mock(CriteriaBuilder.class);
        Path active = mock(Path.class); doReturn(active).when(root).get("active");
        UserSpecification.filter(Map.of("active", "false")).toPredicate(root, mock(CriteriaQuery.class), builder);
        verify(builder).equal(active, false);
    }
    @Test void textWildcardCharactersAreLiteral() {
        Root<User> root = mock(Root.class); CriteriaBuilder builder = mock(CriteriaBuilder.class);
        Expression<String> lower = mock(Expression.class); when(builder.lower(any())).thenReturn(lower);
        UserSpecification.filter(Map.of("email", "%_")).toPredicate(root, mock(CriteriaQuery.class), builder);
        verify(builder).like(lower, "%\\%\\_%", '\\');
    }
}
