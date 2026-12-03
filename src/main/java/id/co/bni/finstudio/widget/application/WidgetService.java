package id.co.bni.finstudio.widget.application;

import id.co.bni.finstudio.carding.domain.CardingVersion;
import id.co.bni.finstudio.carding.domain.CardingVersionRepository;
import id.co.bni.finstudio.common.id.UlidGenerator;
import id.co.bni.finstudio.widget.application.WidgetDtos.PaginatedResponse;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetResponse;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetUpdateRequest;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetVersionRequest;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetVersionResponse;
import id.co.bni.finstudio.widget.domain.VersionDataPoint;
import id.co.bni.finstudio.widget.domain.VersionDataPointRepository;
import id.co.bni.finstudio.widget.domain.Widget;
import id.co.bni.finstudio.widget.domain.WidgetRepository;
import id.co.bni.finstudio.widget.domain.WidgetVersion;
import id.co.bni.finstudio.widget.domain.WidgetVersionRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Setara {@code domains/widgets/_service.py}, termasuk penyimpanan kartu (carding_version). */
@Service
public class WidgetService {

    private static final Logger log = LoggerFactory.getLogger(WidgetService.class);

    private final WidgetRepository widgets;
    private final WidgetVersionRepository versions;
    private final VersionDataPointRepository versionDataPoints;
    private final CardingVersionRepository cards;

    public WidgetService(WidgetRepository widgets, WidgetVersionRepository versions,
            VersionDataPointRepository versionDataPoints, CardingVersionRepository cards) {
        this.widgets = widgets;
        this.versions = versions;
        this.versionDataPoints = versionDataPoints;
        this.cards = cards;
    }

    // ---------------------------------------------------------------- widget

    /** Widget berstatus deleted dianggap tidak ada. */
    @Transactional(readOnly = true)
    public Optional<WidgetResponse> getWidget(String widgetId) {
        return widgets.findActiveById(widgetId).map(WidgetResponse::from);
    }

    @Transactional(readOnly = true)
    public List<WidgetResponse> getUserWidgets(String userId, String status) {
        return widgets.findByUser(userId, emptyToNull(status), PageRequest.of(0, Integer.MAX_VALUE)).stream()
                .map(WidgetResponse::from).toList();
    }

    /** {@code page} mulai dari 1. Validasi rentang dilakukan di controller (pesan 400 sama dengan Python). */
    @Transactional(readOnly = true)
    public PaginatedResponse<WidgetResponse> getUserWidgetsPaginated(String userId, String status, int page,
            int pageSize) {
        String filter = emptyToNull(status);
        long total = widgets.countByUser(userId, filter);
        List<WidgetResponse> items = widgets.findByUser(userId, filter, PageRequest.of(page - 1, pageSize)).stream()
                .map(WidgetResponse::from).toList();
        long totalPages = (total + pageSize - 1) / pageSize;
        return new PaginatedResponse<>(items, total, page, pageSize, totalPages);
    }

    @Transactional
    public Optional<WidgetResponse> updateWidget(String widgetId, WidgetUpdateRequest update) {
        return widgets.findActiveById(widgetId).map(widget -> {
            if (update.name() != null) {
                widget.setName(update.name());
            }
            if (update.description() != null) {
                widget.setDescription(update.description());
            }
            if (update.status() != null) {
                widget.setStatus(update.status());
            }
            return WidgetResponse.from(widgets.saveAndFlush(widget));
        });
    }

    // --------------------------------------------------------------- version

