package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.service.AuthService;
import se.oscarwiklund.twlan2.backend.service.ProfileService;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class ProfileController {

    private final ProfileService profiles;
    private final GameFacade gameFacade;
    private final se.oscarwiklund.twlan2.backend.service.StatsService stats;

    public ProfileController(ProfileService profiles, GameFacade gameFacade, se.oscarwiklund.twlan2.backend.service.StatsService stats) {
        this.stats = stats;
        this.profiles = profiles;
        this.gameFacade = gameFacade;
    }

    private Account me() {
        Account a = AccountContext.get();
        if (a == null) throw new AuthService.AuthException("Please log in.");
        return a;
    }

    // "me" is the logged-in player.
    @GetMapping("/api/players/{name}")
    public ProfileService.Profile profile(@PathVariable String name) {
        Account viewer = me();
        return profiles.profile("me".equals(name) ? viewer.getUsername() : name, viewer, gameFacade.currentWorld());
    }

    @PutMapping("/api/profile")
    public ProfileService.Profile edit(@RequestBody ProfileService.Edit edit) {
        profiles.edit(me(), edit);
        return profiles.profile(me().getUsername(), me(), gameFacade.currentWorld());
    }

    public record PictureStatus(java.util.UUID pictureVersion) {}

    @PostMapping(value="/api/profile/picture", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public PictureStatus uploadPicture(@RequestParam("image") MultipartFile image) {
        var actor = me();
        if (image.isEmpty() || image.getSize() > 256 * 1024) {
            throw new IllegalArgumentException("Choose an image no larger than 256 KiB.");
        }
        try {
            return new PictureStatus(profiles.uploadPicture(actor, image.getBytes()));
        } catch (java.io.IOException ex) {
            throw new IllegalArgumentException("The uploaded image could not be read.");
        }
    }

    @DeleteMapping("/api/profile/picture")
    public PictureStatus removePicture() {
        profiles.removePicture(me());
        return new PictureStatus(null);
    }

    @GetMapping("/api/players/{name}/picture")
    public ResponseEntity<byte[]> picture(@PathVariable String name) {
        var actor = me();
        byte[] png = profiles.picture("me".equals(name) ? actor.getUsername() : name, gameFacade.currentWorld());
        if (png == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore()).body(png);
    }

    // range = hour | day | week | all.
    @GetMapping("/api/players/{name}/stats")
    public se.oscarwiklund.twlan2.backend.service.StatsService.Stats stats(@PathVariable String name, @RequestParam(defaultValue = "day") String range) {
        Account viewer = me();
        java.time.Instant from = switch (range) {
            case "hour" -> java.time.Instant.now().minus(java.time.Duration.ofHours(1));
            case "week" -> java.time.Instant.now().minus(java.time.Duration.ofDays(7));
            case "all" -> java.time.Instant.EPOCH;
            default -> java.time.Instant.now().minus(java.time.Duration.ofDays(1));
        };
        return stats.stats("me".equals(name) ? viewer.getUsername() : name, gameFacade.currentWorld(), from);
    }
}
