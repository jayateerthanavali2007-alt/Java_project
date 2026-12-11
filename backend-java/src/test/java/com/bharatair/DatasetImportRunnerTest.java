package com.bharatair;

import com.bharatair.service.DatasetImportRunner;
import com.bharatair.service.DatasetImportService;
import com.bharatair.service.DatasetImportService.DatasetSource;
import com.bharatair.dto.ImportSummaryResponse;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatasetImportRunnerTest {

    @Test
    void normalStartupDoesNotTriggerImport() throws Exception {
        DatasetImportService importService = mock(DatasetImportService.class);
        DatasetImportRunner runner = new DatasetImportRunner(importService);

        runner.run(new DefaultApplicationArguments());

        verify(importService, never()).discoverJsonFiles();
        verify(importService, never()).importDataset(any(Path.class), anyInt(), any(), anyBoolean());
        verify(importService, never()).importDataset(any(DatasetSource.class), anyInt(), any(), anyBoolean());
        assertFalse(BharatAirApplication.isCliImportMode(new String[]{}));
        assertFalse(BharatAirApplication.isCliImportMode(new String[]{"--server.port=8000"}));
    }

    @Test
    void cliImportFlagTriggersExplicitDryRunImport() throws Exception {
        DatasetImportService importService = mock(DatasetImportService.class);
        Path sample = Path.of("../datasets/india_airfare_index_2026-12-03.json");
        when(importService.discoverJsonFiles()).thenReturn(List.of(sample));
        when(importService.importDataset(sample, 250, 3, true))
                .thenReturn(new ImportSummaryResponse(sample.getFileName().toString(), true, 3, 0, 21, 0, 42, 0));

        DatasetImportRunner runner = new DatasetImportRunner(importService);
        String[] cliArgs = new String[]{"--import", "--dry-run", "--batch-size=250", "--limit=3"};

        assertTrue(BharatAirApplication.isCliImportMode(cliArgs));
        runner.run(new DefaultApplicationArguments(cliArgs));

        verify(importService, times(1)).discoverJsonFiles();
        verify(importService, times(1)).importDataset(sample, 250, 3, true);
    }
}
