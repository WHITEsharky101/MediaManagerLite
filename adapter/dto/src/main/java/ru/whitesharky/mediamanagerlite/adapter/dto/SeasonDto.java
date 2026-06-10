package ru.whitesharky.mediamanagerlite.adapter.dto;

import ru.whitesharky.mediamanagerlite.domain.media.Dub;

import java.nio.file.Path;
import java.util.List;

public record SeasonDto(int season, List<Dub> dubs, boolean hidden, List<Path> fileNames) {
}
