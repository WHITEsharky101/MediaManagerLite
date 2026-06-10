package ru.whitesharky.mediamanagerlite.adapter.dto;

import lombok.Getter;
import lombok.Setter;
import ru.whitesharky.mediamanagerlite.domain.media.Dub;

import java.util.List;

@Getter
@Setter
public class DubsDto {
    private List<Dub> dubs;

    public static DubsDto from(List<Dub> dubs) {
        var dto = new DubsDto();
        dto.setDubs(dubs);
        return dto;
    }
}
