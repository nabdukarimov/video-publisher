package uz.devops.agent.publish;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

class PublishWiringTest {

    @Nested
    @SpringBootTest(properties = {
            "agent.instagram.enabled=true",
            "agent.instagram.ig-user-id=1784",
            "agent.instagram.access-token=t"
    })
    class InstagramEnabled {
        @Autowired
        List<Publisher> publishers;

        @Test
        void telegramFirstThenInstagram() {
            assertThat(publishers).extracting(Publisher::name).containsExactly("Telegram", "Instagram");
        }
    }

    @Nested
    @SpringBootTest(properties = "agent.instagram.enabled=false")
    class InstagramDisabled {
        @Autowired
        List<Publisher> publishers;

        @Test
        void onlyTelegram() {
            assertThat(publishers).extracting(Publisher::name).containsExactly("Telegram");
        }
    }
}
