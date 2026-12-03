package id.co.bni.finstudio.common.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Setara {@code http_app/routes/ping.py}. */
@RestController
public class PingController {

    @GetMapping("/ping")
    public PingResponse ping() {
        return new PingResponse("pong!");
    }

    public record PingResponse(String ping) {}
}
