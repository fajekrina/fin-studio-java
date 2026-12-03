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
import id.co.bni.finstudio.widget.domain.VersionDataPoint;
import id.co.bni.finstudio.widget.domain.VersionDataPointRepository;
import id.co.bni.finstudio.widget.domain.Widget;
import id.co.bni.finstudio.widget.domain.WidgetRepository;
import id.co.bni.finstudio.widget.domain.WidgetVersion;
import id.co.bni.finstudio.widget.domain.WidgetVersionRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Mapping entity terhadap skema Flyway (ddl-auto=validate) + round-trip kolom JSON.
 * Lokal & CI: Oracle (profil test). Versi PostgreSQL: {@link PostgresPersistenceMappingTest} (CI).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class PersistenceMappingTest {

    @Autowired UserRepository users;
    @Autowired WidgetRepository widgets;
    @Autowired WidgetVersionRepository versions;
    @Autowired VersionDataPointRepository versionDataPoints;
    @Autowired CardingVersionRepository cards;
    @Autowired ChatMessageRepository messages;
    @Autowired EntityManager em;

    @Test
    void timestampsAreFilledByDatabase() {
        User user = users.saveAndFlush(newUser());
        assertThat(user.getCreatedAt()).isNotNull();
        assertThat(user.getUpdatedAt()).isNotNull();
    }

    @Test
    void widgetListingExcludesDeletedAndPaginates() {
        User user = users.saveAndFlush(newUser());
        widgets.saveAndFlush(new Widget(UlidGenerator.newId(), user.getUserId(), "A", null, "draft", null));
        widgets.saveAndFlush(new Widget(UlidGenerator.newId(), user.getUserId(), "B", null, "published", null));
        widgets.saveAndFlush(new Widget(UlidGenerator.newId(), user.getUserId(), "C", null, "deleted", null));

        assertThat(widgets.countByUser(user.getUserId(), null)).isEqualTo(2);
        assertThat(widgets.countByUser(user.getUserId(), "published")).isEqualTo(1);
        assertThat(widgets.findByUser(user.getUserId(), null, PageRequest.of(0, 1))).hasSize(1);
    }

    @Test
    void cardJsonRoundTrip() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", null, "draft", null));
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("header", "Judul");
        card.put("items", List.of(1, 2, 3));
        card.put("empty", null);
        cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 1, card, "x > 1", true,
                user.getUserId(), null));
        em.clear();

        List<CardingVersion> active = cards.findByWidgetIdAndActiveTrue(widget.getWidgetId());
        assertThat(active).hasSize(1);
        assertThat(active.get(0).getJsonContent()).containsEntry("header", "Judul").containsKey("empty");

        assertThat(cards.deactivateAllForWidget(widget.getWidgetId())).isEqualTo(1);
        assertThat(cards.findByWidgetIdAndActiveTrue(widget.getWidgetId())).isEmpty();
    }

    @Test
    void chatMetadataKeepsNullValues() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", null, "draft", null));
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("html", "<div/>");
        metadata.put("card", null);
        metadata.put("query", null);
        messages.saveAndFlush(new ChatMessage(UlidGenerator.newId(), widget.getWidgetId(), user.getUserId(),
                "assistant", "hi", metadata, LocalDateTime.now()));
        em.clear();

        ChatMessage loaded = messages.findByWidgetIdOrderByCreatedAtAsc(widget.getWidgetId()).get(0);
        assertThat(loaded.getMetadata()).containsEntry("html", "<div/>").containsKeys("card", "query");
    }

    @Test
    void versionsAndDataPoints() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", null, "draft", null));
        WidgetVersion v1 = versions.saveAndFlush(new WidgetVersion(UlidGenerator.newId(), widget.getWidgetId(), 1,
                "<p>1</p>", null, user.getUserId(), null));
        versions.saveAndFlush(new WidgetVersion(UlidGenerator.newId(), widget.getWidgetId(), 2, "<p>2</p>", null,
                user.getUserId(), null));
        versionDataPoints.saveAndFlush(new VersionDataPoint(v1.getVersionId(), "transaction_amount"));

        assertThat(versions.findTopByWidgetIdOrderByVersionNumberDesc(widget.getWidgetId()))
                .get().extracting(WidgetVersion::getVersionNumber).isEqualTo(2);
        assertThat(versionDataPoints.findCodesByVersionId(v1.getVersionId())).containsExactly("transaction_amount");
        assertThat(v1.isActive()).isFalse();
    }

    /** Pengganti unique partial index PostgreSQL: function-based index di Oracle (V1 oracle). */
    @Test
    void onlyOneActiveCardPerWidget() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", null, "draft", null));
        cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 1, Map.of(), null, false,
                user.getUserId(), null));
        cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 2, Map.of(), null, false,
                user.getUserId(), null));
        cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 3, Map.of(), null, true,
                user.getUserId(), null));

        assertThatThrownBy(() -> cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widget.getWidgetId(), 4,
                Map.of(), null, true, user.getUserId(), null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Kolom TEXT -> CLOB (Length.LONG32): isi di atas batas VARCHAR2 4000 byte dan 32 KB harus utuh. */
    @Test
    void largeTextRoundTrip() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", null, "draft", null));
        String html = "<div>" + "Rp1.000 – ✓ ".repeat(8_000) + "</div>";
        WidgetVersion version = versions.saveAndFlush(new WidgetVersion(UlidGenerator.newId(), widget.getWidgetId(), 1,
                html, "SELECT 1 FROM dual", user.getUserId(), null));
        em.clear();

        assertThat(versions.findById(version.getVersionId())).get()
                .extracting(WidgetVersion::getHtmlContent).isEqualTo(html);
    }

    /**
     * Perilaku Oracle yang berbeda dari PostgreSQL (docs/database.md, bagian string kosong):
     * string kosong disimpan sebagai NULL. Kolom nullable terbaca null; kolom NOT NULL menolak insert.
     * Karena itu field teks wajib di API menolak "" dengan 422 (lihat test emptyRequiredStringsAre422 /
     * emptyStringsOnWidgetsAndVersions); test ini menjaga asumsi perilaku database tersebut.
     */
    @Test
    void emptyStringIsNullInOracle() {
        User user = users.saveAndFlush(newUser());
        Widget widget = widgets.saveAndFlush(
                new Widget(UlidGenerator.newId(), user.getUserId(), "W", "", "draft", null));
        em.clear();
        assertThat(widgets.findById(widget.getWidgetId())).get().extracting(Widget::getDescription).isNull();

        assertThatThrownBy(() -> messages.saveAndFlush(new ChatMessage(UlidGenerator.newId(), widget.getWidgetId(),
                user.getUserId(), "assistant", "", null, LocalDateTime.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static User newUser() {
        String id = UlidGenerator.newId();
        return new User(id, id.toLowerCase() + "@test.invalid", "Test", "hash");
    }
}