    /**
     * Buat versi baru ({@code version_number} null) atau ubah versi yang ada.
     * Versi yang diubah tidak ditemukan: error 500 generik, sama seperti Python.
     */
    @Transactional
    public WidgetVersionResponse createVersion(String widgetId, String createdByUserId, WidgetVersionRequest request) {
        boolean isUpdate = request.versionNumber() != null;
        WidgetVersion saved;
        int versionNumber;
        if (isUpdate) {
            versionNumber = request.versionNumber();
            List<WidgetVersion> existing = versions.findByWidgetIdAndVersionNumber(widgetId, versionNumber);
            if (existing.size() != 1) {
                throw new IllegalStateException(
                        "Version " + versionNumber + " not found for widget " + widgetId);
            }
            WidgetVersion version = existing.get(0);
            version.setHtmlContent(request.htmlContent());
            version.setRulesSql(request.rulesSql());
            saved = versions.saveAndFlush(version);
        } else {
            versionNumber = versions.findTopByWidgetIdOrderByVersionNumberDesc(widgetId)
                    .map(WidgetVersion::getVersionNumber).orElse(0) + 1;
            saved = versions.saveAndFlush(new WidgetVersion(UlidGenerator.newId(), widgetId, versionNumber,
                    request.htmlContent(), request.rulesSql(), createdByUserId, request.chatMessageId()));
            if (request.dataPointCodes() != null && !request.dataPointCodes().isEmpty()) {
                for (String code : request.dataPointCodes()) {
                    versionDataPoints.save(new VersionDataPoint(saved.getVersionId(), code));
                }
                versionDataPoints.flush();
            }
        }

        Map<String, Object> cardContent = null;
        if (request.cardContent() != null && !request.cardContent().isEmpty()) {
            saveCardContent(widgetId, versionNumber, request, createdByUserId, isUpdate);
            cardContent = request.cardContent();
        } else {
            log.warn("[create_version] No card_content provided");
        }

        if (!isUpdate) {
            Widget widget = widgets.findById(widgetId)
                    .orElseThrow(() -> new IllegalStateException("Widget " + widgetId + " not found"));
            widget.setCurrentVersionId(saved.getVersionId());
            widgets.saveAndFlush(widget);
        }
        return WidgetVersionResponse.from(saved, cardContent);
    }

    @Transactional(readOnly = true)
    public Optional<WidgetVersionResponse> getVersion(String versionId) {
        return versions.findById(versionId)
                .map(v -> WidgetVersionResponse.from(v, latestCardContent(v.getWidgetId())));
    }

    @Transactional(readOnly = true)
    public Optional<WidgetVersionResponse> getLatestVersion(String widgetId) {
        return versions.findTopByWidgetIdOrderByVersionNumberDesc(widgetId)
                .map(v -> WidgetVersionResponse.from(v, latestCardContent(v.getWidgetId())));
    }

    /** Semua versi memakai kartu aktif terbaru widget, bukan kartu milik versi itu (sama seperti Python). */
    @Transactional(readOnly = true)
    public List<WidgetVersionResponse> getWidgetVersions(String widgetId) {
        Map<String, Object> card = latestCardContent(widgetId);
        return versions.findByWidgetIdOrderByVersionNumberDesc(widgetId).stream()
                .map(v -> WidgetVersionResponse.from(v, card)).toList();
    }

    @Transactional(readOnly = true)
    public List<String> getVersionDataPoints(String versionId) {
        return versionDataPoints.findCodesByVersionId(versionId);
    }

    /** {@code rules_sql} kartu aktif widget, untuk SQL preview. */
    @Transactional(readOnly = true)
    public Optional<String> getActiveCardRulesSql(String widgetId) {
        List<CardingVersion> active = cards.findByWidgetIdAndActiveTrue(widgetId);
        if (active.size() != 1) {
            return Optional.empty();
        }
        return Optional.ofNullable(active.get(0).getRulesSql());
    }

    // ----------------------------------------------------------------- card

    private Map<String, Object> latestCardContent(String widgetId) {
        List<CardingVersion> active = cards.findByWidgetIdAndActiveTrue(widgetId);
        if (active.size() > 1) {
            log.warn("Failed to fetch card content for widget {}: multiple active cards", widgetId);
            return null;
        }
        if (active.isEmpty() || active.get(0).getJsonContent() == null || active.get(0).getJsonContent().isEmpty()) {
            return null;
        }
        return active.get(0).getJsonContent();
    }

    /** Mode create: nonaktifkan semua kartu lalu buat kartu aktif baru. Mode update: ubah kartu versi yang sama. */
    private void saveCardContent(String widgetId, int versionNumber, WidgetVersionRequest request,
            String createdByUserId, boolean isUpdate) {
        if (isUpdate) {
            List<CardingVersion> existing = cards.findByWidgetIdAndVersionNumber(widgetId, versionNumber);
            if (existing.size() == 1) {
                CardingVersion card = existing.get(0);
                card.setJsonContent(request.cardContent());
                card.setRulesSql(request.rulesSql());
                cards.saveAndFlush(card);
            } else if (existing.isEmpty()) {
                log.warn("[_save_card_content] Carding version not found for update: widget {}, version {}",
                        widgetId, versionNumber);
            } else {
                log.error("[_save_card_content] Multiple carding versions for widget {}, version {}",
                        widgetId, versionNumber);
            }
            return;
        }
        cards.deactivateAllForWidget(widgetId);
        cards.saveAndFlush(new CardingVersion(UlidGenerator.newId(), widgetId, versionNumber, request.cardContent(),
                request.rulesSql(), true, createdByUserId, request.chatMessageId()));
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
