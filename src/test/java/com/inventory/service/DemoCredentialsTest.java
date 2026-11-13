package com.inventory.service;

import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DemoCredentialsTest {
    @Test
    void seededAdminPasswordMatchesDocumentedDemoCredential() throws IOException {
        String schema = Files.readString(Path.of("sql", "schema.sql"));
        Matcher matcher = Pattern.compile(
                "'admin',\\s*'admin@inventory\\.com',\\s*'([^']+)'"
        ).matcher(schema);

        assertTrue(matcher.find(), "The schema should seed the documented demo admin");
        assertTrue(BCrypt.checkpw("admin123", matcher.group(1)),
                "The seeded admin password should match the documented demo credential");
    }
}
