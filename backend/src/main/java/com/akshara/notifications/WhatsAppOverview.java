package com.akshara.notifications;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import com.akshara.platform.TenantDirectory;
import com.akshara.platform.TenantStatus;
import com.akshara.platform.TenantSummary;

/**
 * Every school's WhatsApp for the Super Admin: its choice, balance, messages used in the last 30 days and any pack it
 * asked for. Row-level security hides school rows without a school selected, so this reads the narrow
 * security-definer function notifications.whatsapp_overview (V42).
 */
@Component
public class WhatsAppOverview {

    public record Row(UUID schoolId, String school, String code, TenantStatus status, WhatsAppMode mode, int credits,
            long usedLast30Days, WhatsAppService.PackView openPack) {
    }

    private final JdbcTemplate jdbc;
    private final TenantDirectory tenants;

    WhatsAppOverview(DataSource dataSource, TenantDirectory tenants) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.tenants = tenants;
    }

    /** Schools with a pack waiting first, then the lowest Rapolus balances. */
    public List<Row> rows() {
        Map<UUID, Row> byId = new HashMap<>();
        Map<UUID, TenantSummary> schools = new HashMap<>();
        tenants.summaries().forEach(s -> schools.put(s.id(), s));
        jdbc.query("select tenant_id, mode, credits, used_since, pack_id, pack_messages, pack_price_paise, "
                + "pack_requested_at, pack_requested_by from notifications.whatsapp_overview(?)", rs -> {
                    UUID id = rs.getObject(1, UUID.class);
                    TenantSummary s = schools.get(id);
                    if (s == null) {
                        return;
                    }
                    UUID packId = rs.getObject(5, UUID.class);
                    WhatsAppService.PackView pack = packId == null ? null
                            : new WhatsAppService.PackView(packId, rs.getInt(6), rs.getLong(7),
                                    rs.getTimestamp(8).toInstant(), rs.getString(9));
                    byId.put(id, new Row(id, s.name(), s.code(), s.status(), WhatsAppMode.valueOf(rs.getString(2)),
                            rs.getInt(3), rs.getLong(4), pack));
                }, Timestamp.from(Instant.now().minus(Duration.ofDays(30))));
        return byId.values().stream()
                .sorted(Comparator.comparing((Row r) -> r.openPack() == null)
                        .thenComparing(r -> r.mode() != WhatsAppMode.RAPOLUS)
                        .thenComparingInt(Row::credits)
                        .thenComparing(Row::school, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
