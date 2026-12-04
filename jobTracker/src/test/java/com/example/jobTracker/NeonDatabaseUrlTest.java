package com.example.jobTracker;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NeonDatabaseUrlTest {

    @Test
    void turnsNeonsUrlIntoJdbcSettings() {
        Map<String, Object> p = NeonDatabaseUrl.toDataSourceProperties(
                "postgresql://neondb_owner:p%40ss%2Fword@ep-cool-name-a1b2c3.eu-central-1.aws.neon.tech/neondb"
                        + "?sslmode=require&channel_binding=require");

        assertEquals("jdbc:postgresql://ep-cool-name-a1b2c3.eu-central-1.aws.neon.tech/neondb"
                + "?sslmode=require&channelBinding=require", p.get("spring.datasource.url"));
        assertEquals("neondb_owner", p.get("spring.datasource.username"));
        assertEquals("p@ss/word", p.get("spring.datasource.password"));
    }

    @Test
    void keepsThePort_andRequiresSslWhenTheUrlDoesntSay() {
        Map<String, Object> p = NeonDatabaseUrl.toDataSourceProperties("postgres://u:pw@localhost:5433/app");
        assertEquals("jdbc:postgresql://localhost:5433/app?sslmode=require", p.get("spring.datasource.url"));
    }

    @Test
    void prefersTheDirectUrl_andNeverOverridesDbUrlOrTests() {
        NeonDatabaseUrl processor = new NeonDatabaseUrl();

        MockEnvironment env = new MockEnvironment()
                .withProperty("DATABASE_URL", "postgresql://u:pw@ep-x-pooler.neon.tech/db?sslmode=require")
                .withProperty("DATABASE_URL_UNPOOLED", "postgresql://u:pw@ep-x.neon.tech/db?sslmode=require");
        processor.postProcessEnvironment(env, null);
        assertEquals("jdbc:postgresql://ep-x.neon.tech/db?sslmode=require", env.getProperty("spring.datasource.url"));

        MockEnvironment explicit = new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://other/db")
                .withProperty("DATABASE_URL", "postgresql://u:pw@ep-x.neon.tech/db");
        processor.postProcessEnvironment(explicit, null);
        assertNull(explicit.getPropertySources().get(NeonDatabaseUrl.SOURCE_NAME));

        MockEnvironment test = new MockEnvironment().withProperty("DATABASE_URL", "postgresql://u:pw@ep-x.neon.tech/db");
        test.setActiveProfiles("test");
        processor.postProcessEnvironment(test, null);
        assertNull(test.getPropertySources().get(NeonDatabaseUrl.SOURCE_NAME));
    }
}
