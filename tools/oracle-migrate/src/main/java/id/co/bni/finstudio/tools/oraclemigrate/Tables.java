package id.co.bni.finstudio.tools.oraclemigrate;

import java.util.List;

/** Tabel aplikasi dalam urutan foreign key (induk lebih dulu), beserta kolom primary key-nya. */
final class Tables {

    record Table(String name, List<String> primaryKey) {}

    static final List<Table> IN_FK_ORDER = List.of(
            new Table("users", List.of("user_id")),
            new Table("data_points", List.of("data_point_code")),
            new Table("api_references", List.of("api_reference_id")),
            new Table("html_references", List.of("html_reference_id")),
            new Table("widgets", List.of("widget_id")),
            new Table("chat_messages", List.of("message_id")),
            new Table("widget_versions", List.of("version_id")),
            new Table("version_data_points", List.of("version_id", "data_point_code")),
            new Table("carding_version", List.of("carding_id")));

    private Tables() {}

    static List<Table> inReverseOrder() {
        return IN_FK_ORDER.reversed();
    }
}
