package se.oscarwiklund.twlan2.backend.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// A server-wide switch (not per world), e.g. whether new accounts may register.
@Entity
@Table(name = "server_setting")
public class ServerSetting {

    @Id
    private String name;
    private String val;

    public ServerSetting() {}
    public ServerSetting(String name, String val) { this.name = name; this.val = val; }

    public String getName() { return name; }
    public String getVal() { return val; }
    public void setVal(String val) { this.val = val; }
}
