package se.oscarwiklund.twlan2.backend.web;

import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.service.AuthService;
import se.oscarwiklund.twlan2.backend.service.FriendService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/friends")
public class FriendController {

    public record NameRequest(String name) {}

    private final FriendService friends;

    public FriendController(FriendService friends) {
        this.friends = friends;
    }

    private Account me() {
        Account a = AccountContext.get();
        if (a == null) throw new AuthService.AuthException("Please log in.");
        return a;
    }

    @GetMapping
    public List<FriendService.Friend> list() { return friends.list(me()); }

    @PostMapping
    public List<FriendService.Friend> request(@RequestBody NameRequest r) {
        friends.request(me(), r.name());
        return friends.list(me());
    }

    @PostMapping("/{id}/accept")
    public List<FriendService.Friend> accept(@PathVariable Long id) {
        friends.accept(me(), id);
        return friends.list(me());
    }

    @DeleteMapping("/{id}")
    public List<FriendService.Friend> remove(@PathVariable Long id) {
        friends.remove(me(), id);
        return friends.list(me());
    }
}
