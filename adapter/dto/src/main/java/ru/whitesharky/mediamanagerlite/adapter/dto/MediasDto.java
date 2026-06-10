package ru.whitesharky.mediamanagerlite.adapter.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Setter
@Getter
public class MediasDto {
    private Map<Integer, MediaDto> mediaDTO;
}
