package se.oscarwiklund.twlan2.backend.web;

import org.springframework.web.bind.annotation.*;
import se.oscarwiklund.twlan2.backend.service.ClaimService;

import java.util.List;

@RestController
public class ClaimController {

    private final ClaimService claims;
    private final GameFacade gameFacade;

    public ClaimController(ClaimService claims, GameFacade gameFacade) {
        this.claims = claims;
        this.gameFacade = gameFacade;
    }

    @GetMapping("/api/claims")
    public List<ClaimService.Claim> list() { return claims.visible(AccountContext.get(), gameFacade.currentWorld()); }

    @PostMapping("/api/claims/{villageId}")
    public List<ClaimService.Claim> claim(@PathVariable Long villageId) { return claims.claim(AccountContext.get(), gameFacade.currentWorld(), villageId); }

    @DeleteMapping("/api/claims/{villageId}")
    public List<ClaimService.Claim> unclaim(@PathVariable Long villageId) { return claims.unclaim(AccountContext.get(), gameFacade.currentWorld(), villageId); }
}
