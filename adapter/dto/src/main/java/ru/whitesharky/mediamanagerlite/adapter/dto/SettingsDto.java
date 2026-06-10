package ru.whitesharky.mediamanagerlite.adapter.dto;

import lombok.Getter;
import lombok.Setter;
import ru.whitesharky.mediamanagerlite.domain.UserSettings;

@Getter
@Setter
public class SettingsDto {
    private String libPath;
    private String host;
    private int port;
    private String login;
    private String password;
    private String torrentsPath;
    private String ffmpegPath;

    public static SettingsDto from(UserSettings settings) {
        var dto = new SettingsDto();
        dto.setLibPath(settings.getLibPath().stream().findFirst().orElse(""));
        dto.setHost(settings.getHost());
        dto.setPort(settings.getPort());
        dto.setLogin(settings.getLogin());
        dto.setPassword(settings.getHashPassword());
        dto.setTorrentsPath(settings.getTorrentsPath());
        dto.setFfmpegPath(settings.getFfmpegPath());
        return dto;
    }
}
