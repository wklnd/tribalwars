package se.oscarwiklund.twlan2.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import se.oscarwiklund.twlan2.backend.domain.Account;
import se.oscarwiklund.twlan2.backend.repo.PlayerProfileRepository;
import static org.junit.jupiter.api.Assertions.*;
import static se.oscarwiklund.twlan2.backend.service.TribeLogoImagesTest.image;

@SpringBootTest
@Transactional
class ProfilePictureTest {
    @Autowired ProfileService service;
    @Autowired PlayerProfileRepository repo;
    private final Account user = new Account();
    { user.setId(987654L); }

    @Test void pictureAndTextAreIndependent() throws Exception {
        var version = service.uploadPicture(user,image("png",270,180));
        var png = repo.picture(user.getId());
        service.edit(user,new ProfileService.Edit("text","home","1999-01-02"));
        assertArrayEquals(png,repo.picture(user.getId()));
        assertEquals(version,repo.findDetailsByAccountId(user.getId()).orElseThrow().getPictureVersion());
        for (String format : new String[]{"gif","jpeg"}) {
            assertNotEquals(version,service.uploadPicture(user,image(format,90,45)));
            assertEquals((byte)0x89,repo.picture(user.getId())[0]);
        }
        service.removePicture(user);
        assertNull(repo.picture(user.getId()));
        var details = repo.findDetailsByAccountId(user.getId()).orElseThrow();
        assertNull(details.getPictureVersion());
        assertEquals("text",details.getDescription());
        assertEquals("home",details.getLocation());
        assertEquals("1999-01-02",details.getBirthday());
    }

    @Test void rejectsBadImages() throws Exception {
        for (var input : new byte[][]{image("png",271,180),image("jpeg",270,181),new byte[262145],"<svg/>".getBytes()}) {
            assertThrows(IllegalArgumentException.class, () -> service.uploadPicture(user,input));
        }
    }
}
