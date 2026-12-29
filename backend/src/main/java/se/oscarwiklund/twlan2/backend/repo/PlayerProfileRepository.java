package se.oscarwiklund.twlan2.backend.repo;

import se.oscarwiklund.twlan2.backend.domain.PlayerProfile;
import org.springframework.data.jpa.repository.*;
import java.util.UUID;
import java.util.Optional;

public interface PlayerProfileRepository extends JpaRepository<PlayerProfile, Long> {
    interface Details {
        String getDescription();
        String getLocation();
        String getBirthday();
        UUID getPictureVersion();
    }

    // Profile polling must not read the binary column.
    Optional<Details> findDetailsByAccountId(Long accountId);

    @Query("select p.picture from PlayerProfile p where p.accountId = ?1")
    byte[] picture(Long id);

    // H2 updates only the columns listed, including on the first save of an empty profile.
    @Modifying
    @Query(value = "merge into player_profile(account_id,profile_picture,picture_version) key(account_id) values (?1,?2,?3)", nativeQuery = true)
    void savePicture(Long id, byte[] png, UUID version);

    @Modifying
    @Query("update PlayerProfile p set p.picture = null, p.pictureVersion = null where p.accountId = ?1")
    void removePicture(Long id);

    @Modifying
    @Query(value = "merge into player_profile(account_id,description,location,birthday) key(account_id) values (?1,?2,?3,?4)", nativeQuery = true)
    void saveText(Long id, String description, String location, String birthday);
}
