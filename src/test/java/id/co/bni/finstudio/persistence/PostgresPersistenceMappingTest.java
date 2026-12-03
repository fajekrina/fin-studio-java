package id.co.bni.finstudio.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import id.co.bni.finstudio.carding.domain.CardingVersion;
import id.co.bni.finstudio.carding.domain.CardingVersionRepository;
import id.co.bni.finstudio.chat.domain.ChatMessage;
import id.co.bni.finstudio.chat.domain.ChatMessageRepository;
import id.co.bni.finstudio.common.id.UlidGenerator;
import id.co.bni.finstudio.user.domain.User;
import id.co.bni.finstudio.user.domain.UserRepository;
import id.co.bni.finstudio.widget.domain.Widget;
import id.co.bni.finstudio.widget.domain.WidgetRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

/**
 * Fitur khusus PostgreSQL (database kedua yang masih didukung): Flyway V1 PostgreSQL, ddl-auto=validate,
 * json vs jsonb, dan unique partial index "satu kartu aktif per widget". Hanya di CI (task postgresTest).
 */
@Tag("postgres")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PostgresPersistenceMappingTest {

    @Autowired UserRepository users;
    @Autowired WidgetRepository widgets;
    @Autowired CardingVersionRepository cards;
    @Autowired ChatMessageRepository messages;
    @Autowired EntityManager em;

    @Test
    void jsonAndJsonbRoundTrip() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", null, "draft", null));
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("html", "<div/>");
        metadata.put("query", null);
        messages.saveAndFlush(new ChatMessage(UlidGenerator.newId(), widget.getWidgetId(), user.getUserId(),
                "assistant", "hi", metadata, LocalDateTime.now()));
        cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 1, Map.of("a", 1), null,
                true, user.getUserId(), null));
        em.clear();

        assertThat(messages.findByWidgetIdOrderByCreatedAtAsc(widget.getWidgetId()).get(0).getMetadata())
                .containsEntry("html", "<div/>").containsKey("query");
        assertThat(cards.findByWidgetIdAndActiveTrue(widget.getWidgetId()).get(0).getJsonContent())
                .containsEntry("a", 1);
    }

    @Test
    void onlyOneActiveCardPerWidget() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", null, "draft", null));
        cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 1, Map.of(), null, true,
                user.getUserId(), null));

        assertThatThrownBy(() -> cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 2,
                Map.of(), null, true, user.getUserId(), null)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private static User newUser() {
        String id = UlidGenerator.newId();
        return new User(id, id.toLowerCase() + "@test.invalid", "Test", "hash");
    }
}
