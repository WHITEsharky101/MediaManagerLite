package ru.whitesharky.mediamanagerlite.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import ru.whitesharky.mediamanagerlite.domain.media.Category;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "settings")
@Getter
@Setter
public class UserSettings {
    @Getter
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private long id;
    @Setter
    private String host;
    private int port;
    private String login;
    private String hashPassword;
    private String torrentsPath;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "medialib_paths", joinColumns = @JoinColumn(name = "id"))
    private Set<String> libPath;
    private String ffmpegPath;

    public UserSettings(String host, int port, String login, String hashPassword, Set<String> libPath, String torrentsPath, String ffmpegPath) {
        this.host = host;
        this.port = port;
        this.login = login;
        this.hashPassword = hashPassword;
        this.libPath = libPath;
        this.torrentsPath = torrentsPath;
        this.ffmpegPath = ffmpegPath;
    }

    public UserSettings() {
        this.host = "localhost";
        this.port = 8080;
        this.login = "user";
        this.hashPassword = "password";
        this.libPath = new HashSet<>();
        this.libPath.add("/");
        this.torrentsPath = "/";
        this.ffmpegPath = "";
    }
}
