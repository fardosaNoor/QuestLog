package ca.sfu.QuestLog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

@Entity
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column (nullable = false)
    private Integer coins = 100;

    private Integer xp = 0;

    private String theme;

    private String frame;

    private Integer streakFreezes = 0;

    private LocalDateTime boostUntil;

    protected AppUser() {}

    public AppUser(String name, String email, String password) {
        this.name = name;
        this.email = email;
        this.password = password;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }


    public void setName(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public int getCoins() {
        return coins;
    }

    public void setCoins(int coins) {
        this.coins = coins;
    }


    public int getXp() {
        if (xp == null) {
            return 0;
        }
        return xp;
    }

    public void setXp(int xp) {
        this.xp = xp;
    }


    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public int getStreakFreezes() {
        if (streakFreezes == null) {
            return 0;
        }
        return streakFreezes;
    }

    public void setStreakFreezes(int streakFreezes) {
        this.streakFreezes = streakFreezes;
    }

    public LocalDateTime getBoostUntil() {
        return boostUntil;
    }

    public void setBoostUntil(LocalDateTime boostUntil) {
        this.boostUntil = boostUntil;
    }
    
    public String getFrame() {
        return frame;
    }

    public void setFrame(String frame) {
        this.frame = frame;
    }
 
}