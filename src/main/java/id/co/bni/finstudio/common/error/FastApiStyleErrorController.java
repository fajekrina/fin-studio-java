package id.co.bni.finstudio.common.error;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pengganti BasicErrorController Spring untuk error yang terjadi di luar controller (filter, container),
 * supaya body tetap berformat FastAPI dan tidak memuat {@code timestamp}/{@code path}.
 */
@RestController
public class FastApiStyleErrorController implements ErrorController {

    @RequestMapping("${server.error.path:/error}")
    public ResponseEntity<Map<String, Object>> error(HttpServletRequest request) {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int statusCode = code instanceof Integer value ? value : HttpStatus.INTERNAL_SERVER_ERROR.value();
        HttpStatus status = HttpStatus.resolve(statusCode);
        if (status == null || status.is5xxServerError()) {
            return ResponseEntity.status(statusCode).body(ErrorBodies.internal());
        }
        return ResponseEntity.status(status).body(ErrorBodies.detail(status.getReasonPhrase()));
    }
}
