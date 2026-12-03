package id.co.bni.finstudio.chat.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, String> {

    List<ChatMessage> findByWidgetIdOrderByCreatedAtAsc(String widgetId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ChatMessage m where m.widgetId = :widgetId")
    int deleteByWidget(@Param("widgetId") String widgetId);
}
