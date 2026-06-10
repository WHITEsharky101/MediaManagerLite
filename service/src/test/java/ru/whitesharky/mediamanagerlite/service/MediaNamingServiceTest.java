package ru.whitesharky.mediamanagerlite.service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.SpringBootTest;
import ru.whitesharky.mediamanagerlite.adapter.dto.MediaDto;
import ru.whitesharky.mediamanagerlite.domain.media.CategoryType;
import ru.whitesharky.mediamanagerlite.domain.torrent.FilePriority;
import ru.whitesharky.mediamanagerlite.domain.torrent.TorrentContentFile;
import ru.whitesharky.mediamanagerlite.service.media.MediaNamingServiceImpl;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@SpringBootTest(classes = MediaNamingServiceImpl.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class MediaNamingServiceTest {

    @InjectMocks
    private MediaNamingServiceImpl service;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private MediaDto dto;

    @Test
    void testSpecialsType() {
        when(dto.getName()).thenReturn("Test Name");
        when(dto.getCategory().getCategoryType()).thenReturn(CategoryType.SERIES);
        when(dto.getSeasons().getFirst().getSeasonNum()).thenReturn(2);
        when(dto.getPreviousSeriesCount()).thenReturn(0);
        when(dto.getPreviousSpecialsCount()).thenReturn(0);

        TorrentContentFile f1 = createTorrentContentFile("Specials/ep1.mkv");
        TorrentContentFile f2 = createTorrentContentFile("OVAs/ova5.mkv");
        TorrentContentFile f3 = createTorrentContentFile("SP/ep3.mkv");
        TorrentContentFile f4 = createTorrentContentFile("[1]File_Name_OVA_.mkv");
        TorrentContentFile f5 = createTorrentContentFile("[2]File_Name_[Sp4].mkv");
        TorrentContentFile f6 = createTorrentContentFile("[3]File.Name.04.5.mkv");
        TorrentContentFile f7 = createTorrentContentFile("[4]File Name Special.mkv");
        TorrentContentFile f8 = createTorrentContentFile("[5]File_Name_(Special 1).mkv");
        TorrentContentFile f9 = createTorrentContentFile("[6]File_Name_S00E01_.mkv");

        Map<String, String> map = service.generateRenameMap(dto, List.of(f1, f2, f3, f4, f5, f6, f7, f8, f9));

        assertEquals(9, map.size());
        assertEquals(addSeparators("Specials", "Test Name S00E01.mkv"), map.get(addSeparators("Specials","ep1.mkv")));
        assertEquals(addSeparators("OVAs", "Test Name S00E05.mkv"), map.get(addSeparators("OVAs","ova5.mkv")));
        assertEquals(addSeparators("SP", "Test Name S00E01.mkv"), map.get(addSeparators("SP","ep3.mkv")));
        assertEquals("Test Name S00E01.mkv", map.get("[1]File_Name_OVA_.mkv"));
        assertEquals("Test Name S00E04.mkv", map.get("[2]File_Name_[Sp4].mkv"));
        assertEquals("Test Name S00E02.mkv", map.get("[3]File.Name.04.5.mkv"));
        assertEquals("Test Name S00E03.mkv", map.get("[4]File Name Special.mkv"));
        assertEquals("Test Name S00E05.mkv", map.get("[5]File_Name_(Special 1).mkv"));
        assertEquals("Test Name S00E06.mkv", map.get("[6]File_Name_S00E01_.mkv"));
    }

    @Test
    void  testIndexReset() {
        when(dto.getName()).thenReturn("Test Name");
        when(dto.getCategory().getCategoryType()).thenReturn(CategoryType.SERIES);
        when(dto.getSeasons().getFirst().getSeasonNum()).thenReturn(1);
        when(dto.getPreviousSeriesCount()).thenReturn(0);
        when(dto.getPreviousSpecialsCount()).thenReturn(0);

        TorrentContentFile f1 = createTorrentContentFile("ep1.mkv");
        TorrentContentFile f2 = createTorrentContentFile("folder1/subfolder1/ep1.mkv");
        TorrentContentFile f3 = createTorrentContentFile("folder1/subfolder2/ep1.mkv");
        TorrentContentFile f4 = createTorrentContentFile("folder1/ep1.mkv");
        TorrentContentFile f5 = createTorrentContentFile("folder2/ep1.mkv");
        TorrentContentFile f6 = createTorrentContentFile("folder2/subfolder1/ep1.mkv");
        TorrentContentFile f7 = createTorrentContentFile("folder2/subfolder2/ep1.mkv");

        Map<String, String> map = service.generateRenameMap(dto, List.of(f1, f2, f3, f4, f5, f6, f7));

        assertEquals(7, map.size());
        assertEquals("Test Name S01E01.mkv", map.get("ep1.mkv"));
        assertEquals(addSeparators("folder1", "subfolder1", "Test Name S01E01.mkv"), map.get(addSeparators("folder1", "subfolder1", "ep1.mkv")));
        assertEquals(addSeparators("folder1", "subfolder2", "Test Name S01E01.mkv"), map.get(addSeparators("folder1", "subfolder2", "ep1.mkv")));
        assertEquals(addSeparators("folder1", "Test Name S01E01.mkv"), map.get(addSeparators("folder1", "ep1.mkv")));
        assertEquals(addSeparators("folder2", "Test Name S01E01.mkv"), map.get(addSeparators("folder2", "ep1.mkv")));
        assertEquals(addSeparators("folder2", "subfolder1", "Test Name S01E01.mkv"), map.get(addSeparators("folder2", "subfolder1", "ep1.mkv")));
        assertEquals(addSeparators("folder2", "subfolder2", "Test Name S01E01.mkv"), map.get(addSeparators("folder2", "subfolder2", "ep1.mkv")));
    }

    @Test
    void testPositiveSpecialFileNames() {
        when(dto.getName()).thenReturn("Test Name");
        when(dto.getCategory().getCategoryType()).thenReturn(CategoryType.SERIES);
        when(dto.getSeasons().getFirst().getSeasonNum()).thenReturn(1);
        when(dto.getPreviousSeriesCount()).thenReturn(0);
        when(dto.getPreviousSpecialsCount()).thenReturn(0);

        TorrentContentFile f1 = createTorrentContentFile("File.sp.test.mkv");
        TorrentContentFile f2 = createTorrentContentFile("File_sp_test.mkv");
        TorrentContentFile f3 = createTorrentContentFile("File-sp-test.mkv");
        TorrentContentFile f4 = createTorrentContentFile("File sp test.mkv");
        TorrentContentFile f5 = createTorrentContentFile("File (sp) test.mkv");
        TorrentContentFile f6 = createTorrentContentFile("File [sp] test.mkv");
        TorrentContentFile f7 = createTorrentContentFile("sp.mkv");
        TorrentContentFile f8 = createTorrentContentFile("sp10.mkv");
        TorrentContentFile f9 = createTorrentContentFile("File sp.mkv");
        TorrentContentFile f10 = createTorrentContentFile("sp Test.mkv");
        TorrentContentFile f11 = createTorrentContentFile("File sp Test.mkv");
        TorrentContentFile f12 = createTorrentContentFile("ova.mkv");
        TorrentContentFile f13 = createTorrentContentFile("ova10.mkv");
        TorrentContentFile f14 = createTorrentContentFile("File ova.mkv");
        TorrentContentFile f15 = createTorrentContentFile("ova Test.mkv");
        TorrentContentFile f16 = createTorrentContentFile("File ova test.mkv");
        TorrentContentFile f17 = createTorrentContentFile("Special.mkv");
        TorrentContentFile f18 = createTorrentContentFile("Special10.mkv");
        TorrentContentFile f19 = createTorrentContentFile("File Special.mkv");
        TorrentContentFile f20 = createTorrentContentFile("Special Test.mkv");
        TorrentContentFile f21 = createTorrentContentFile("File Special Test.mkv");
        TorrentContentFile f22 = createTorrentContentFile("S0E1.mkv");
        TorrentContentFile f23 = createTorrentContentFile("S00E01.mkv");
        TorrentContentFile f24 = createTorrentContentFile("S00E100.mkv");
        TorrentContentFile f25 = createTorrentContentFile("S000E01.mkv");
        TorrentContentFile f26 = createTorrentContentFile("File S00E01.mkv");
        TorrentContentFile f27 = createTorrentContentFile("S00E01 Test.mkv");
        TorrentContentFile f28 = createTorrentContentFile("File S00E01 Test.mkv");
        TorrentContentFile f29 = createTorrentContentFile("File 1.5.mkv");
        TorrentContentFile f30 = createTorrentContentFile("File 12.5.mkv");
        TorrentContentFile f31 = createTorrentContentFile("File 123.5.mkv");
        TorrentContentFile f32 = createTorrentContentFile("12.5 Test.mkv");
        TorrentContentFile f33 = createTorrentContentFile("File 12.5 Test.mkv");

        Map<String, String> map = service.generateRenameMap(dto, List.of(
                f1, f2, f3, f4, f5, f6, f7, f8, f9, f10, f12, f11, f13, f14, f15, f16, f17, f18, f19, f20,
                f21, f22, f23, f24, f25, f26, f27, f28, f29, f30, f31, f32, f33
        ));

        assertEquals(33, map.size());

        assertTrue(map.values().stream().allMatch(name -> name.contains("S00")));
    }

    @Test
    void testNegativeSpecialFileNames() {
        when(dto.getName()).thenReturn("Test Name");
        when(dto.getCategory().getCategoryType()).thenReturn(CategoryType.SERIES);
        when(dto.getSeasons().getFirst().getSeasonNum()).thenReturn(1);
        when(dto.getPreviousSeriesCount()).thenReturn(0);
        when(dto.getPreviousSpecialsCount()).thenReturn(0);

        TorrentContentFile f1 = createTorrentContentFile("File Name S01E01.mkv");
        TorrentContentFile f2 = createTorrentContentFile("File Name S001E01.mkv");
        TorrentContentFile f3 = createTorrentContentFile("File_specialty.mkv");
        TorrentContentFile f4 = createTorrentContentFile("File-oval.mkv");
        TorrentContentFile f5 = createTorrentContentFile("Aspire.mkv");
        TorrentContentFile f6 = createTorrentContentFile("Episode 12.50.mkv");
        TorrentContentFile f7 = createTorrentContentFile("Episode 12.55.mkv");
        TorrentContentFile f8 = createTorrentContentFile("randoms000eX.mkv");

        Map<String, String> map = service.generateRenameMap(dto, List.of(f1, f2, f3, f4, f5, f6, f7, f8));

        assertEquals(8, map.size());

        assertFalse(map.values().stream().allMatch(name -> name.contains("S00")));
    }

    @Test
    void testNonMediaFilesIgnored() {
        TorrentContentFile nfoFile = createTorrentContentFile("folder/readme.nfo");
        TorrentContentFile folderWithExt = createTorrentContentFile("folder.mkv/readme.nfo");

        Map<String, String> map = service.generateRenameMap(dto, List.of(nfoFile, folderWithExt));
        assertTrue(map.isEmpty());
    }

    private TorrentContentFile createTorrentContentFile(String fileName) {
        return createTorrentContentFile(fileName, FilePriority.NORMAL);
    }

    private TorrentContentFile createTorrentContentFile(String fileName, FilePriority priority) {
        TorrentContentFile file = mock(TorrentContentFile.class);
        when(file.getName()).thenReturn(fileName);
        when(file.getPriority()).thenReturn(priority);
        return file;
    }

    private String addSeparators(String... parts) {
        Path path = Path.of(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            path = path.resolve(parts[i]);
        }
        return path.toString();
    }

}
